package com.emerald.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** Les types de rendu de la maison. */
public final class ModRenderTypes extends RenderType {

    private ModRenderTypes(String name, VertexFormat format, VertexFormat.Mode mode, int size,
                           boolean affectsCrumbling, boolean sortOnUpload, Runnable setup,
                           Runnable clear) {
        super(name, format, mode, size, affectsCrumbling, sortOnUpload, setup, clear);
    }

    /**
     * Les pixels de lumiere des pieces ameliorees (cahier §116). AUTOUR d'une piece, ils ecrivent la
     * profondeur : sans elle, l'eau et le ciel lointain se dessinaient par-dessus. SUR elle, surtout pas :
     * les shaders les dessinent parfois avant la lame, et l'on voyait le paysage au travers.
     */
    private static RenderType glow(ResourceLocation texture, boolean depth) {
        return create(depth ? "emeraldweapons_glow" : "emeraldweapons_glow_on", DefaultVertexFormat.NEW_ENTITY,
                VertexFormat.Mode.QUADS, 65536, false, true, CompositeState.builder()
                        .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                        .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setLightmapState(NO_LIGHTMAP)
                        .setOverlayState(NO_OVERLAY)
                        .setWriteMaskState(depth ? COLOR_DEPTH_WRITE : COLOR_WRITE)
                        .createCompositeState(false));
    }

    private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath(
            com.emerald.main.EmeraldWeaponsMod.MODID, "textures/models/armor/upgrade_glow_1.png");
    static final RenderType GLOW_AROUND = glow(WHITE, true);
    static final RenderType GLOW_ON = glow(WHITE, false);

    /** Les ailes (cahier §123) : comme les types du jeu, mais LISSES -- lui ne sait que prendre le pixel le plus proche. */
    enum Wing { SOLID, GLOW, VEIL, AURA }

    private static final java.util.Map<ResourceLocation, RenderType[]> WINGS = new java.util.HashMap<>();

    static RenderType wing(ResourceLocation texture, Wing kind) {
        RenderType[] types = WINGS.computeIfAbsent(texture, k -> new RenderType[Wing.values().length]);
        if (types[kind.ordinal()] == null) {
            boolean solid = kind == Wing.SOLID;
            CompositeState.CompositeStateBuilder state = CompositeState.builder()
                    .setShaderState(solid ? RENDERTYPE_ENTITY_CUTOUT_NO_CULL_SHADER
                            : kind == Wing.GLOW || kind == Wing.AURA ? RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER : RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(texture, true, solid || texture.getPath().startsWith("wing_paint/")))
                    .setTransparencyState(solid ? NO_TRANSPARENCY : TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setLightmapState(LIGHTMAP)
                    .setOverlayState(OVERLAY)
                    .setWriteMaskState(solid ? COLOR_DEPTH_WRITE : COLOR_WRITE);     // sans profondeur, le ciel des shaders passe devant
            types[kind.ordinal()] = create("emeraldweapons_wing_" + kind.name().toLowerCase(java.util.Locale.ROOT), DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS, 262144, true, !solid, state.createCompositeState(solid));
        }
        return types[kind.ordinal()];
    }

    /** Les effets des armes (cahier §120) : la planche de tools/weapon_fx.py, en pleine lumiere. */
    static final ResourceLocation FX_SHEET = ResourceLocation.fromNamespaceAndPath(
            com.emerald.main.EmeraldWeaponsMod.MODID, "textures/fx/weapons.png");
    /**
     * Trois passes, apres l'eau et les nuages : les cristaux, qui ecrivent la profondeur ; les traits ; puis la
     * lumiere, qui s'AJOUTE -- en fondu, un jaune qui s'eteint virait au marron. Rien d'autre que les cristaux
     * n'ecrit la profondeur : un halo pose avant l'eau y percait un trou.
     */
    static final RenderType FX_SOLID = weapon("solid", true, false);
    static final RenderType FX_LINE = weapon("line", false, false);
    static final RenderType FX_LIGHT = weapon("light", false, true);

    private static RenderType weapon(String name, boolean depth, boolean additive) {
        return create("emeraldweapons_fx_" + name, DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 65536, false, true,
                CompositeState.builder()
                        .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                        .setTextureState(new RenderStateShard.TextureStateShard(FX_SHEET, false, false))
                        .setTransparencyState(additive ? LIGHTNING_TRANSPARENCY : TRANSLUCENT_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setLightmapState(NO_LIGHTMAP)
                        .setOverlayState(NO_OVERLAY)
                        .setWriteMaskState(depth ? COLOR_DEPTH_WRITE : COLOR_WRITE)
                        .createCompositeState(false));
    }

    /**
     * LE FAISCEAU DE L'ARENE (cahier §93) : des couleurs pleines en FONDU ALPHA, pas en additif --
     * une lumiere qui s'ajoute a un ciel de jour deja clair ne se voit pas (le Vortex d'avant).
     * Sans brouillard (le nuanceur position_color n'en applique pas) : a deux mille blocs, les
     * couleurs restent pleines. Sans ecriture de profondeur mais avec son test : le relief cache
     * ce qui est derriere lui, et les couches du faisceau ne se cachent pas entre elles ; triees
     * a l'envoi, du plus loin au plus pres.
     */
    private static final RenderType BEAM = create("emeraldweapons_beam", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 1536, false, true, CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));

    public static RenderType beam() {
        return BEAM;
    }

    /**
     * LE CIEL DES METEOS (cahier §115). Trois raisons de ne pas prendre les types du jeu :
     *   - debugQuads passe par « gbuffers_basic » du pack, qui donne UNE couleur par triangle (flat) :
     *     le bas fondu du voile y devenait un quadrille. Le programme des eclairs, lui, degrade ;
     *   - le type des eclairs du jeu ECRIT la profondeur : chaque halo percait un trou rond dans ce
     *     qui se dessinait apres lui ;
     *   - « pres » : l'Obscurite de l'Eclipse noircit avec la distance. Son soleil se dessine donc a
     *     quelques blocs, et sa profondeur est repoussee au loin : les arbres le cachent toujours.
     */
    private static RenderType sky(String name, boolean additive, boolean depth, boolean near) {
        return create("emeraldweapons_sky_" + name, DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS,
                1536, false, false, CompositeState.builder()
                        .setShaderState(RENDERTYPE_LIGHTNING_SHADER)
                        .setTransparencyState(additive ? LIGHTNING_TRANSPARENCY : TRANSLUCENT_TRANSPARENCY)
                        .setCullState(CULL)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setLayeringState(near ? FAR_LAYER : NO_LAYERING)
                        .setWriteMaskState(depth ? COLOR_DEPTH_WRITE : COLOR_WRITE)
                        .createCompositeState(false));
    }

    /** Dessine a six blocs, compare comme a cent cinquante. */
    private static final RenderStateShard.LayeringStateShard FAR_LAYER = new RenderStateShard.LayeringStateShard(
            "emeraldweapons_far", () -> {
                com.mojang.blaze3d.systems.RenderSystem.polygonOffset(0.0F, 130000.0F);
                com.mojang.blaze3d.systems.RenderSystem.enablePolygonOffset();
            }, () -> {
                com.mojang.blaze3d.systems.RenderSystem.polygonOffset(0.0F, 0.0F);
                com.mojang.blaze3d.systems.RenderSystem.disablePolygonOffset();
            });

    /** La lumiere qui s'ajoute, le voile qui cache, l'ombre posee devant ; puis les deux du soleil noir. */
    static final RenderType SKY_LIGHT = sky("light", true, false, false);
    static final RenderType SKY_VEIL = sky("veil", false, true, false);
    static final RenderType SKY_SHADE = sky("shade", false, false, false);
    static final RenderType SUN_LIGHT = sky("sun_light", true, false, true);
    static final RenderType SUN_SHADE = sky("sun_shade", false, false, true);
}
