package com.emerald.client;

import com.emerald.weather.Weather;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * CE QUI OCCUPE LE CIEL DE CHAQUE METEO (cahier §115).
 *
 * Une meteo se reconnaissait a ses particules, a hauteur de genou ; le ciel, lui, n'etait que teinte.
 * Chacune y a desormais sa piece maitresse, dessinee loin et grand :
 *   - la Nuit et l'Orage : des ECLAIRS GEANTS a l'horizon, ramifies, que le tonnerre suit de loin ;
 *   - les Meteores : des ETOILES DE FEU qui barrent le ciel et embrasent l'horizon en touchant ;
 *   - la Dechirure : le CIEL FENDU, une plaie noire bordee de lumiere, qui s'ouvre avant un choc ;
 *   - l'Eclipse : le SOLEIL NOIR et sa couronne de sang ;
 *   - l'Embellie : l'ARC-EN-CIEL, double, en face du soleil.
 * L'Aurore a les siens (AuroraRenderer). Rien ici ne blesse ni ne se synchronise : c'est du decor.
 *
 * DEPUIS LE §134 CE N'EST PLUS QUE LA ROUE DE SECOURS : chaque meteo a son ciel peint (WeatherSky, client/meteo) ; ce qui suit ne se
 * dessine que si la carte graphique le refuse.
 *
 * Tout se mesure en ANGLES, a une meme distance : la taille apparente ne depend pas de la distance
 * d'affichage. Appele par SkyVeilRenderer, apres le voile : celui-ci ecrit la profondeur, ce qui
 * serait derriere lui disparaitrait.
 */
final class SkyScenes {

    /** Un eclair de l'horizon : ses traits, sa couleur, son age. */
    private static final class Bolt {
        final List<Vec3[]> strokes = new ArrayList<>();
        final Vec3 cloud;
        final int colour;
        final int life;
        int age;

        Bolt(Vec3 cloud, int colour, int life) {
            this.cloud = cloud;
            this.colour = colour;
            this.life = life;
        }
    }

    /** Une etoile de feu : d'ou, vers ou (azimut, elevation), et son age. */
    private static final class Star {
        final double az0;
        final double el0;
        final double az1;
        final double size;
        final int life;
        int age;

        Star(double az0, double el0, double az1, double size, int life) {
            this.az0 = az0;
            this.el0 = el0;
            this.az1 = az1;
            this.size = size;
            this.life = life;
        }

        Vec3 at(double t) {
            return SkyDraw.dir(Mth.lerp(t, this.az0, this.az1), Mth.lerp(t * (0.75 + 0.25 * t), this.el0, -3.0));
        }
    }

    /** Les eclats de l'horizon, la ou une etoile de feu a touche. */
    private record Blast(Vec3 at, double size, int born) {
    }

    private static final Map<Weather, Float> FADE = new EnumMap<>(Weather.class);
    private static final List<Bolt> bolts = new ArrayList<>();
    private static final List<Star> stars = new ArrayList<>();
    private static final List<Blast> blasts = new ArrayList<>();
    private static int clock;
    /** L'automate de photos : des eclairs sans repit, pour qu'une prise en ait un. */
    private static final boolean PHOTOS = System.getenv("EMERALDWEAPONS_PHOTOS") != null;
    private static int nextBolt = 40;
    private static int nextStar = 20;
    private static int thunderIn;
    private static double thunderAz;
    private static float thunderPitch;

    private SkyScenes() {
    }

    static float fade(Weather w) {
        return FADE.getOrDefault(w, 0.0F);
    }

    // ================================================================ la vie du ciel

    /** Une fois par tique client (WeatherClient). */
    static void tick(ClientLevel level, LocalPlayer player, Weather current) {
        clock++;
        for (Weather w : Weather.values()) {
            float now = fade(w);
            // il s'installe en cinq secondes, il s'en va en trois
            FADE.put(w, Mth.clamp(now + (w == current ? 0.010F : -0.017F), 0.0F, 1.0F));
        }
        bolts.removeIf(b -> ++b.age >= b.life);
        blasts.removeIf(b -> clock - b.born() > 34);
        RandomSource random = level.random;
        // une meteo qui a son ciel peint (WeatherSky) a aussi ses eclairs et ses etoiles : ceux d'ici ne servent qu'a une carte
        // graphique qui l'aurait refuse
        boolean painted = WeatherSky.paints(current);
        boolean storm = !painted && (current == Weather.NUIT || current == Weather.ORAGE);
        if (storm && --nextBolt <= 0) {
            nextBolt = PHOTOS ? 6 : current == Weather.NUIT ? 30 + random.nextInt(70) : 45 + random.nextInt(100);
            strike(level, player, random, current);
        }
        if (thunderIn > 0 && --thunderIn == 0) {
            Vec3 from = SkyDraw.dir(thunderAz, 8.0).scale(60.0);
            level.playLocalSound(player.getX() + from.x, player.getY() + from.y, player.getZ() + from.z,
                    SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 5.0F, thunderPitch, false);
        }
        if (!painted && current == Weather.METEORES && --nextStar <= 0) {
            nextStar = 14 + random.nextInt(34);
            double az = random.nextDouble() * 360.0;
            stars.add(new Star(az, 38.0 + random.nextDouble() * 40.0, az + (random.nextDouble() - 0.5) * 60.0,
                    0.5 + random.nextDouble() * random.nextDouble() * 1.5, 34 + random.nextInt(34)));
        }
        stars.removeIf(star -> {
            if (++star.age < star.life) {
                return false;
            }
            blasts.add(new Blast(star.at(1.0), 5.0 + star.size * 6.0, clock));
            if (star.size > 1.1) {
                WeatherAtmosphere.flashLocal(0xFF8A3C, 0.16F);
                Vec3 from = star.at(1.0).scale(60.0);
                level.playLocalSound(player.getX() + from.x, player.getY() + 4.0, player.getZ() + from.z,
                        SoundEvents.GENERIC_EXPLODE.value(), SoundSource.WEATHER, 5.0F, 0.4F, false);
            }
            return true;
        });
    }

    private static void strike(ClientLevel level, LocalPlayer player, RandomSource random, Weather w) {
        // le plus souvent devant : un eclair dans le dos n'est qu'un flash
        double az = player.getYRot() + 90.0 + (random.nextInt(4) == 0 ? random.nextDouble() * 360.0
                : (random.nextDouble() - 0.5) * 110.0);
        double top = 32.0 + random.nextDouble() * 24.0;
        int colour = 0xB98CFF;
        if (w == Weather.NUIT) {
            float[] c = WeatherParticles.LIGHTNING[random.nextInt(WeatherParticles.LIGHTNING.length)];
            colour = (int) (c[0] * 255) << 16 | (int) (c[1] * 255) << 8 | (int) (c[2] * 255);
        }
        Bolt bolt = new Bolt(SkyDraw.dir(az, top), colour, 9 + random.nextInt(6));
        double[] end = path(bolt, random, az, top, az + (random.nextDouble() - 0.5) * 26.0, -3.0, 22);
        // un second trait depuis le meme nuage, une fois sur trois
        if (random.nextInt(3) == 0) {
            path(bolt, random, az, top, end[0] + (random.nextBoolean() ? 1 : -1) * (10 + random.nextDouble() * 14), -3.0, 18);
        }
        bolts.add(bolt);
        WeatherAtmosphere.flashLocal(colour, 0.20F + random.nextFloat() * 0.12F);
        thunderAz = az;
        thunderPitch = 0.45F + random.nextFloat() * 0.25F;
        thunderIn = 10 + random.nextInt(28);
    }

    /** Une ligne brisee du nuage au sol, et ses branches. */
    private static double[] path(Bolt bolt, RandomSource random, double az, double el, double az1, double el1, int n) {
        Vec3[] pts = new Vec3[n + 1];
        double drift = 0.0;
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n;
            drift = drift * 0.80 + (random.nextDouble() - 0.5) * 3.4;
            double a = Mth.lerp(t, az, az1) + (i == 0 ? 0 : drift);
            double e = Mth.lerp(t, el, el1) + (i == 0 || i == n ? 0 : (random.nextDouble() - 0.5) * 1.1);
            pts[i] = SkyDraw.dir(a, e);
            if (i > 2 && i < n - 3 && random.nextInt(4) == 0) {
                int m = 4 + random.nextInt(5);
                Vec3[] branch = new Vec3[m + 1];
                double way = random.nextBoolean() ? 1 : -1;
                double ba = a;
                double be = e;
                for (int k = 0; k <= m; k++) {
                    branch[k] = SkyDraw.dir(ba, be);
                    ba += way * (0.7 + random.nextDouble() * 1.5);
                    be -= 0.5 + random.nextDouble() * 1.7;
                }
                bolt.strokes.add(branch);
            }
        }
        bolt.strokes.add(0, pts);
        return new double[]{az1};
    }

    // ================================================================ le dessin

    static void draw(Matrix4f m, ClientLevel level, double radius, float partial) {
        MultiBufferSource.BufferSource buffer = SkyDraw.source();
        double time = clock + partial;
        if (fade(Weather.ECLIPSE) > 0.01F && !WeatherSky.paints(Weather.ECLIPSE)) {
            blackSun(m, buffer, 6.0, time, fade(Weather.ECLIPSE));
        }
        if (fade(Weather.DECHIRURE) > 0.01F && !WeatherSky.paints(Weather.DECHIRURE)) {
            tear(m, buffer, radius, time, fade(Weather.DECHIRURE));
        }
        VertexConsumer light = buffer.getBuffer(ModRenderTypes.SKY_LIGHT);
        if (fade(Weather.EMBELLIE) > 0.01F && !WeatherSky.paints(Weather.EMBELLIE)) {
            rainbow(m, light, level, radius, partial, fade(Weather.EMBELLIE));
        }
        for (Bolt bolt : bolts) {
            bolt(m, light, bolt, radius, partial);
        }
        for (Star star : stars) {
            star(m, light, star, radius, partial);
        }
        for (Blast blast : blasts) {
            float t = (clock - blast.born() + partial) / 35.0F;
            float k = (1.0F - t) * (1.0F - t);
            SkyDraw.glow(m, light, blast.at().scale(radius), rad(radius, blast.size() * (1.0 + t)), 0xFF7A28, 0.75F * k);
        }
        buffer.endBatch(ModRenderTypes.SKY_LIGHT);
    }

    /** Un angle, en degres, vu a cette distance. */
    private static double rad(double radius, double degrees) {
        return radius * Math.tan(Math.toRadians(degrees));
    }

    private static void bolt(Matrix4f m, VertexConsumer vc, Bolt bolt, double radius, float partial) {
        float t = (bolt.age + partial) / bolt.life;
        // il frappe, retombe, refrappe : deux coups, comme un vrai
        float k = (float) (Math.pow(1.0 - t, 1.5) * (0.65 + 0.35 * Math.cos(t * 19.0)));
        SkyDraw.glow(m, vc, bolt.cloud.scale(radius), rad(radius, 24.0), bolt.colour, 0.42F * k);
        for (int s = 0; s < bolt.strokes.size(); s++) {
            Vec3[] path = bolt.strokes.get(s);
            boolean trunk = path.length > 12;
            int n = path.length;
            Vec3[] far = new Vec3[n];
            double[] halo = new double[n];
            double[] core = new double[n];
            float[][] tint = new float[n][];
            float[][] white = new float[n][];
            for (int i = 0; i < n; i++) {
                double u = i / (double) (n - 1);
                double taper = trunk ? 1.0 : 1.0 - 0.85 * u;
                far[i] = path[i].scale(radius);
                halo[i] = rad(radius, (trunk ? 1.7 : 0.8) * taper);
                core[i] = rad(radius, (trunk ? 0.30 : 0.14) * taper);
                tint[i] = SkyDraw.rgba(bolt.colour, 0.55F * k * (float) taper);
                white[i] = SkyDraw.mix(SkyDraw.rgba(bolt.colour, k), new float[]{1, 1, 1, k}, 0.75F);
            }
            SkyDraw.ribbon(m, vc, far, halo, tint);
            SkyDraw.ribbon(m, vc, far, core, white);
        }
    }

    private static void star(Matrix4f m, VertexConsumer vc, Star star, double radius, float partial) {
        double t = Math.min(1.0, (star.age + partial) / star.life);
        int n = 12;
        Vec3[] path = new Vec3[n];
        double[] wide = new double[n];
        double[] thin = new double[n];
        float[][] fire = new float[n][];
        float[][] heart = new float[n][];
        float in = (float) Math.min(1.0, t * 5.0);
        for (int i = 0; i < n; i++) {
            double u = i / (double) (n - 1);                      // 0 a la tete, 1 au bout de la queue
            path[i] = star.at(Math.max(0.0, t - u * 0.34)).scale(radius);
            wide[i] = rad(radius, star.size * 0.95 * (1.0 - 0.8 * u));
            thin[i] = rad(radius, star.size * 0.32 * (1.0 - 0.9 * u));
            float a = (float) Math.pow(1.0 - u, 1.4) * in;
            fire[i] = new float[]{1.0F, 0.50F - 0.28F * (float) u, 0.14F - 0.08F * (float) u, 0.65F * a};
            heart[i] = new float[]{1.0F, 0.92F - 0.3F * (float) u, 0.70F - 0.5F * (float) u, a};
        }
        SkyDraw.ribbon(m, vc, path, wide, fire);
        SkyDraw.ribbon(m, vc, path, thin, heart);
        SkyDraw.glow(m, vc, path[0], rad(radius, star.size * 3.4), 0xFF8C38, 0.60F * in);
        SkyDraw.glow(m, vc, path[0], rad(radius, star.size * 0.8), 0xFFF2C8, in);
    }

    /** L'arc : quarante-deux degres autour du point oppose au soleil, et un second, plus pale, inverse. */
    private static void rainbow(Matrix4f m, VertexConsumer vc, ClientLevel level, double radius, float partial, float fade) {
        double a = level.getSunAngle(partial);
        Vec3 anti = new Vec3(Math.sin(a), -Math.cos(a), 0.0).normalize();
        Vec3 right = anti.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 up = right.cross(anti).normalize();
        arc(m, vc, anti, right, up, radius, 40.0, 43.2, fade * 0.34F, false);
        arc(m, vc, anti, right, up, radius, 49.5, 54.0, fade * 0.13F, true);
        // le ciel est plus clair sous le grand arc : c'est ce qui le fait croire
        int n = 60;
        for (int i = 0; i < n; i++) {
            Vec3 p0 = arcPoint(anti, right, up, radius, 40.0, i / (double) n);
            Vec3 p1 = arcPoint(anti, right, up, radius, 40.0, (i + 1) / (double) n);
            Vec3 q0 = arcPoint(anti, right, up, radius, 26.0, i / (double) n);
            Vec3 q1 = arcPoint(anti, right, up, radius, 26.0, (i + 1) / (double) n);
            float[] on = {0.80F, 0.92F, 1.0F, 0.07F * fade};
            float[] off = {0.80F, 0.92F, 1.0F, 0.0F};
            SkyDraw.quad(m, vc, p0, on, p1, on, q1, off, q0, off);
        }
    }

    private static final int[] SPECTRUM = {0x7A2CFF, 0x2E5CFF, 0x18C8FF, 0x2CFF6A, 0xF4FF38, 0xFF9A1E, 0xFF2A2A};

    private static void arc(Matrix4f m, VertexConsumer vc, Vec3 anti, Vec3 right, Vec3 up, double radius,
                            double inner, double outer, float alpha, boolean reversed) {
        int n = 72;
        int bands = SPECTRUM.length + 1;
        for (int i = 0; i < n; i++) {
            double u0 = i / (double) n;
            double u1 = (i + 1) / (double) n;
            for (int b = 0; b < bands; b++) {
                double r0 = Mth.lerp(b / (double) bands, inner, outer);
                double r1 = Mth.lerp((b + 1) / (double) bands, inner, outer);
                float[] c0 = band(b - 1, alpha, reversed);
                float[] c1 = band(b, alpha, reversed);
                SkyDraw.quad(m, vc, arcPoint(anti, right, up, radius, r0, u0), foot(c0, u0),
                        arcPoint(anti, right, up, radius, r0, u1), foot(c0, u1),
                        arcPoint(anti, right, up, radius, r1, u1), foot(c1, u1),
                        arcPoint(anti, right, up, radius, r1, u0), foot(c1, u0));
            }
        }
    }

    private static float[] band(int index, float alpha, boolean reversed) {
        int i = reversed ? SPECTRUM.length - 1 - index : index;
        if (index < 0 || index >= SPECTRUM.length) {
            return SkyDraw.rgba(SPECTRUM[Mth.clamp(i, 0, SPECTRUM.length - 1)], 0.0F);
        }
        return SkyDraw.rgba(SPECTRUM[i], alpha);
    }

    /** Les pieds de l'arc se perdent dans la brume. */
    private static float[] foot(float[] c, double u) {
        double k = Math.min(1.0, Math.min(u, 1.0 - u) / 0.14);
        return new float[]{c[0], c[1], c[2], (float) (c[3] * k)};
    }

    private static Vec3 arcPoint(Vec3 anti, Vec3 right, Vec3 up, double radius, double angle, double u) {
        double phi = Math.PI * u;
        double r = Math.toRadians(angle);
        Vec3 side = right.scale(Math.cos(phi)).add(up.scale(Math.sin(phi)));
        return anti.scale(Math.cos(r)).add(side.scale(Math.sin(r))).scale(radius);
    }

    // ---------------------------------------------------------------- le soleil noir

    private static final double SUN_AZ = 250.0;
    private static final double SUN_EL = 34.0;

    private static void blackSun(Matrix4f m, MultiBufferSource.BufferSource buffer, double radius, double time, float fade) {
        Vec3 at = SkyDraw.dir(SUN_AZ, SUN_EL).scale(radius);
        Vec3 look = at.normalize();
        Vec3 right = look.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 up = right.cross(look).normalize();
        double disc = rad(radius, 6.5);
        float beat = 0.88F + 0.12F * Mth.sin((float) (time * 0.05));
        VertexConsumer light = buffer.getBuffer(ModRenderTypes.SUN_LIGHT);
        SkyDraw.glow(m, light, at, rad(radius, 30.0), 0x8A0A18, 0.55F * fade * beat);
        // LA COURONNE : des langues de longueur inegale, qui bougent a peine
        int n = 120;
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n;
            double a1 = Math.PI * 2 * (i + 1) / n;
            Vec3 d0 = right.scale(Math.cos(a0)).add(up.scale(Math.sin(a0)));
            Vec3 d1 = right.scale(Math.cos(a1)).add(up.scale(Math.sin(a1)));
            double l0 = flare(i % n, time);
            double l1 = flare((i + 1) % n, time);
            float[] root = {1.0F, 0.30F, 0.16F, 0.80F * fade * beat};
            float[] tip = {0.75F, 0.02F, 0.06F, 0.0F};
            SkyDraw.quad(m, light, at.add(d0.scale(disc * 0.97)), root, at.add(d1.scale(disc * 0.97)), root,
                    at.add(d1.scale(disc * l1)), tip, at.add(d0.scale(disc * l0)), tip);
        }
        SkyDraw.disc(m, light, at, disc * 0.96, disc * 1.05, new float[]{1.0F, 0.80F, 0.62F, fade},
                new float[]{1.0F, 0.30F, 0.12F, 0.0F});
        buffer.endBatch(ModRenderTypes.SUN_LIGHT);
        VertexConsumer dark = buffer.getBuffer(ModRenderTypes.SUN_SHADE);
        Vec3 front = at.scale(0.985);
        float[] black = {0.0F, 0.0F, 0.0F, fade};
        SkyDraw.disc(m, dark, front, 0.0, disc * 0.965, black, black);
        buffer.endBatch(ModRenderTypes.SUN_SHADE);
    }

    private static double flare(int i, double time) {
        double a = i / 120.0;
        double wave = 0.5 + 0.5 * Math.sin(a * Math.PI * 2 * 5 + time * 0.011) * Math.sin(a * Math.PI * 2 * 3 - time * 0.007);
        return 1.25 + 1.5 * wave * wave + 0.45 * SkyDraw.hash(i, 5) * (0.7 + 0.3 * Math.sin(time * 0.06 + i));
    }

    // ---------------------------------------------------------------- le ciel fendu

    private static final int TEAR_POINTS = 54;

    private static void tear(Matrix4f m, MultiBufferSource.BufferSource buffer, double radius, double time, float fade) {
        // elle s'ouvre avec la tempete, et s'ecarte quand la gravite va revenir
        float strain = WeatherFxClient.strain();
        double open = fade * (1.0 + 0.10 * Math.sin(time * 0.04) + 0.9 * strain);
        Vec3[] spine = new Vec3[TEAR_POINTS];
        double[] width = new double[TEAR_POINTS];
        for (int i = 0; i < TEAR_POINTS; i++) {
            double t = i / (double) (TEAR_POINTS - 1);
            double az = 205.0 + 130.0 * t + (SkyDraw.hash(i, 11) - 0.5) * 5.5;
            double el = 24.0 + 40.0 * Math.sin(Math.PI * (0.12 + 0.72 * t)) + (SkyDraw.hash(i, 23) - 0.5) * 6.5;
            spine[i] = SkyDraw.dir(az, el).scale(radius);
            double belly = Math.pow(Math.sin(Math.PI * t), 0.8);
            width[i] = rad(radius, (0.25 + 3.1 * belly * (0.55 + 0.75 * SkyDraw.hash(i, 37))) * open);
        }
        VertexConsumer light = buffer.getBuffer(ModRenderTypes.SKY_LIGHT);
        // la lumiere qui deborde, puis deux lisieres decalees, magenta et cyan : l'image se dedouble
        rim(m, light, spine, width, 5.0, 0xB44CFF, 0.30F * fade, null);
        rim(m, light, spine, width, 1.9, 0xFF4CC8, 0.70F * fade, new Vec3(0, rad(radius, 0.35), 0));
        rim(m, light, spine, width, 1.9, 0x40E8FF, 0.70F * fade, new Vec3(0, -rad(radius, 0.35), 0));
        // les craquelures qui en partent
        for (int k = 0; k < 11; k++) {
            int from = 5 + k * 4;
            double way = SkyDraw.hash(k, 71) < 0.5 ? 1 : -1;
            int n = 7;
            Vec3[] crack = new Vec3[n];
            double[] w = new double[n];
            float[][] c = new float[n][];
            Vec3 base = spine[from];
            double az = Math.toDegrees(Math.atan2(base.z, base.x));
            double el = Math.toDegrees(Math.asin(base.y / radius));
            for (int i = 0; i < n; i++) {
                crack[i] = SkyDraw.dir(az, el).scale(radius);
                az += (SkyDraw.hash(k * 10 + i, 83) - 0.5) * 5.0;
                el += way * (0.9 + SkyDraw.hash(k * 10 + i, 97) * 1.7) * (0.7 + 0.5 * open);
                w[i] = rad(radius, 0.5 * (1.0 - i / (double) n));
                c[i] = SkyDraw.rgba(k % 2 == 0 ? 0xE06CFF : 0x7AD8FF, 0.85F * fade * (1.0F - i / (float) n));
            }
            SkyDraw.ribbon(m, light, crack, w, c);
        }
        buffer.endBatch(ModRenderTypes.SKY_LIGHT);
        // LE VIDE : noir, a peine violet au centre
        VertexConsumer dark = buffer.getBuffer(ModRenderTypes.SKY_SHADE);
        for (int i = 0; i + 1 < TEAR_POINTS; i++) {
            Vec3 s0 = side(spine, i);
            Vec3 s1 = side(spine, i + 1);
            float[] edge = {0.03F, 0.0F, 0.06F, 0.97F * fade};
            float[] deep = {0.10F, 0.02F, 0.18F, 0.97F * fade};
            for (int way = -1; way <= 1; way += 2) {
                SkyDraw.quad(m, dark, spine[i].scale(0.985), deep, spine[i + 1].scale(0.985), deep,
                        spine[i + 1].add(s1.scale(width[i + 1] * way)).scale(0.985), edge,
                        spine[i].add(s0.scale(width[i] * way)).scale(0.985), edge);
            }
        }
        buffer.endBatch(ModRenderTypes.SKY_SHADE);
        // des etoiles, au fond du trou : il y a quelque chose derriere le ciel
        VertexConsumer glint = buffer.getBuffer(ModRenderTypes.SKY_LIGHT);
        for (int i = 4; i < TEAR_POINTS - 4; i++) {
            Vec3 s = side(spine, i);
            for (int k = 0; k < 2; k++) {
                double off = (SkyDraw.hash(i * 7 + k, 131) - 0.5) * 1.5 * width[i];
                float wink = (float) (0.45 + 0.55 * Math.sin(time * 0.07 + i * 2.3 + k * 1.7));
                SkyDraw.glow(m, glint, spine[i].add(s.scale(off)).scale(0.97), rad(radius, 0.20 + 0.18 * SkyDraw.hash(i + k, 3)),
                        k == 0 ? 0xFFFFFF : 0xC8A0FF, Math.max(0.0F, wink) * fade);
            }
        }
        buffer.endBatch(ModRenderTypes.SKY_LIGHT);
    }

    private static Vec3 side(Vec3[] path, int i) {
        return path[Math.min(path.length - 1, i + 1)].subtract(path[Math.max(0, i - 1)]).cross(path[i]).normalize();
    }

    private static void rim(Matrix4f m, VertexConsumer vc, Vec3[] spine, double[] width, double spread, int rgb,
                            float alpha, Vec3 shift) {
        int n = spine.length;
        Vec3[] path = new Vec3[n];
        double[] w = new double[n];
        float[][] c = new float[n][];
        for (int i = 0; i < n; i++) {
            double t = i / (double) (n - 1);
            path[i] = shift == null ? spine[i] : spine[i].add(shift);
            w[i] = width[i] * spread;
            c[i] = SkyDraw.rgba(rgb, alpha * (float) Math.min(1.0, Math.sin(Math.PI * t) * 4.0));
        }
        SkyDraw.ribbon(m, vc, path, w, c);
    }
}
