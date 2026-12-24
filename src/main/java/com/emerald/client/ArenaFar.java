package com.emerald.client;

import com.mojang.logging.LogUtils;
import net.neoforged.fml.ModList;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * LA PROFONDEUR DE DISTANT HORIZONS (cahier §133) : au-dela de la distance de rendu, c'est lui qui dessine le pays, dans une
 * image de profondeur a part. Sans elle, le ciel de l'arene passait devant les montagnes lointaines.
 *
 * Par reflexion : le mod est facultatif, et son interface change de nom d'une version a l'autre.
 */
final class ArenaFar {

    private static boolean looked;
    private static Field proxy;
    private static Method texture;
    private static Method near;
    private static Method far;
    private static Field payload;

    private ArenaFar() {
    }

    private static boolean ready() {
        if (!looked) {
            looked = true;
            if (ModList.get().isLoaded("distanthorizons")) {
                try {
                    proxy = Class.forName("com.seibel.distanthorizons.api.DhApi$Delayed").getField("renderProxy");
                    Class<?> type = proxy.getType();
                    try {
                        texture = type.getMethod("getDhDepthTextureGlId");
                    } catch (NoSuchMethodException old) {
                        texture = type.getMethod("getDhDepthTextureId");
                    }
                    near = type.getMethod("getNearClipPlaneDistanceInBlocks", float.class);
                    payload = Class.forName("com.seibel.distanthorizons.api.objects.DhApiResult").getField("payload");
                    far = Class.forName("com.seibel.distanthorizons.core.util.RenderUtil").getMethod("getFarClipPlaneDistanceInBlocks");
                } catch (ReflectiveOperationException | LinkageError e) {
                    LogUtils.getLogger().warn("arene : la profondeur de Distant Horizons est introuvable ({})", e.toString());
                    texture = null;
                }
            }
        }
        return texture != null && far != null;
    }

    private static boolean hidden;

    /**
     * Ses nuages plats, qui passaient devant le ciel du boss des qu'aucun shader n'est pose. C'est une valeur d'emprunt : il
     * ne l'ecrit pas dans les reglages du joueur, et la notre s'efface en la rendant.
     */
    static void clouds(boolean hide) {
        if (hide == hidden) {
            return;
        }
        hidden = hide;
        if (!ModList.get().isLoaded("distanthorizons")) {
            return;
        }
        try {
            Field start = Class.forName("com.seibel.distanthorizons.api.DhApi$Delayed").getField("configs");
            Object at = start.get(null);
            Class<?> type = start.getType();
            for (String step : new String[]{"graphics", "genericRendering", "cloudRenderingEnabled"}) {
                Method next = type.getMethod(step);
                at = next.invoke(at);
                type = next.getReturnType();
            }
            if (hide) {
                type.getMethod("setValue", Object.class).invoke(at, Boolean.FALSE);
            } else {
                type.getMethod("clearValue").invoke(at);
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            LogUtils.getLogger().warn("arene : les nuages de Distant Horizons ne repondent pas ({})", e.toString());
        }
    }

    /** La texture, ou 0. */
    static int depth() {
        try {
            Object p = ready() ? proxy.get(null) : null;
            Object id = p == null ? null : payload.get(texture.invoke(p));
            return id instanceof Integer i && i > 0 ? i : 0;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return 0;
        }
    }

    /** Ses plans proche et lointain, en blocs ; null s'il n'est pas la. */
    static float[] planes(float partial) {
        try {
            Object p = ready() ? proxy.get(null) : null;
            return p == null ? null : new float[]{(Float) near.invoke(p, partial), (Float) far.invoke(null)};
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }
}
