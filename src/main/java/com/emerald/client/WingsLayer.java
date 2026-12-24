package com.emerald.client;

import com.emerald.specialization.Specialization;
import com.emerald.specialization.WingSkin;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * Les ailes de specialisation, dans le dos du joueur.
 *
 * Chaque aile est une peinture attachee au torse -- elle suit le corps quand
 * il se penche -- posee derriere l'omoplate, ouverte vers l'arriere et
 * l'exterieur, qui bat lentement et plus vite quand le joueur court ou vole.
 * La texture est une aile DROITE peinte, racine en bas a gauche (voir
 * WingSkin) ; l'aile gauche est la meme texture en miroir.
 *
 * ELLES ONT DU VOLUME (cahier §123, le joueur : « elles paraissent vraiment plates »). La peinture ne change
 * pas ; ce qui la porte, si : deux faces ecartees au coeur et jointes au bord, une cambrure de vraie aile, le relief
 * des plumes, deux rangs de plumes en retrait derriere, et un ombrage que la lueur suit au lieu de l'effacer.
 * Le mouvement est dans WingMotion, la texture lissee et le relief dans WingPaints.
 *
 * ET CHAQUE APPARENCE S'ANIME (cahier §97, le joueur : « je voulais que tu
 * animes chaque skin des ailes, comme on a anime avec des frames l'epee ») :
 * par-dessus la peinture fixe, la bande d'images de ce qui bouge en elle --
 * veines, flammes, cristaux, eclairs, etoiles (WingAnims, tools/wing_anim.py).
 * Elle luit la nuit pour les apparences de lumiere ; pour les autres, elle
 * prend la lumiere du monde, comme leur peinture.
 *
 * La taille suit le palier : de deux moignons a +1 a l'envergure pleine a
 * +15, puis encore un cinquieme de plus jusqu'a +20 (cahier §96 : « les ailes
 * +20 seraient environ 20 % plus grandes »).
 *
 * A +20, deux choses de plus, choisies par le joueur : les REFLETS D'ARCENCIUM
 * SUR LE BORD DES AILES -- les sept couleurs glissent le long du lisere, une
 * bande plus claire le parcourt, et il luit la nuit ; la peinture garde ses
 * couleurs -- et, en vol d'elytre, la TRAINEE du bout des ailes (WingsTrail).
 * La poussee d'envol, la troisieme, est dans ArtifactInputClient.
 *
 * TOUTES LES AILES SONT DE LA MATIERE. Elles se rendent d'abord en decoupe
 * opaque, eclairees par le monde : c'est ce qui leur donne une ombre sous un
 * pack de shaders et un corps quand on les regarde. Les apparences de LUMIERE
 * recoivent PAR-DESSUS une seconde passe emissive, translucide, qui les fait
 * luire la nuit sans les rendre fantomatiques -- le joueur l'a dit : « chaque
 * aile doit etre cent pour cent materialisee », et les ailes emissives seules
 * etaient des vitres sans ombre.
 */
public class WingsLayer<T extends AbstractClientPlayer, M extends PlayerModel<T>> extends RenderLayer<T, M> {

    /** Envergure d'une aile a +15, en blocs. */
    private static final float FULL_SIZE = 3.4F;
    /** Ce que les ailes gagnent encore de +15 a +20 : un cinquieme. */
    private static final float GROWTH = 0.2F;
    /** La grille d'une aile, par cote (WingPaints). */
    private static final int N = WingPaints.GRID;
    /** L'epaisseur au coeur de l'aile et le relief des plumes, en part de l'envergure. */
    private static final float THICK = 0.030F;
    private static final float RELIEF = 0.012F;
    /** L'axe de l'aile peinte, de l'omoplate a la pointe, en radians : l'eventail s'ouvre de part et d'autre. */
    static final float AXIS = 0.76F;
    static final float COS_AXIS = (float) Math.cos(AXIS);
    static final float SIN_AXIS = (float) Math.sin(AXIS);
    private static final int STRIDE = 7;
    /** La cambrure se calcule en STEPS pas, jusqu'a REACH envergures ; tables de travail, relues aussitot. */
    private static final int STEPS = 32;
    private static final float REACH = 1.3F;
    static final float[] BX = new float[STEPS + 1];
    static final float[] BZ = new float[STEPS + 1];
    static final float[] OPEN = new float[STEPS + 1];
    /** Le retard de la pointe sur l'omoplate, en radians. */
    private static final float LAG = 1.5F;
    /** Opacite de la passe de lueur : assez pour luire la nuit, pas assez pour blanchir le jour. */
    private static final int GLOW_ALPHA = 150;

    /**
     * Un rang de plumes derriere l'aile : la meme peinture, plus courte, tournee (en radians, + vers le haut) et en
     * retrait. L'aile peinte reste devant, entiere ; ces rangs se voient entre et derriere ses plumes.
     */
    private record Rank(float scale, float turn, float depth, float shade, float lag) {
    }

    private static final Rank MAIN = new Rank(1.0F, 0.0F, 0.0F, 1.0F, 0.0F);
    private static final Rank[] FEATHERS = {MAIN, new Rank(0.86F, -0.17F, 0.055F, 0.66F, 0.35F), new Rank(0.90F, 0.13F, 0.100F, 0.50F, 0.65F)};
    /** Une membrane ou une aile de papillon n'a pas de rangs de plumes. */
    private static final Rank[] SINGLE = {MAIN};
    /** La sous-couche d'une aile en morceaux (WingPieces). */
    private static final Rank[] UNDER = {new Rank(1.0F, 0.0F, 0.010F, 1.0F, -0.001F)};

    /** Iris redessine tout pour son ombre : la lumiere n'en a pas. Sans Iris, toujours faux. */
    private static final java.util.function.BooleanSupplier SHADOW = shadowPass();

    private static java.util.function.BooleanSupplier shadowPass() {
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object iris = api.getMethod("getInstance").invoke(null);
            java.lang.invoke.MethodHandle test = java.lang.invoke.MethodHandles.publicLookup().unreflect(api.getMethod("isRenderingShadowPass")).bindTo(iris);
            return () -> {
                try {
                    return (boolean) test.invoke();
                } catch (Throwable e) {
                    return false;
                }
            };
        } catch (ReflectiveOperationException | LinkageError e) {
            return () -> false;
        }
    }


    public WingsLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    /** L'envergure d'une aile pour un palier. */
    public static float sizeFor(int level) {
        float t = Math.min(15, level) / 15.0F;
        float full = FULL_SIZE * (0.12F + 0.88F * (float) Math.pow(t, 0.85));
        return full * (1.0F + GROWTH * Mth.clamp(level - 15, 0, 5) / 5.0F);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffer, int light, T player, float limbSwing,
                       float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw,
                       float headPitch) {
        int level = WingsClient.level(player);
        if (level <= 0 || player.isInvisible()) {
            return;
        }
        WingSkin skin = WingsClient.skin(player);
        float size = sizeFor(level);
        WingPaints.Paint paint = WingPaints.of(skin);
        if (paint == null) {
            return;
        }
        // LE SOUVERAIN ASTRAL BAT PLUS LENT ET PLUS AMPLE : un battement de rapace, pas de moineau
        boolean astral = skin == WingSkin.SOUVERAIN_ASTRAL;
        WingMotion motion = WingMotion.of(player, ageInTicks, astral ? 0.66F : 1.0F);
        WingPieces parts = WingPieces.of(skin);
        Rank[] ranks = parts != null ? parts.billow != null ? SINGLE : UNDER : skin == WingSkin.OBSCURES || skin == WingSkin.PAPILLON ? SINGLE : FEATHERS;
        int key = skin.ordinal() * 100 + level;
        if (motion.shapes == null || motion.shapesKey != key) {
            motion.shapes = new Shape[ranks.length * 2];
            for (int k = 0; k < motion.shapes.length; k++) {
                motion.shapes[k] = new Shape(k % 2 == 0 ? -1 : 1, paint, size, ranks[k / 2], astral);
            }
            motion.shapesKey = key;
            for (int k = 0; parts != null && k < 2; k++) {
                motion.meshes[k] = new WingPieces.Mesh(parts);
            }
            motion.shapesAt = Float.NaN;
        }
        Shape[] shapes = motion.shapes;
        if (motion.shapesAt != ageInTicks) {
            motion.shapesAt = ageInTicks;
            posture(getParentModel().body.xRot, getParentModel().head.xRot, getParentModel().head.yRot - getParentModel().body.yRot);
            for (Shape shape : shapes) {
                shape.billow = parts == null ? null : parts.billow;
                shape.update(motion, ageInTicks);
                if (parts != null) {
                    int k = shape.side < 0 ? 0 : 1;
                    parts.update(motion.meshes[k], motion, shape, size, ageInTicks);
                    motion.auras[k].begin(size, ageInTicks);
                    motion.auras[k].wing(skin, motion.meshes[k], shape.side, level >= Specialization.MAX);
                }
            }
        }
        Shape[] front = {shapes[0], shapes[1]};
        // LA LUEUR VIT. Une passe emissive fixe se remarque une fois puis
        // disparait du regard ; l'astrale scintille -- deux ondes qui ne
        // battent jamais a l'unisson, comme des etoiles qui vacillent.
        int glowAlpha = GLOW_ALPHA;
        if (astral) {
            float twinkle = 0.62F + 0.22F * Mth.sin(ageInTicks * 0.19F)
                    + 0.16F * Mth.sin(ageInTicks * 0.53F + 2.1F);
            glowAlpha = (int) (255 * Mth.clamp(twinkle, 0.3F, 1.0F));
        }

        // les plus claires se lavaient en plein jour : leur lueur est retenue, leurs couleurs reviennent
        glowAlpha = (int) (glowAlpha * switch (skin) {
            case AURORE -> 0.45F;
            case GIVRE -> 0.55F;
            case PRISMATIQUES, TEMPETE -> 0.70F;
            case EMERAUDE -> 0.80F;
            default -> 1.0F;
        });

        pose.pushPose();
        getParentModel().body.translateAndRotate(pose);
        pose.translate(0.0F, 0.0F, 0.15F);            // juste derriere le dos

        // DEUX PASSES SEPAREES, ET JAMAIS DEUX TAMPONS EN MAIN.
        //
        // On tenait le tampon de la matiere ET celui de la lueur en meme temps,
        // puis on ecrivait dans les deux en alternance. Dans le MONDE cela
        // passe : les types de rendu des entites y ont chacun leur tampon
        // reserve. Dans l'INVENTAIRE, non -- la source n'en garde qu'un, et
        // demander le second TERMINE le premier. La premiere ecriture suivante
        // tombait alors sur « Not building! », et le jeu plantait des qu'on
        // ouvrait son sac avec des ailes emissives dans le dos.
        //
        // On fait donc la matiere en entier, puis la lueur en entier, en
        // reprenant le tampon a chaque fois.
        drawWings(pose, buffer.getBuffer(ModRenderTypes.wing(paint.id(), ModRenderTypes.Wing.SOLID)), shapes, light, 1.0F, 255, 0.0F);
        if (SHADOW.getAsBoolean()) {
            if (parts != null) {
                drawPieces(pose, buffer, parts, motion, skin, front, light, 0, 0, ageInTicks);
            }
            pose.popPose();
            return;
        }
        if (parts != null) {
            drawPieces(pose, buffer, parts, motion, skin, front, light, glowAlpha, level, ageInTicks);
        } else if (skin.emissive) {
            // la lueur suit l'ombrage du volume : uniforme, elle l'effacait, et l'aile redevenait une feuille
            drawWings(pose, buffer.getBuffer(ModRenderTypes.wing(paint.id(), ModRenderTypes.Wing.GLOW)), shapes,
                    LightTexture.FULL_BRIGHT, skin.tint, glowAlpha, 0.004F);
        }
        net.minecraft.resources.ResourceLocation frame = parts != null && parts.billow == null ? null : WingAnims.frame(skin, player.level().getGameTime());
        if (frame != null) {
            drawWings(pose, buffer.getBuffer(ModRenderTypes.wing(frame, skin.emissive ? ModRenderTypes.Wing.GLOW : ModRenderTypes.Wing.VEIL)),
                    front, skin.emissive ? LightTexture.FULL_BRIGHT : light, 1.0F, 255, 0.006F);
        }
        if (parts != null) {
            // la matiere vivante, par-dessus : les deux ailes dans leur repere. Ses lueurs attendent la
            // fin de l'image (WingGlow) ; dans l'inventaire, ou rien ne vient apres, elles se posent tout de suite.
            boolean later = WingsTrail.inWorld();
            for (int pass = 0; pass < (later ? 1 : 2); pass++) {
                VertexConsumer vc = buffer.getBuffer(ModRenderTypes.wing(WingAura.sheet(), pass == 0 ? ModRenderTypes.Wing.SOLID : ModRenderTypes.Wing.GLOW));
                for (int k = 0; k < 2; k++) {
                    pose.pushPose();
                    wingFrame(pose, front[k]);
                    motion.auras[k].draw(pose.last(), vc, pass == 0 ? 1.0F : WingGlow.tone(), pass == 0);
                    if (later) {
                        WingGlow.add(motion.auras[k], pose.last());
                    }
                    pose.popPose();
                }
            }
        }
        if (level >= Specialization.MAX) {
            net.minecraft.resources.ResourceLocation mask = parts != null && parts.billow == null ? null : WingMasks.of(skin);
            if (mask != null) {
                drawSheen(pose, buffer.getBuffer(ModRenderTypes.wing(mask, ModRenderTypes.Wing.GLOW)), front, ageInTicks, skin);
            }
            if (player.isFallFlying() && WingsTrail.inWorld()) {
                recordTips(pose, player, skin, front, player.level().getGameTime() + partialTick);
            }
        }
        pose.popPose();
    }

    /** Une aile en morceaux : la matiere, sa lumiere, puis le lisere des +20 ; un tampon a la fois. */
    private static void drawPieces(PoseStack pose, MultiBufferSource buffer, WingPieces parts, WingMotion motion, WingSkin skin,
                                   Shape[] sides, int light, int glowAlpha, int level, float time) {
        for (int pass = 0; pass < 4; pass++) {
            if (pass == 3 && (skin != WingSkin.PAPILLON || level < Specialization.MAX)) {
                continue;
            }
            if (pass == 1 && (!skin.emissive || glowAlpha == 0) || pass == 2 && level < Specialization.MAX) {
                continue;
            }
            VertexConsumer vc = buffer.getBuffer(ModRenderTypes.wing(pass == 2 ? parts.rim : parts.atlas,
                    pass == 0 ? ModRenderTypes.Wing.SOLID : ModRenderTypes.Wing.GLOW));
            for (int k = 0; k < 2; k++) {
                pose.pushPose();
                wingFrame(pose, sides[k]);
                if (pass == 3) {
                    parts.drawStained(pose.last(), vc, motion.meshes[k], sizeFor(level), time);
                } else if (pass == 2) {
                    parts.drawRim(pose.last(), vc, motion.meshes[k], time);
                } else {
                    WingPieces.draw(pose.last(), vc, motion.meshes[k], pass == 0 ? light : LightTexture.FULL_BRIGHT, skin.tint, glowAlpha, pass == 1);
                }
                pose.popPose();
            }
        }
    }

    /** Les transformations d'une aile, de l'omoplate a son plan (les memes pour chaque passe). */
    private static void wingFrame(PoseStack pose, Shape shape) {
        // l'omoplate : dans l'espace du modele, +y descend, -x est la droite du joueur
        pose.translate(shape.side * 0.14F, 0.17F, 0.0F);
        pose.mulPose(Axis.YP.rotationDegrees(shape.side * (-24.0F - shape.flap)));
        pose.mulPose(Axis.ZP.rotationDegrees(-shape.side * (6.0F + shape.lift)));   // les pointes montent
    }

    // ------------------------------------------------------------------ le degagement

    /** Ou s'arrete le crane derriere le cou, le corps penche, a cette image. */
    private static float headBack;
    private static float lean;

    private static void posture(float body, float pitch, float yaw) {
        // tete tournee, son coin recule ; tete levee, son sommet recule ; corps penche (accroupi), l'aile bascule vers elle
        headBack = 0.31F + 0.10F * Math.abs(Mth.sin(2 * yaw)) + 0.24F * Math.max(0, -Mth.sin(Mth.clamp(pitch, -Mth.HALF_PI, 0)));
        lean = (float) Math.tan(Mth.clamp(body, 0, 0.9F));
    }

    private static float step(float from, float to, float v) {
        float t = Mth.clamp((v - from) / (to - from), 0, 1);
        return t * t * (3 - 2 * t);
    }

    static float along(float[] table, float r) {
        float f = Mth.clamp(r / REACH, 0, 0.9999F) * STEPS;
        int k = (int) f;
        return Mth.lerp(f - k, table[k], table[k + 1]);
    }

    /**
     * LA FORME D'UNE AILE A CETTE IMAGE (cahier §123), dans le repere de l'omoplate : deux faces, dessus et
     * dessous, jointes au bord et ecartees au coeur. Chaque point de la peinture est tourne autour de
     * l'omoplate selon l'ouverture de l'eventail, puis pose sur une aile cambree qui plie avec le battement, la
     * pointe en retard. Toutes les passes lisent la meme.
     */
    static final class Shape {
        final int side;
        private final WingPaints.Paint paint;
        private final float size;
        private final Rank rank;
        private final boolean astral;
        /** Les rangs de derriere se voient a peine : une case sur quatre leur suffit. */
        private final int step;
        private final int faces;
        /** Par face, STRIDE nombres par sommet : les trois coordonnees, la normale, l'ombrage. */
        private final float[][] points;
        /** Une membrane entre ses os (WingPieces.billow) ; sinon null. */
        private float[][] billow;
        private float flap;
        private float lift;
        private float cosTurn, sinTurn, cosLift, sinLift;

        Shape(int side, WingPaints.Paint paint, float size, Rank rank, boolean astral) {
            this.side = side;
            this.paint = paint;
            this.size = size;
            this.rank = rank;
            this.astral = astral;
            this.step = rank == MAIN ? 1 : 2;
            this.faces = rank == MAIN || rank.lag < 0 ? 2 : 1;
            this.points = new float[faces][(N + 1) * (N + 1) * STRIDE];
        }

        void update(WingMotion m, float time) {
            float fly = m.flight();
            float effort = m.effort();
            float reach = (astral ? 1.4F : 1.0F) * Mth.lerp(effort, 5.5F, 17.0F);
            this.flap = Mth.lerp(fly, reach * m.stroke(rank.lag) - m.back() + side * m.drag(), -17.0F + 2.5F * m.stroke(rank.lag));
            this.lift = Mth.lerp(fly, m.raise() + 3.0F * m.stroke(rank.lag - 1.2F), 3.0F + 1.5F * m.stroke(-1.0F));
            float turn = side * (-24.0F - flap) * Mth.DEG_TO_RAD, tip = -side * (6.0F + lift) * Mth.DEG_TO_RAD;
            this.cosTurn = Mth.cos(turn);
            this.sinTurn = Mth.sin(turn);
            this.cosLift = Mth.cos(tip);
            this.sinLift = Mth.sin(tip);
            // la cambrure le long de l'envergure : l'angle a chaque distance, puis sa somme
            float wave = Mth.lerp(fly, Mth.lerp(effort, 0.09F, 0.30F), 0.06F);
            for (int k = 1; k <= STEPS; k++) {
                float r = (k - 0.5F) / STEPS * REACH;
                float a = 0.30F - 0.72F * r + wave * (float) Math.pow(r, 1.2) * m.stroke(rank.lag + LAG * r);
                BX[k] = BX[k - 1] + REACH / STEPS * Mth.cos(a);
                BZ[k] = BZ[k - 1] + REACH / STEPS * Mth.sin(a);
                OPEN[k] = m.open(r);
            }
            OPEN[0] = OPEN[1];
            float shiver = Mth.lerp(fly, 0.006F + 0.006F * effort, 0.014F);
            for (int i = 0; i <= N; i += step) {
                for (int j = 0; j <= N; j += step) {
                    if (!paint.used()[i][j]) {
                        continue;
                    }
                    float r = paint.far()[i][j];
                    float spread = paint.spread()[i][j];
                    // derriere l'omoplate, rien ne tourne : l'ornement de la racine garde sa forme
                    float opened = Mth.lerp(Math.min(1, r * 4), 1.0F, along(OPEN, r));
                    float angle = AXIS + spread * opened + rank.turn;
                    float x = r * rank.scale * Mth.cos(angle);
                    float y = r * rank.scale * Mth.sin(angle);
                    float chord = r * rank.scale * Mth.sin(angle - AXIS);
                    float px = x <= 0 ? x : along(BX, x);
                    float pz = (x <= 0 ? 0 : along(BZ, x)) - 0.55F * chord * chord - rank.depth * Math.min(1, 0.25F + r)
                            + shiver * r * r * Mth.sin(time * 0.3F - 6.0F * r + 5.0F * spread + rank.lag * 4);
                    if (billow != null) {
                        // la toile se gonfle entre les os, panneau apres panneau, et claque au vent
                        float[] cell = billow[i * (N + 1) + j];
                        pz += cell[0] * (0.035F + (0.030F + 0.03F * effort) * Mth.sin(time * (0.10F + 0.12F * effort) - cell[1] * 1.1F)
                                + 0.012F * Mth.sin(time * 0.27F - 9 * r + cell[1] * 2));
                    }
                    float body = rank.lag < 0 ? 0.004F * paint.thick()[i][j] : faces == 1 ? 0 : THICK * paint.thick()[i][j] * (1.25F - 0.7F * r) + RELIEF * paint.relief()[i][j];
                    int at = (i * (N + 1) + j) * STRIDE;
                    for (int face = 0; face < faces; face++) {
                        float[] p = points[face];
                        p[at] = side * px * size;
                        p[at + 1] = -y * size;
                        p[at + 2] = (pz + (face == 0 ? body : -body)) * size;
                        clear(p, at);
                    }
                }
            }
            shade();
        }

        /**
         * JAMAIS D'AILE DANS LE CORPS. Le joueur : « les ailes sont a l'interieur de la tete du personnage ». La racine n'avait
         * pas bouge, mais le bombe et le battement ramenaient le haut de l'aile vers l'avant, dans le crane, dont l'arriere
         * depasse le dos de deux pixels. Chaque point est donc regarde dans le repere du CORPS (les transformations de wingFrame),
         * et celui qui passerait devant l'arriere de la tete, du cou ou du dos est repousse derriere. En douceur : les couches
         * gardent leur ordre et un quart de leur ecart, et l'effet s'eteint avant les cotes.
         */
        void clear(float[] p, int at) {
            float x = p[at], y = p[at + 1], z = p[at + 2];
            float x1 = x * cosLift - y * sinLift;
            float bodyY = 0.17F + x * sinLift + y * cosLift;
            float bodyX = side * 0.14F + x1 * cosTurn + z * sinTurn;
            float near = (1 - step(0.27F, 0.80F, Math.abs(bodyX))) * (1 - step(0.75F, 1.0F, bodyY)) * step(-1.5F, -0.75F, bodyY);
            if (near <= 0) {
                return;
            }
            float bodyZ = 0.15F - x1 * sinTurn + z * cosTurn;
            float head = 1 - step(-0.04F, 0.14F, bodyY);
            float limit = Mth.lerp(head, 0.19F, headBack + 0.05F + lean * Mth.clamp(-bodyY, 0, 0.6F));
            float over = (limit - bodyZ) / 0.04F;
            float push = 0.75F * near * 0.04F * (over > 20 ? over : (float) Math.log1p(Math.exp(over)));
            p[at] = x - push * sinTurn * cosLift;
            p[at + 1] = y + push * sinTurn * sinLift;
            p[at + 2] = z + push * cosTurn;
        }

        /** Le sommet voisin s'il sert, sinon celui-ci. */
        private int near(int i, int j, int di, int dj) {
            int x = i + di;
            int y = j + dj;
            boolean ok = x >= 0 && y >= 0 && x <= N && y <= N && paint.used()[x][y];
            return ((ok ? x : i) * (N + 1) + (ok ? y : j)) * STRIDE;
        }

        /** Les normales, d'apres la forme, puis l'ombrage : clair vers le haut, sombre dans les creux. */
        private void shade() {
            for (int i = 0; i <= N; i += step) {
                for (int j = 0; j <= N; j += step) {
                    if (!paint.used()[i][j]) {
                        continue;
                    }
                    int at = (i * (N + 1) + j) * STRIDE;
                    int a = near(i, j, -step, 0);
                    int b = near(i, j, step, 0);
                    int d = near(i, j, 0, -step);
                    int e = near(i, j, 0, step);
                    float groove = 1.0F + 0.22F * Math.min(0, paint.relief()[i][j]);
                    for (int face = 0; face < faces; face++) {
                        float[] p = points[face];
                        float out = face == 0 ? 1 : -1;
                        float ux = p[b] - p[a], uy = p[b + 1] - p[a + 1], uz = p[b + 2] - p[a + 2];
                        float vx = p[e] - p[d], vy = p[e + 1] - p[d + 1], vz = p[e + 2] - p[d + 2];
                        float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
                        float sign = (nz * out < 0 ? -1 : 1) / Math.max(1.0e-6F, Mth.sqrt(nx * nx + ny * ny + nz * nz));
                        p[at + 3] = nx * sign;
                        p[at + 4] = ny * sign;
                        p[at + 5] = nz * sign;
                        // la lumiere vient d'en haut et de l'exterieur ; le modele a y vers le bas
                        float lit = -0.62F * p[at + 4] + 0.30F * side * p[at + 3] + 0.72F * out * p[at + 5];
                        p[at + 6] = rank.shade * groove * Mth.clamp(0.42F + 0.66F * lit, 0.34F, 1.0F);
                    }
                }
            }
        }

        /** Cette case (ou ce carre de quatre) a-t-elle de la matiere ? */
        boolean solid(int i, int j) {
            boolean[][] on = paint.solid();
            return on[i][j] || step == 2 && (on[i + 1][j] || on[i][j + 1] || on[i + 1][j + 1]);
        }

        /** Un point de la peinture, sur le dessus. */
        Vector3f tip(float u, float v, Vector3f out) {
            // le sommet utile le plus proche : la pointe d'une peinture n'est pas toujours au coin
            int best = 0;
            float gap = Float.MAX_VALUE;
            for (int i = 0; i <= N; i++) {
                for (int j = 0; j <= N; j++) {
                    float d = Mth.square(i - u * N) + Mth.square(j - v * N);
                    if (d < gap && paint.used()[i][j]) {
                        gap = d;
                        best = (i * (N + 1) + j) * STRIDE;
                    }
                }
            }
            return out.set(points[0][best], points[0][best + 1], points[0][best + 2]);
        }
    }

    /** Les ailes, en une passe : un seul tampon, du debut a la fin ; « off » ecarte la passe de la matiere. */
    private static void drawWings(PoseStack pose, VertexConsumer vc, Shape[] shapes, int light, float tint, int alpha, float off) {
        for (Shape shape : shapes) {
            pose.pushPose();
            wingFrame(pose, shape);
            PoseStack.Pose last = pose.last();
            int step = shape.step;
            for (int face = 0; face < (off > 0 ? 2 : shape.faces); face++) {
                // un rang de derriere n'a qu'une feuille : sa lueur se pose des deux cotes
                float[] p = shape.points[Math.min(face, shape.faces - 1)];
                float push = shape.faces == 1 && face == 1 ? -off : off;
                for (int i = 0; i < N; i += step) {
                    for (int j = 0; j < N; j += step) {
                        if (shape.solid(i, j)) {
                            vertex(vc, last, p, i, j + step, light, tint, alpha, push);
                            vertex(vc, last, p, i + step, j + step, light, tint, alpha, push);
                            vertex(vc, last, p, i + step, j, light, tint, alpha, push);
                            vertex(vc, last, p, i, j, light, tint, alpha, push);
                        }
                    }
                }
            }
            pose.popPose();
        }
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, float[] p, int i, int j, int light,
                               float tint, int alpha, float push) {
        int c = (int) (255 * Mth.clamp(p[(i * (N + 1) + j) * STRIDE + 6] * tint, 0, 1));
        put(vc, pose, p, i, j, light, c, c, c, alpha, push);
    }

    private static void put(VertexConsumer vc, PoseStack.Pose pose, float[] p, int i, int j, int light, int r, int g, int b,
                            int alpha, float push) {
        int at = (i * (N + 1) + j) * STRIDE;
        vc.addVertex(pose.pose(), p[at] + p[at + 3] * push, p[at + 1] + p[at + 4] * push, p[at + 2] + p[at + 5] * push)
                .setColor(r, g, b, alpha)
                .setUv(i / (float) N, j / (float) N)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, p[at + 3], p[at + 4], p[at + 5]);
    }

    /**
     * LES REFLETS D'ARCENCIUM des ailes +20, SUR LEUR BORD : sur le lisere de l'apparence (WingMasks), les sept
     * couleurs glissent vers la pointe, et une bande plus claire le parcourt toutes les quatre secondes. (Sur toute
     * l'aile, ils denaturaient la peinture : le joueur les a voulus sur les bordures seulement.)
     */
    private static void drawSheen(PoseStack pose, VertexConsumer vc, Shape[] shapes, float ageInTicks, WingSkin skin) {
        float band = (ageInTicks / 80.0F) % 1.0F * 1.6F - 0.3F;
        for (Shape shape : shapes) {
            pose.pushPose();
            wingFrame(pose, shape);
            PoseStack.Pose last = pose.last();
            boolean[][] solid = shape.paint.solid();
            for (int i = 0; i < N; i++) {
                float mid = (i + 0.5F) / N;
                int rgb = WingsTrail.color(skin, mid * 0.8F - ageInTicks * 0.004F);
                int alpha = (int) (255 * (0.35F + 0.45F * Math.max(0.0F, 1.0F - Math.abs(mid - band) / 0.18F)));
                int r = rgb >> 16 & 0xFF;
                int g = rgb >> 8 & 0xFF;
                int b = rgb & 0xFF;
                for (int j = 0; j < N; j++) {
                    if (!solid[i][j]) {
                        continue;
                    }
                    for (float[] p : shape.points) {
                        put(vc, last, p, i, j + 1, LightTexture.FULL_BRIGHT, r, g, b, alpha, 0.008F);
                        put(vc, last, p, i + 1, j + 1, LightTexture.FULL_BRIGHT, r, g, b, alpha, 0.008F);
                        put(vc, last, p, i + 1, j, LightTexture.FULL_BRIGHT, r, g, b, alpha, 0.008F);
                        put(vc, last, p, i, j, LightTexture.FULL_BRIGHT, r, g, b, alpha, 0.008F);
                    }
                }
            }
            pose.popPose();
        }
    }

    /**
     * Le bout des deux ailes, dans le monde, pour la trainee (WingsTrail) : le bord de la pointe,
     * au tiers haut de la peinture, la ou la forme le met. La pile de poses d'une entite part de la
     * camera : il suffit de lui rajouter sa position. Un point a plus de huit blocs du joueur vient
     * d'une autre passe (une ombre de shader) : on l'ecarte.
     */
    private static void recordTips(PoseStack pose, AbstractClientPlayer player, WingSkin skin, Shape[] shapes, double time) {
        net.minecraft.world.phys.Vec3 cam = net.minecraft.client.Minecraft.getInstance().gameRenderer
                .getMainCamera().getPosition();
        net.minecraft.world.phys.Vec3[] tips = new net.minecraft.world.phys.Vec3[2];
        Vector3f p = new Vector3f();
        for (int k = 0; k < 2; k++) {
            Shape shape = shapes[k];
            pose.pushPose();
            wingFrame(pose, shape);
            shape.tip(0.93F, 0.1F, p);
            pose.last().pose().transformPosition(p);
            tips[k] = new net.minecraft.world.phys.Vec3(p.x() + cam.x, p.y() + cam.y, p.z() + cam.z);
            pose.popPose();
        }
        if (tips[0].distanceToSqr(player.position()) < 64.0 && tips[1].distanceToSqr(player.position()) < 64.0) {
            WingsTrail.record(player.getUUID(), tips[0], tips[1], time, skin);
        }
    }
}
