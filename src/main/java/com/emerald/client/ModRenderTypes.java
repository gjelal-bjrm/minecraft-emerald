package com.emerald.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.Util;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Function;

/**
 * Les types de rendu de la maison.
 *
 * LE LISERE. Pour dessiner le CONTOUR d'un corps et rien d'autre, on rend une
 * coque un peu plus grande que lui en ne gardant que ses faces ARRIERE. Les
 * faces arriere sont, par construction, de l'autre cote du corps : partout ou
 * le corps est devant, le test de profondeur les cache ; elles ne survivent
 * qu'au bord de la silhouette, la ou la coque deborde. Ce qui reste a l'ecran
 * est un trait de la largeur du debord -- une ligne de lumiere autour de la
 * piece, jamais par-dessus. C'est le vieux tour des contours de dessin anime.
 *
 * LA PREMIERE TENTATIVE INVERSAIT L'ELIMINATION DANS L'ETAT GL (glCullFace
 * GL_FRONT) : en jeu, la coque s'est dessinee PLEINE -- l'ordre n'a pas
 * survecu au pipeline (Embeddium reprend l'etat a son compte). On ne touche
 * donc plus au pilote : on retourne les faces ELLES-MEMES en inversant l'ordre
 * des sommets de chaque quad ({@link Flipped}). Une face avant retournee est
 * une face arriere ; l'elimination ordinaire fait le reste, quel que soit le
 * moteur de rendu.
 */
public final class ModRenderTypes extends RenderType {

    private ModRenderTypes(String name, VertexFormat format, VertexFormat.Mode mode, int size,
                           boolean affectsCrumbling, boolean sortOnUpload, Runnable setup,
                           Runnable clear) {
        super(name, format, mode, size, affectsCrumbling, sortOnUpload, setup, clear);
    }

    private static final Function<ResourceLocation, RenderType> RIM = Util.memoize(texture ->
            create("emeraldweapons_rim", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS,
                    1536, false, true, CompositeState.builder()
                            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                            .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setCullState(CULL)
                            .setDepthTestState(LEQUAL_DEPTH_TEST)
                            .setLightmapState(NO_LIGHTMAP)
                            .setOverlayState(NO_OVERLAY)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)));

    /** Le lisere : translucide, insensible a la lumiere ; a nourrir par {@link #flipped}. */
    public static RenderType rim(ResourceLocation texture) {
        return RIM.apply(texture);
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

    /** Le meme tampon, les faces retournees : ce qui etait devant passe derriere. */
    public static VertexConsumer flipped(VertexConsumer inner) {
        return new Flipped(inner);
    }

    /**
     * Retourne chaque quad en emettant ses quatre sommets a l'envers.
     *
     * Le modele ecrit un sommet par appel a addVertex, puis ses attributs
     * (couleur, texture, superposition, lumiere, normale) sur ce sommet
     * courant. On retient les quatre sommets d'un quad et on les rejoue dans
     * l'ordre inverse : le sens de parcours change, la face aussi.
     */
    private static final class Flipped implements VertexConsumer {
        private final VertexConsumer inner;
        private final float[][] pos = new float[4][3];
        private final int[][] colour = new int[4][4];
        private final float[][] uv = new float[4][2];
        private final int[][] overlay = new int[4][2];
        private final int[][] light = new int[4][2];
        private final float[][] normal = new float[4][3];
        private final boolean[] hasColour = new boolean[4];
        private final boolean[] hasUv = new boolean[4];
        private final boolean[] hasOverlay = new boolean[4];
        private final boolean[] hasLight = new boolean[4];
        private final boolean[] hasNormal = new boolean[4];
        private int count = -1;

        private Flipped(VertexConsumer inner) {
            this.inner = inner;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            this.count++;
            if (this.count == 4) {
                this.flush();
                this.count = 0;
            }
            int i = this.count;
            this.pos[i][0] = x;
            this.pos[i][1] = y;
            this.pos[i][2] = z;
            this.hasColour[i] = this.hasUv[i] = this.hasOverlay[i] = this.hasLight[i]
                    = this.hasNormal[i] = false;
            if (i == 3) {
                // le quad est complet des que son quatrieme sommet a ses attributs :
                // on le rejoue au prochain addVertex, ou a la fin (voir flushIfComplete)
            }
            return this;
        }

        private void flush() {
            for (int i = 3; i >= 0; i--) {
                this.inner.addVertex(this.pos[i][0], this.pos[i][1], this.pos[i][2]);
                if (this.hasColour[i]) {
                    this.inner.setColor(this.colour[i][0], this.colour[i][1],
                            this.colour[i][2], this.colour[i][3]);
                }
                if (this.hasUv[i]) {
                    this.inner.setUv(this.uv[i][0], this.uv[i][1]);
                }
                if (this.hasOverlay[i]) {
                    this.inner.setUv1(this.overlay[i][0], this.overlay[i][1]);
                }
                if (this.hasLight[i]) {
                    this.inner.setUv2(this.light[i][0], this.light[i][1]);
                }
                if (this.hasNormal[i]) {
                    this.inner.setNormal(-this.normal[i][0], -this.normal[i][1], -this.normal[i][2]);
                }
            }
        }

        /** A appeler quand le modele a fini : rejoue le dernier quad retenu. */
        void finish() {
            if (this.count == 3) {
                this.flush();
            }
            this.count = -1;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            int i = this.count;
            this.colour[i][0] = r;
            this.colour[i][1] = g;
            this.colour[i][2] = b;
            this.colour[i][3] = a;
            this.hasColour[i] = true;
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            int i = this.count;
            this.uv[i][0] = u;
            this.uv[i][1] = v;
            this.hasUv[i] = true;
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            int i = this.count;
            this.overlay[i][0] = u;
            this.overlay[i][1] = v;
            this.hasOverlay[i] = true;
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            int i = this.count;
            this.light[i][0] = u;
            this.light[i][1] = v;
            this.hasLight[i] = true;
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            int i = this.count;
            this.normal[i][0] = x;
            this.normal[i][1] = y;
            this.normal[i][2] = z;
            this.hasNormal[i] = true;
            return this;
        }
    }

    /** Termine un tampon retourne : rejoue le dernier quad. */
    public static void finish(VertexConsumer flipped) {
        if (flipped instanceof Flipped f) {
            f.finish();
        }
    }
}
