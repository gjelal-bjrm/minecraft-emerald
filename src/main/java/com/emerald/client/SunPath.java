package com.emerald.client;

import com.mojang.logging.LogUtils;
import net.neoforged.fml.ModList;

import java.lang.reflect.Method;

/**
 * DE COMBIEN LE PACK DE SHADERS COUCHE LA COURSE DU SOLEIL (cahier §134). Dans le jeu nu il passe au zenith ; Complementary le
 * penche de quarante degres, et ses ombres avec. Un soleil peint doit etre la ou les ombres disent qu'il est.
 *
 * Par reflexion : Iris est facultatif.
 */
final class SunPath {

    private static boolean looked;
    private static Method manager;
    private static Method pipeline;
    private static Method tilt;

    private SunPath() {
    }

    /** En degres ; 0 sans pack de shaders. */
    static double tilt() {
        if (!looked) {
            looked = true;
            if (ModList.get().isLoaded("iris")) {
                try {
                    manager = Class.forName("net.irisshaders.iris.Iris").getMethod("getPipelineManager");
                    pipeline = manager.getReturnType().getMethod("getPipelineNullable");
                    tilt = pipeline.getReturnType().getMethod("getSunPathRotation");
                } catch (ReflectiveOperationException | LinkageError e) {
                    LogUtils.getLogger().warn("meteo : la course du soleil du pack de shaders est introuvable ({})", e.toString());
                    tilt = null;
                }
            }
        }
        if (tilt == null) {
            return 0.0;
        }
        try {
            Object now = pipeline.invoke(manager.invoke(null));
            return now == null ? 0.0 : (Float) tilt.invoke(now);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return 0.0;
        }
    }
}
