package com.emerald.client;

import com.emerald.main.EmeraldWeaponsMod;
import com.emerald.specialization.WingSkin;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.Mth;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.Reader;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/**
 * LES MORCEAUX D'UNE AILE (cahier §123, le joueur : « quelque chose de vivant, pas juste une image statique [...]
 * differentes flammes, differentes plumes qui bougent ; pour le cristal, des cristaux »).
 *
 * tools/wing_pieces.py coupe la peinture le long de ses propres plumes. Ici, chacune devient un volume -- bombe
 * pour une plume, taille a facettes pour un cristal -- avec sa charniere, a sa base, et son mouvement a elle. Au
 * repos, les morceaux recomposent la peinture ; dessous, une sous-couche sombre bouche ce qui s'ecarte.
 */
final class WingPieces {

    enum Matter { FLAMME, CRISTAL, PLUME, VOILE, MEMBRANE, LOBE }

    /** Un morceau ; les distances en part de la peinture, l'origine a l'omoplate, y vers le haut. */
    private record Piece(int kind, float x, float y, float ax, float ay, float s0, float s1, float[] lo, float[] hi,
                         float across, float u, float v, int along, int wide, float reach, float turn, float phase, float half, boolean edge) {
    }

    /** Une aile prete a poser : ses quads, STRIDE nombres par sommet. */
    static final class Mesh {
        final float[] data;
        /** Les grandes plumes, telles que posees : base, pointe, distance ; WingAura s'y accroche. */
        final float[][] anchor;
        int anchors;

        Mesh(WingPieces parts) {
            this.data = new float[parts.quads * 4 * STRIDE];
            this.anchor = new float[Math.max(parts.pieces.length, CLAWS.length)][7];
        }
    }

    /** position, normale, ombrage, u, v, eclat, distance a l'omoplate. */
    private static final int STRIDE = 11;
    private static final int STATIONS = 8;
    /** Les griffes des Obscures, d'un seul tenant : leur base et leur pointe, sur la peinture. */
    static final float[][] CLAWS = {{0.84F, 0.05F, 0.99F, 0.12F}, {0.90F, 0.34F, 0.98F, 0.46F}, {0.79F, 0.57F, 0.82F, 0.71F}, {0.54F, 0.80F, 0.49F, 0.94F},
            {0.26F, 0.88F, 0.29F, 0.98F}, {0.58F, 0.22F, 0.55F, 0.16F}, {0.38F, 0.42F, 0.36F, 0.35F}};
    private static final Map<WingSkin, Optional<WingPieces>> ALL = new EnumMap<>(WingSkin.class);

    final Matter matter;
    final ResourceLocation atlas;
    final ResourceLocation rim;
    private final float scale;
    private final Piece[] pieces;
    final int quads;
    /** Une membrane d'un seul tenant : par point de la grille, de combien elle gonfle et son panneau ; sinon null. */
    @Nullable
    final float[][] billow;
    private final Gait gait;

    /**
     * CHAQUE AILE A SA FACON DE BOUGER : la vitesse, puis de combien ses plumes pivotent, tournent sur leur axe, se
     * soulevent, se tordent ; et si elles battent comme un coeur ou sursautent.
     */
    private record Gait(float speed, float turn, float roll, float ruffle, float wave, float waveSpeed) {
        static Gait of(WingSkin skin) {
            return switch (skin) {
                case BRAISE -> new Gait(1.35F, 0.026F, 0.16F, 0.050F, 0.040F, 0.8F);
                case PRISMATIQUES -> new Gait(0.90F, 0.018F, 0.30F, 0.035F, 0, 1);
                case RUBIS -> new Gait(0.80F, 0.010F, 0.10F, 0.080F, 0, 1);
                case AURORE -> new Gait(0.50F, 0.030F, 0.12F, 0.050F, 0.055F, 0.42F);
                case PIERRES_PRECIEUSES -> new Gait(0.65F, 0.012F, 0.20F, 0.040F, 0, 1);
                case TEMPETE -> new Gait(1.40F, 0.016F, 0.10F, 0.065F, 0.020F, 1.5F);
                case EMERAUDE -> new Gait(0.62F, 0.026F, 0.14F, 0.055F, 0.010F, 0.4F);
                case GIVRE -> new Gait(0.70F, 0.018F, 0.09F, 0.075F, 0.022F, 0.5F);
                case SOUVERAIN_ASTRAL -> new Gait(0.55F, 0.022F, 0.10F, 0.100F, 0.018F, 0.4F);
                default -> new Gait(0.60F, 0, 0, 0, 0, 1);
            };
        }
    }

    private final WingSkin skin;

    // tables de travail, relues aussitot : un morceau a neuf stations de cinq points au plus, sur deux faces
    private static final float[][][] P = new float[2][(STATIONS + 1) * 5][3];
    private static final float[][] UV = new float[(STATIONS + 1) * 5][2];

    private WingPieces(Matter matter, WingSkin skin, float scale, Piece[] pieces, @Nullable float[][] billow) {
        this.skin = skin;
        this.gait = Gait.of(skin);
        this.billow = billow;
        this.matter = matter;
        this.atlas = WingPaints.register("pieces/" + skin.id(), "wing_paint/pieces_" + skin.id());
        this.rim = WingPaints.register("pieces/" + skin.id() + "_rim", "wing_paint/rim_" + skin.id());
        this.scale = scale;
        this.pieces = pieces;
        int n = 0;
        for (Piece p : pieces) {
            n += p.along * p.wide * faces(p);
        }
        this.quads = n;
    }

    static void clear() {
        ALL.clear();
    }

    @Nullable
    static WingPieces of(WingSkin skin) {
        return ALL.computeIfAbsent(skin, k -> Optional.ofNullable(load(k))).orElse(null);
    }

    @Nullable
    private static WingPieces load(WingSkin skin) {
        Optional<Resource> file = Minecraft.getInstance().getResourceManager().getResource(ResourceLocation.fromNamespaceAndPath(
                EmeraldWeaponsMod.MODID, "textures/wings/pieces/" + skin.id() + ".json"));
        if (file.isEmpty()) {
            return null;
        }
        try (Reader in = file.get().openAsReader()) {
            JsonObject json = JsonParser.parseReader(in).getAsJsonObject();
            JsonArray list = json.getAsJsonArray("pieces");
            Matter matter = Matter.valueOf(json.get("material").getAsString().toUpperCase(java.util.Locale.ROOT));
            java.util.List<Piece> behind = new java.util.ArrayList<>();
            Piece[] pieces = new Piece[list.size()];
            for (int i = 0; i < pieces.length; i++) {
                JsonObject o = list.get(i).getAsJsonObject();
                float[] base = floats(o, "base");
                float[] axis = floats(o, "axis");
                float[] s = floats(o, "along");
                float[] at = floats(o, "at");
                float[] lo = floats(o, "lo");
                float[] hi = floats(o, "hi");
                float half = 0;
                for (int k = 0; k <= STATIONS; k++) {
                    half = Math.max(half, (hi[k] - lo[k]) * 0.5F);
                }
                float x = base[0] - skin.rootU;
                float y = skin.rootV - base[1];
                float tx = x + axis[0] * s[1];
                float ty = y - axis[1] * s[1];
                float len = s[1] - s[0];
                pieces[i] = new Piece(o.get("kind").getAsInt(), x, y, axis[0], -axis[1], s[0], s[1], lo, hi, o.get("across").getAsFloat(),
                        at[0], at[1], len > 0.30F ? 8 : len > 0.08F ? 4 : 2, matter != Matter.CRISTAL && len > 0.30F ? 4 : 2,
                        Mth.sqrt(tx * tx + ty * ty), (float) Math.atan2(ty, tx) - WingsLayer.AXIS, i * 2.399963F % Mth.TWO_PI, half, o.get("rim").getAsInt() > 0);
                Piece p = pieces[i];
                if (p.kind == 1 && len > 0.24F && matter != Matter.LOBE) {
                    // LE SECOND PLUMAGE : les grandes plumes, retournees, d'une autre taille, glissees entre les premieres
                    // toujours vers le coeur de l'aile, et plus courtes : rien ne depasse de la silhouette
                    float slip = p.turn > 0 ? -0.11F : 0.11F;
                    float ca = Mth.cos(slip);
                    float sa = Mth.sin(slip);
                    float grow = 0.76F + 0.12F * (0.5F + 0.5F * Mth.sin(i * 3.7F));
                    behind.add(new Piece(3, x * ca - y * sa, x * sa + y * ca, p.ax * ca - p.ay * sa, p.ax * sa + p.ay * ca, p.s0, p.s1, p.lo, p.hi, p.across,
                            p.u, p.v, 8, 2, p.reach, p.turn + slip, p.phase + 1.9F, grow, false));
                }
            }
            behind.addAll(java.util.Arrays.asList(pieces));
            float[][] billow = null;
            if (json.has("billow")) {
                JsonArray cells = json.getAsJsonArray("billow");
                billow = new float[cells.size()][];
                for (int i = 0; i < billow.length; i++) {
                    JsonArray cell = cells.get(i).getAsJsonArray();
                    billow[i] = new float[]{cell.get(0).getAsFloat(), cell.get(1).getAsFloat()};
                }
            }
            return new WingPieces(matter, skin, json.get("scale").getAsFloat(), behind.toArray(new Piece[0]), billow);
        } catch (IOException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(EmeraldWeaponsMod.MODID).warn("ailes : morceaux illisibles pour {} ({})", skin.id(), e.toString());
            return null;
        }
    }

    private static float[] floats(JsonObject o, String key) {
        JsonArray a = o.getAsJsonArray(key);
        float[] out = new float[a.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = a.get(i).getAsFloat();
        }
        return out;
    }

    /** Pose tous les morceaux d'une aile ; les tables de cambrure (WingsLayer.bend) viennent d'etre remplies. */
    void update(Mesh mesh, WingMotion m, WingsLayer.Shape shape, float size, float time) {
        int side = shape.side;
        float effort = m.effort();
        float fly = m.flight();
        float wind = 1 + 1.1F * effort + 1.4F * fly;
        int at = 0;
        mesh.anchors = 0;
        for (Piece p : pieces) {
            boolean shard = p.kind == 2;
            boolean behind = p.kind == 3;
            boolean feather = p.kind == 1 || behind;
            float grow = behind ? p.half : 1;
            float dx = 0;
            float dy = 0;
            float lift = 0;
            float roll = 0;
            float turn = 0;
            float bend = 0;
            float slope = 0.02F + 0.12F * Mth.clamp(1 - p.reach * 1.4F, 0, 1);       // les petites plumes se herissent
            if (shard) {
                if (matter == Matter.FLAMME || matter == Matter.VOILE || matter == Matter.MEMBRANE) {
                    // une escarbille : elle nait dans l'aile, monte, tourne et s'eteint
                    float life = (time / (70 + 40 * (p.phase / Mth.TWO_PI)) + p.phase) % 1.0F;
                    grow = Mth.sin(Mth.PI * life) * 1.15F;
                    dx = 0.10F * (life - 0.4F) + 0.015F * Mth.sin(time * 0.09F + p.phase * 3);
                    dy = 0.17F * (life - 0.4F);
                    turn = 0.7F * Mth.sin(time * 0.06F + p.phase);
                    roll = time * 0.10F + p.phase;
                } else {
                    // un eclat de cristal : il flotte a sa place et tourne sur lui-meme
                    dx = 0.014F * Mth.sin(time * 0.045F + p.phase);
                    dy = 0.024F * Mth.sin(time * 0.060F + p.phase * 2);
                    roll = time * 0.055F * (p.phase > Mth.PI ? 1 : -1) + p.phase;
                    turn = 0.16F * Mth.sin(time * 0.035F + p.phase);
                }
                lift = 0.02F * Mth.sin(time * 0.05F + p.phase);
            } else if (matter == Matter.LOBE) {
                // deux ailes par cote : l'arriere suit l'avant ; puis elles se posent
                float rest = 0.55F + 0.45F * Mth.sin(time * 0.021F);
                float beat = Mth.sin(time * (0.13F + 0.32F * effort) - (p.reach > 0.75F ? 0 : 1.1F));
                // toujours vers l'arriere : a mi-battement, l'aile passait devant l'epaule
                slope = p.kind == 0 ? 0 : 0.05F + (0.20F * rest + 0.22F * effort) * (0.5F + 0.5F * beat) * (1 - 0.6F * fly);
                turn = p.kind == 0 ? 0 : 0.035F * Mth.sin(time * 0.06F - (p.reach > 0.75F ? 0 : 1.4F));
            } else if (feather) {
                // une risee court de l'omoplate a la pointe ; chaque plume y repond a sa facon, et le second plumage a
                // contretemps, plus lentement : les deux couches ne bougent jamais ensemble
                float beat = gait.speed * (behind ? 0.62F : 1);
                float gust = Mth.sin(time * beat * (0.085F + 0.10F * effort) - 4.5F * p.reach + 0.5F * Mth.sin(p.phase) + (behind ? 2.4F : 0));
                float own = Mth.sin(time * beat * 0.057F * (0.8F + 0.06F * p.phase) + p.phase);
                if (skin == WingSkin.RUBIS) {
                    gust = 2 * WingAura.beat(time - 9 * p.reach) - 0.4F;             // un coeur : l'onde part de l'omoplate
                } else if (skin == WingSkin.TEMPETE) {
                    float shock = Math.max(0, 1 - (time * 0.9F + p.phase * 9) % 46 / 7);
                    own += 1.6F * shock * Mth.sin(time * 2.1F + p.phase);             // une decharge : la plume sursaute
                }
                // une longue plume ne s'ecarte guere : loin de l'omoplate, le moindre angle en faisait une patte
                float amp = wind * (behind ? 1.2F : 1) * (1.15F - 0.65F * Math.min(1, p.reach));
                turn = gait.turn * (gust + 0.8F * own) * amp;
                roll = gait.roll * (own + 0.4F * gust) * (behind ? 1.4F : 1);
                slope += gait.ruffle * (gust + 0.5F * own) * amp;
                bend = gait.wave * (0.7F + 0.3F * wind);
                lift = 0.010F * (1 + own);
            }
            float open = feather ? p.turn * (WingsLayer.along(WingsLayer.OPEN, p.reach) - 1) * Math.min(1, p.reach * 4) : 0;
            float co = Mth.cos(open);
            float si = Mth.sin(open);
            float ax = p.ax * Mth.cos(turn) - p.ay * Mth.sin(turn);
            float ay = p.ax * Mth.sin(turn) + p.ay * Mth.cos(turn);
            float cr = Mth.cos(roll);
            float sr = Mth.sin(roll);
            // les petites plumes devant, les grandes derriere elles, le second plumage tout au fond
            float layer = matter == Matter.LOBE ? (p.kind == 0 ? 0.004F : 0) : behind ? -0.055F - 0.02F * (p.phase % 1) : p.kind == 0 ? 0.085F : 0.080F * Mth.clamp(1.1F - p.reach, 0, 1);
            if (behind) {
                slope *= 0.5F;
            }
            float thick = behind ? 0.012F : matter == Matter.LOBE ? 0.007F : Math.min(0.030F, p.half * (matter == Matter.CRISTAL ? 0.45F : 0.28F));
            int w = p.wide;
            for (int k = 0; k <= p.along; k++) {
                int q = k * STATIONS / p.along;
                float t = k / (float) p.along;
                float s = Mth.lerp(t, p.s0, p.s1);
                float lo = p.lo[q];
                float hi = p.hi[q];
                float full = matter == Matter.CRISTAL ? Math.min(1, Math.min(t * 4 + 0.15F, (1 - t) * 2.6F))
                        : Math.min(1, Math.min(t * 3 + 0.3F, (1 - t) * 2.2F));
                // la flamme se tord : une onde part de la base et s'amplifie jusqu'a la pointe, qui s'allonge et se retire
                float len = p.s1 - p.s0;
                float swing = bend == 0 ? 0 : bend * len * t * t * (Mth.sin(time * 0.21F * gait.waveSpeed - 5.5F * t + p.phase)
                        + 0.45F * Mth.sin(time * 0.37F * gait.waveSpeed - 9 * t + p.phase * 2));
                
                for (int j = 0; j <= w; j++) {
                    float f = j / (float) w;
                    float c = Mth.lerp(f, lo, hi);
                    float cc = behind ? -c : c;                      // le second plumage est retourne : ce n'est pas une copie
                    float round = matter == Matter.CRISTAL ? 1 - Math.abs(2 * f - 1) : Mth.sqrt(Math.max(0, 1 - (2 * f - 1) * (2 * f - 1)));
                    float h = thick * full * round;
                    int id = k * (w + 1) + j;
                    UV[id][0] = p.u + (s - p.s0) * scale;
                    UV[id][1] = p.v + (c - p.across) * scale;
                    for (int face = 0; face < 2; face++) {
                        float hh = face == 0 ? h : -h;
                        float ls = s * grow;
                        float lc = (cc * cr - hh * sr) * grow + swing;
                        float lz = (cc * sr + hh * cr) * grow;
                        float x = p.x + dx + ls * ax + lc * ay;
                        float y = p.y + dy + ls * ay - lc * ax;
                        float rx = x * co - y * si;
                        float ry = x * si + y * co;
                        float chord = ry * WingsLayer.COS_AXIS - rx * WingsLayer.SIN_AXIS;
                        float z = (rx <= 0 ? 0 : WingsLayer.along(WingsLayer.BZ, rx)) - 0.55F * chord * chord
                                + lz + layer + lift + slope * Math.max(0, ls);
                        float[] o = P[face][id];
                        o[0] = side * (rx <= 0 ? rx : WingsLayer.along(WingsLayer.BX, rx)) * size;
                        o[1] = -ry * size;
                        o[2] = z * size;
                        shape.clear(o, 0);
                    }
                }
            }
            if (p.kind == 1 && p.s1 - p.s0 > 0.20F) {
                float[] a = P[0][w / 2];
                float[] b = P[0][p.along * (w + 1) + w / 2];
                float[] q = mesh.anchor[mesh.anchors++];
                System.arraycopy(a, 0, q, 0, 3);
                System.arraycopy(b, 0, q, 3, 3);
                q[6] = p.reach;
            }
            at = emit(mesh.data, at, p, side, time);
        }
        if (billow != null) {
            for (float[] claw : CLAWS) {
                float[] q = mesh.anchor[mesh.anchors++];
                for (int e = 0; e < 2; e++) {
                    float x = claw[e * 2] - skin.rootU;
                    float y = skin.rootV - claw[e * 2 + 1];
                    float r = Mth.sqrt(x * x + y * y);
                    float a = (float) Math.atan2(y, x) - WingsLayer.AXIS;
                    a = WingsLayer.AXIS + a * WingsLayer.along(WingsLayer.OPEN, r);
                    float chord = r * Mth.sin(a - WingsLayer.AXIS);
                    q[e * 3] = side * WingsLayer.along(WingsLayer.BX, r * Mth.cos(a)) * size;
                    q[e * 3 + 1] = -r * Mth.sin(a) * size;
                    q[e * 3 + 2] = (WingsLayer.along(WingsLayer.BZ, r * Mth.cos(a)) - 0.55F * chord * chord) * size;
                    q[6] = r;
                }
            }
        }
    }

    /** De quoi poser une normale par sommet (une plume) ou par facette (un cristal). */
    private static final float[][] NORMALS = new float[(STATIONS + 1) * 5][3];

    private static void normal(float[] a, float[] b, float[] c, float[] d, float sign, float[] out) {
        float ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2];
        float vx = d[0] - c[0], vy = d[1] - c[1], vz = d[2] - c[2];
        float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        float o = sign / Math.max(1.0e-9F, Mth.sqrt(nx * nx + ny * ny + nz * nz));
        out[0] = nx * o;
        out[1] = ny * o;
        out[2] = nz * o;
    }

    /**
     * Les quads d'un morceau, avec leur lumiere : une facette d'un seul ton pour un cristal, un galbe pour une plume. Une
     * plume n'a qu'une face, bombee, visible des deux cotes ; un cristal en a deux.
     */
    private int emit(float[] out, int at, Piece p, int side, float time) {
        int w = p.wide;
        boolean facet = matter == Matter.CRISTAL && p.kind != 3;
        // un revers de cristal laisse passer le jour ; le second plumage reste dans l'ombre du premier
        float floor = facet || p.kind == 2 ? 0.62F : 0.42F;
        float dim = p.kind == 3 ? 0.66F : 1;
        float heat = 0.5F + 0.5F * Mth.sin(time * 0.11F - 7 * p.reach + p.phase);
        float gx = side * Mth.sin(time * 0.04F) * 0.8F;
        float gz = 0.55F + 0.3F * Mth.cos(time * 0.031F);
        for (int face = 0; face < faces(p); face++) {
            float sign = face == 0 ? 1 : -1;
            float flip = (p.kind == 3 ? -sign : sign) * side;
            float[][] v = P[face];
            if (!facet) {
                for (int k = 0; k <= p.along; k++) {
                    for (int j = 0; j <= w; j++) {
                        normal(v[Math.max(0, k - 1) * (w + 1) + j], v[Math.min(p.along, k + 1) * (w + 1) + j],
                                v[k * (w + 1) + Math.max(0, j - 1)], v[k * (w + 1) + Math.min(w, j + 1)], flip, NORMALS[k * (w + 1) + j]);
                    }
                }
            }
            for (int k = 0; k < p.along; k++) {
                for (int j = 0; j < w; j++) {
                    float[] n = NORMALS[0];
                    float lit = 0;
                    float spark = 0;
                    if (facet) {
                        int row = (k + (k == 0 ? 1 : 0)) * (w + 1);
                        normal(v[k * (w + 1) + j], v[(k + 1) * (w + 1) + j], v[row + j], v[row + j + 1], flip, n);
                        lit = -0.62F * n[1] + 0.30F * side * n[0] + 0.72F * sign * n[2];
                        // une lumiere tourne lentement : chaque facette s'allume quand elle lui fait face
                        float g = Mth.clamp(n[0] * gx - n[1] * 0.45F + n[2] * sign * gz, 0, 1);
                        g *= g;
                        g *= g;
                        spark = Math.min(1, g * g * 1.1F);
                    }
                    for (int corner = 0; corner < 4; corner++) {
                        int kk = k + (corner == 1 || corner == 2 ? 1 : 0);
                        int id = kk * (w + 1) + j + (corner < 2 ? 1 : 0);
                        if (!facet) {
                            n = NORMALS[id];
                            lit = -0.62F * n[1] + 0.30F * side * n[0] + 0.72F * sign * n[2];
                            spark = heat * (kk / (float) p.along) * 0.8F;
                        }
                        float[] q = v[id];
                        out[at] = q[0];
                        out[at + 1] = q[1];
                        out[at + 2] = q[2];
                        out[at + 3] = n[0];
                        out[at + 4] = n[1];
                        out[at + 5] = n[2];
                        out[at + 6] = dim * Mth.clamp(0.42F + 0.64F * lit, floor, 1.0F);
                        out[at + 7] = UV[id][0];
                        out[at + 8] = UV[id][1];
                        out[at + 9] = spark;
                        out[at + 10] = p.edge ? p.reach : -1;
                        at += STRIDE;
                    }
                }
            }
        }
        return at;
    }

    private int faces(Piece p) {
        return matter == Matter.CRISTAL && p.kind != 3 || p.kind == 2 ? 2 : 1;
    }

    /** La matiere (glow faux) ou sa lumiere, qui suit l'ombrage et s'avive sur les eclats. */
    static void draw(PoseStack.Pose pose, VertexConsumer vc, Mesh mesh, int light, float tint, int alpha, boolean glow) {
        float[] d = mesh.data;
        float push = glow ? 0.003F : 0;
        for (int i = 0; i < d.length; i += STRIDE) {
            float shade = glow ? Math.min(1, d[i + 6] + 0.5F * d[i + 9]) * tint : d[i + 6];
            int c = (int) (255 * Math.min(1, shade));
            int a = glow ? Math.min(255, (int) (alpha * (0.70F + 0.9F * d[i + 9]))) : 255;
            put(pose, vc, d, i, push, light, c, c, c, a);
        }
    }

    /**
     * LE VITRAIL S'ALLUME (le +20 du Papillon) : une vague de lumiere passe de l'omoplate au bord, et la peinture ELLE-MEME
     * s'eclaire a son passage, carreau apres carreau, comme un vitrail quand le soleil le traverse. Rien n'est pose dessus.
     */
    void drawStained(PoseStack.Pose pose, VertexConsumer vc, Mesh mesh, float size, float time) {
        float[] d = mesh.data;
        for (int i = 0; i < d.length; i += STRIDE) {
            float lit = stained(Mth.sqrt(d[i] * d[i] + d[i + 1] * d[i + 1]) / size, time);
            if (lit > 0.02F) {
                put(pose, vc, d, i, 0.004F, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, 255, 255, 255, (int) (235 * lit));
            } else {
                put(pose, vc, d, i, 0.004F, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, 255, 255, 255, 0);
            }
        }
    }

    /** La vague a cette distance de l'omoplate (en envergures), de 0 a 1. */
    static float stained(float r, float time) {
        float t = time * 0.0105F - 0.75F * r;
        t -= Mth.floor(t);
        return t < 0.42F ? Mth.square(Mth.sin(Mth.PI * t / 0.42F)) : 0;
    }

    /** Le milieu du carreau numero k ; faux s'il n'y en a plus. */
    static boolean cell(Mesh mesh, int k, float[] out) {
        int i = k * 4 * STRIDE;
        if (i >= mesh.data.length) {
            return false;
        }
        for (int c = 0; c < 3; c++) {
            out[c] = (mesh.data[i + c] + mesh.data[i + STRIDE + c] + mesh.data[i + 2 * STRIDE + c] + mesh.data[i + 3 * STRIDE + c]) / 4;
        }
        return true;
    }

    /** Le lisere des +20, dans la lumiere de l'aile : une onde le parcourt, de l'omoplate a la pointe. */
    void drawRim(PoseStack.Pose pose, VertexConsumer vc, Mesh mesh, float time) {
        float[] d = mesh.data;
        for (int i = 0; i < d.length; i += STRIDE) {
            float t = d[i + 10];
            if (t < 0) {
                i += STRIDE * 3;                                          // tout le quad : cette plume n'est pas au bord
                continue;
            }
            float band = Math.max(0, 1 - Math.abs(((time * 0.014F - t) % 1.4F + 1.4F) % 1.4F - 0.3F) / 0.3F);
            int rgb = WingsTrail.color(skin, t * 0.8F - time * 0.004F);
            put(pose, vc, d, i, 0.005F, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, (int) (50 + 120 * band));
        }
    }

    private static void put(PoseStack.Pose pose, VertexConsumer vc, float[] d, int i, float push, int light, int r, int g, int b, int a) {
        vc.addVertex(pose.pose(), d[i] + d[i + 3] * push, d[i + 1] + d[i + 4] * push, d[i + 2] + d[i + 5] * push)
                .setColor(r, g, b, a).setUv(d[i + 7], d[i + 8]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(pose, d[i + 3], d[i + 4], d[i + 5]);
    }
}
