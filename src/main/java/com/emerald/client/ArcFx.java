package com.emerald.client;

import com.emerald.client.FxPen.Sprite;
import com.emerald.entity.PrismaticBoltEntity;
import com.emerald.fx.WeaponFx;
import com.emerald.fx.WeaponFx.Kind;
import com.emerald.main.EmeraldWeaponsMod;
import com.emerald.network.WeaponFxPayload;
import com.emerald.weapons.ArcenciumBowItem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * LES EFFETS DES ARMES D'ARCENCIUM (24 dec. 2026, cahier §120).
 *
 * « Vraiment basique et moche [...] plus beaux, plus magiques, des couleurs differentes a chaque tir. » Les
 * armes semaient des particules de poussiere et l'eclair blanc du jeu. Elles partagent maintenant un meme
 * vocabulaire, dessine : LE CRISTAL a facettes, LE SCEAU a sept branches (une par couleur), LE CROISSANT des
 * lames, L'ONDE et LE RIDEAU d'aurore. Chaque arme les emploie a sa facon : le sceptre trace des sceaux,
 * l'epee des croissants et des gemmes, le glaive des croissants de braise, l'arc des helices.
 *
 * Tout est de la geometrie en pleine lumiere : le pack de shaders la fait rayonner, et rien ne depend du
 * reglage des particules.
 */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID, value = Dist.CLIENT)
public final class ArcFx {

    private static final int MAX = 200;
    private static final int[] EMBER = {0xFFD98A, 0xFFC24A, 0xFFA02E, 0xFF7422, 0xFF4A20, 0xFF2A2A};

    private static final class Live {
        final Kind kind;
        final Vec3 at;
        final Vec3 dir;
        final int colour;
        final float scale;
        final int entity;
        final long born;
        final int seed;
        /** Ou il est ne par rapport a l'entite qu'il suit ; son dernier point connu. */
        final Vec3 rel;
        Vec3 tip;
        /** La trainee d'une fleche, la plus recente d'abord ; gone : quand elle a disparu. */
        final List<Vec3> path = new ArrayList<>();
        long gone = -1;

        Live(WeaponFxPayload fx, long now, Entity follow) {
            this.rel = follow == null ? Vec3.ZERO : fx.at().subtract(follow.position());
            this.kind = Kind.values()[Mth.clamp(fx.kind(), 0, Kind.values().length - 1)];
            this.at = fx.at();
            this.dir = fx.dir().lengthSqr() < 1.0e-6 ? FxPen.UP : fx.dir();
            this.colour = fx.colour();
            this.scale = fx.scale();
            this.entity = fx.entity();
            this.born = now;
            this.seed = (int) (now * 31 + Double.hashCode(fx.at().x + fx.at().z * 7));
        }
    }

    /** Notre propre tampon : sous Iris, celui du jeu choisit son ordre et son moment. */
    private static final MultiBufferSource.BufferSource BUFFERS = MultiBufferSource.immediateWithBuffers(
            new it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap<>(java.util.Map.of(
                    ModRenderTypes.FX_SOLID, new ByteBufferBuilder(65536), ModRenderTypes.FX_LINE, new ByteBufferBuilder(131072),
                    ModRenderTypes.FX_LIGHT, new ByteBufferBuilder(131072))), new ByteBufferBuilder(256));

    private static final List<Live> LIVE = new ArrayList<>();
    private static ClientLevel world;
    /** Notre horloge : l'heure du monde, elle, se recale sur le serveur et recule parfois. */
    private static long clock;
    private static int still = -1;

    private ArcFx() {
    }

    public static void accept(WeaponFxPayload payload) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        ScepterGesture.onEffect(Kind.values()[Mth.clamp(payload.kind(), 0, Kind.values().length - 1)], payload.entity(), payload.scale());
        Live fx = new Live(payload, clock, level.getEntity(payload.entity()));
        if (LIVE.size() >= MAX) {
            LIVE.remove(0);
        }
        LIVE.add(fx);
        if (fx.kind == Kind.THUNDER) {
            level.setSkyFlashTime(2);
        }
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != world || still != WeaponFx.photoAge) {
            still = WeaponFx.photoAge;
            LIVE.clear();
            world = level;
        }
        if (level == null || Minecraft.getInstance().isPaused()) {
            return;
        }
        long now = ++clock;
        for (Iterator<Live> it = LIVE.iterator(); it.hasNext(); ) {
            Live fx = it.next();
            if (now - fx.born > (WeaponFx.photoAge < 0 ? fx.kind.life : 400) || fx.gone >= 0 && now - fx.gone > 9) {
                it.remove();
                continue;
            }
            if (fx.kind == Kind.ARROW) {
                Entity arrow = level.getEntity(fx.entity);
                if (arrow != null && fx.gone < 0) {
                    Vec3 before = new Vec3(arrow.xo, arrow.yo, arrow.zo);
                    boolean still = fx.path.size() > 1 && before.distanceToSqr(arrow.position()) < 1.0e-3;
                    fx.path.add(0, before);
                    fx.tip = arrow.position();
                    if (fx.path.size() > 9) {
                        fx.path.remove(9);
                    }
                    if (still) {
                        fx.gone = now;
                    }
                } else if (fx.gone < 0 && (now - fx.born > 10 || !fx.path.isEmpty())) {
                    fx.gone = now;
                }
                if (fx.gone == now && fx.tip != null) {
                    fx.path.add(0, fx.tip);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        List<Player> archers = new ArrayList<>();
        for (Player player : mc.level.players()) {
            if (player.isUsingItem() && player.getUseItem().getItem() instanceof ArcenciumBowItem) {
                archers.add(player);
            }
        }
        List<PrismaticBoltEntity> bolts = new ArrayList<>();
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity instanceof PrismaticBoltEntity bolt) {
                bolts.add(bolt);
            }
        }
        if (LIVE.isEmpty() && archers.isEmpty() && bolts.isEmpty()) {
            return;
        }
        Vec3 eye = event.getCamera().getPosition();
        FxPen pen = new FxPen(event.getPoseStack().last(), BUFFERS.getBuffer(ModRenderTypes.FX_SOLID),
                BUFFERS.getBuffer(ModRenderTypes.FX_LINE), BUFFERS.getBuffer(ModRenderTypes.FX_LIGHT), eye);
        long now = clock;
        for (Live fx : LIVE) {
            double age = now - fx.born + partial;
            age = WeaponFx.photoAge < 0 ? age : Math.min(age, WeaponFx.photoAge);
            Entity follow = fx.entity < 0 ? null : mc.level.getEntity(fx.entity);
            draw(pen, fx, age, Math.min(1.0, age / fx.kind.life), follow == null ? fx.at : follow.getPosition(partial), follow, now + partial);
        }
        for (Player archer : archers) {
            tension(pen, archer, partial, now + partial);
        }
        for (PrismaticBoltEntity bolt : bolts) {
            bolt(pen, bolt, partial);
        }
        BUFFERS.endBatch(ModRenderTypes.FX_SOLID);
        BUFFERS.endBatch(ModRenderTypes.FX_LINE);
        BUFFERS.endBatch(ModRenderTypes.FX_LIGHT);
    }

    private static void draw(FxPen pen, Live fx, double age, double t, Vec3 feet, Entity follow, double time) {
        Random r = new Random(fx.seed);
        switch (fx.kind) {
            case CAST -> cast(pen, fx, t, follow == null ? fx.at : feet.add(fx.rel));
            case BOLT_HIT -> impact(pen, fx, t, r);
            case HEAL -> heal(pen, fx, t, feet, follow, r);
            case CONCORD -> concord(pen, fx, age, t);
            case WARD -> ward(pen, t, feet, follow, time);
            case SLASH -> slash(pen, fx, t, r);
            case GEM -> gem(pen, fx, age, t, r);
            case THUNDER -> thunder(pen, fx, age, t);
            case RAGE -> rage(pen, fx, t, r);
            case CULL -> cull(pen, fx, t, r);
            case DASH -> dash(pen, fx, t, r);
            case ARROW -> arrow(pen, fx, feet, follow, time);
            case BURST -> burst(pen, fx, t, r);
            case BEAM -> beam(pen, fx, t, r);
            case MARK -> mark(pen, t, feet, follow, time);
            case MUZZLE -> muzzle(pen, fx, t, r);
            case GUN_HIT -> gunHit(pen, fx, t, r);
            case GUN_BLAST -> gunBlast(pen, fx, t, r);
        }
    }

    // ================================================================ le Morph Gun

    /** L'eclair au canon : des langues de feu en etoile, couchees vers l'avant, et un coeur blanc ; cinq tiques. */
    private static void muzzle(FxPen pen, Live fx, double t, Random r) {
        double s = 0.42 * fx.scale;
        double a = 1 - t * t;
        Vec3 d = fx.dir.normalize();
        Vec3[] b = FxPen.basis(d);
        int hot = FxPen.mix(fx.colour, 0xFFFFFF, 0.65F);
        for (int i = 0; i < 6; i++) {
            Vec3 side = FxPen.rim(Vec3.ZERO, b, 0.55, i * Math.PI / 3 + r.nextDouble() * 0.6);
            double far = s * (0.8 + 0.9 * r.nextDouble()) * (0.6 + 0.9 * FxPen.out(t));
            pen.line(Sprite.STREAK, fx.at.add(d.add(side).scale(far)), fx.at, 0.01, 0.17 * s, i % 2 == 0 ? fx.colour : hot, a);
        }
        pen.line(Sprite.STREAK, fx.at.add(d.scale(s * 2.8 * (1 - 0.4 * t))), fx.at, 0.01, 0.22 * s, hot, a);
        pen.facing(Sprite.FLARE, fx.at.add(d.scale(0.15 * s)), s * (0.9 - 0.5 * t), r.nextDouble() * 6, hot, a);
        pen.facing(Sprite.GLOW, fx.at, s * 1.8 * (1 - 0.5 * t), 0, fx.colour, 0.8 * a);
    }

    /** L'impact : une gerbe dans le sens d'ou venait le tir, des eclats solides, un eclat bref. Aucun cercle. */
    private static void gunHit(FxPen pen, Live fx, double t, Random r) {
        double s = fx.scale;
        double go = FxPen.out(t);
        Vec3 d = fx.dir.normalize();
        Vec3[] b = FxPen.basis(d);
        for (int i = 0; i < 7; i++) {
            Vec3 way = d.scale(0.5 + 0.6 * r.nextDouble()).add(FxPen.rim(Vec3.ZERO, b, 0.9 * r.nextDouble() + 0.2, r.nextDouble() * 6.3)).normalize();
            double far = s * (0.6 + 0.9 * r.nextDouble()) * go;
            pen.dart(fx.at.add(way.scale(far)), fx.at.add(way.scale(far * 0.35 * t)), 0.05 * s, i % 3 == 0 ? 0xFFFFFF : fx.colour, 1 - t);
        }
        Vec3 near = pen.toward(fx.at, 0.25);
        pen.facing(Sprite.GLOW, near, s * (1 - t), 0, fx.colour, 0.9 * (1 - t));
        pen.facing(Sprite.FLARE, near, s * 0.7 * (1 - t), r.nextDouble() * 6, FxPen.mix(fx.colour, 0xFFFFFF, 0.6F), 1 - t);
        gunShards(pen, fx, 5, 0.9 * s, 0.11 * s, t, r);
    }

    /** L'explosion : un coeur qui se dilate et refroidit, des dards dans tous les sens, le souffle au sol, des eclats qui retombent. */
    private static void gunBlast(FxPen pen, Live fx, double t, Random r) {
        double s = fx.scale;
        double go = FxPen.out(t);
        double a = 1 - t * t;
        int hot = FxPen.mix(fx.colour, 0xFFFFFF, 0.6F);
        int deep = FxPen.mix(fx.colour, 0x200818, 0.45F);
        for (int i = 0; i < 22; i++) {
            Vec3 d = new Vec3(r.nextGaussian(), r.nextGaussian() * 0.8 + 0.35, r.nextGaussian()).normalize();
            double far = s * (0.8 + 0.8 * r.nextDouble()) * go;
            pen.dart(fx.at.add(d.scale(far)), fx.at.add(d.scale(far * (0.1 + 0.6 * t))), 0.055 * s * (1 - 0.6 * t), i % 3 == 0 ? hot : fx.colour, a);
        }
        // des bouffees qui gonflent et virent au sombre : le volume de l'explosion
        for (int i = 0; i < 12; i++) {
            Vec3 d = new Vec3(r.nextGaussian(), r.nextGaussian() * 0.6 + 0.3, r.nextGaussian()).normalize();
            Vec3 p = fx.at.add(d.scale(s * (0.25 + 0.55 * r.nextDouble()) * go));
            pen.facing(Sprite.GLOW, p, s * (0.35 + 0.45 * go) * (0.7 + 0.5 * r.nextDouble()), 0, FxPen.mix(fx.colour, deep, (float) t), 0.65 * a);
        }
        // le souffle rase le sol, en langues inegales
        for (int i = 0; i < 16; i++) {
            double ang = i * Math.PI / 8 + r.nextDouble() * 0.3;
            Vec3 d = new Vec3(Math.cos(ang), 0.03, Math.sin(ang));
            double far = s * (1.2 + 0.7 * r.nextDouble()) * go;
            pen.dart(fx.at.add(d.scale(far)), fx.at.add(d.scale(far * 0.45)), 0.075 * s, fx.colour, 0.8 * (1 - t));
        }
        if (t < 0.35) {
            Vec3 near = pen.toward(fx.at, 0.5);
            pen.facing(Sprite.FLARE, near, s * (1.3 - 2 * t), r.nextDouble() * 6, 0xFFFFFF, 1 - t / 0.35);
            pen.facing(Sprite.FLARE, near, s * (1.6 - 2 * t), 0.4, hot, 1 - t / 0.35);
        }
        gunShards(pen, fx, 16, 1.5 * s, 0.14 * s, t, r);
    }

    private static void gunShards(FxPen pen, Live fx, int count, double reach, double size, double t, Random r) {
        for (int i = 0; i < count; i++) {
            Vec3 d = new Vec3(r.nextGaussian(), r.nextGaussian() * 0.7 + 0.5, r.nextGaussian()).normalize();
            Vec3 p = fx.at.add(d.scale(reach * (0.4 + 0.6 * r.nextDouble()) * FxPen.out(t))).add(0, -0.8 * reach * t * t, 0);
            double len = size * (0.6 + 0.8 * r.nextDouble()) * (1 - t * t);
            if (len > 0.005) {
                pen.crystal(p, d.add(0, 0.3 - t, 0), len, len * 0.35, r.nextDouble() * 6 + t * 9, i % 3 == 0 ? FxPen.mix(fx.colour, 0xFFFFFF, 0.5F) : fx.colour, 0.95);
            }
        }
    }

    // ================================================================ le sceptre

    /**
     * Le trait : un cristal taille, de la couleur de sa note, qui tourne au milieu d'un sceau ; derriere lui, un
     * sillage et des rubans en helice -- un, deux ou trois selon la note, sept pour l'accord. Affaibli (tirs
     * matraques), il est plus petit et plus pale.
     */
    private static void bolt(FxPen pen, PrismaticBoltEntity bolt, float partial) {
        Vec3 at = bolt.drawnFrom(bolt.getPosition(partial), bolt.tickCount - 1 + partial);
        double time = bolt.tickCount + partial;
        int note = bolt.note();
        boolean chord = note == WeaponFx.RAINBOW;
        double power = 0.55 + 0.45 * bolt.getPower();
        double s = power * (chord ? 1.55 : 1.0) * (0.35 + 0.65 * pen.clear(at));
        int rgb = FxPen.tint(note, (float) (time * 0.09));
        Vec3 dir = bolt.getDeltaMovement().lengthSqr() < 1.0e-6 ? bolt.getViewVector(partial) : bolt.getDeltaMovement();
        List<Vec3> path = new ArrayList<>();
        path.add(at);
        path.addAll(bolt.trail());
        trail(pen, path, note, chord ? 7 : 1 + note % 3, (chord ? 0.34 : 0.20) * s, 0.075 * s, time, power);
        pen.crystal(at, dir, 0.62 * s, 0.13 * s, time * 0.55, rgb, 1.0);
        pen.flat(Sprite.STAR, at.subtract(dir.normalize().scale(0.16)), dir, 0.34 * s, time * 0.30, FxPen.mix(rgb, 0xFFFFFF, 0.3F), 0.95 * power);
        pen.facing(Sprite.GLOW, at, 0.75 * s, 0, rgb, 0.8 * power);
        pen.facing(Sprite.FLARE, pen.toward(at, 0.2), (0.62 + 0.08 * Math.sin(time * 1.7)) * s, time * 0.12, FxPen.mix(rgb, 0xFFFFFF, 0.6F), power);
    }

    /** Le sceau qui s'ouvre au bout du sceptre, le temps du tir. */
    private static void cast(FxPen pen, Live fx, double t, Vec3 at) {
        int rgb = FxPen.tint(fx.colour, 0.1F);
        double r = (0.05 + 0.12 * FxPen.out(t * 1.6)) * fx.scale;
        double a = FxPen.hold(t, 0.12, 0.6);
        pen.flat(Sprite.SIGIL, at, fx.dir, r, t * 1.6, rgb, a);
        pen.flat(Sprite.STAR, at, fx.dir, r * 0.86, -t * 2.4, FxPen.mix(rgb, 0xFFFFFF, 0.45F), a);
        pen.facing(Sprite.FLARE, at.add(fx.dir.scale(0.05)), r * 1.25 * (1 - t), 0.4, FxPen.mix(rgb, 0xFFFFFF, 0.6F), a);
    }

    /** L'impact : le sceau s'imprime, l'onde part, des cristaux volent. */
    private static void impact(FxPen pen, Live fx, double t, Random r) {
        double s = fx.scale;
        int rgb = FxPen.tint(fx.colour, 0.0F);
        Vec3 c = fx.at.add(fx.dir.normalize().scale(0.06));
        Vec3 near = pen.toward(c, 0.35);
        double wide = s * (0.25 + 1.15 * FxPen.out(t));
        if (fx.colour == WeaponFx.RAINBOW) {
            pen.rainbowRing(c, fx.dir, wide, t, 1 - t);
            pen.rainbowRing(c, fx.dir, wide * 0.6, -t, 1 - t);
        } else {
            pen.flat(Sprite.RING, c, fx.dir, wide, r.nextDouble() * 6, rgb, 1 - t);
        }
        pen.flat(Sprite.STAR, c, fx.dir, s * (0.35 + 0.35 * FxPen.out(t * 1.5)), t * 1.2, FxPen.mix(rgb, 0xFFFFFF, 0.35F), 0.9 * (1 - t * t));
        pen.facing(Sprite.GLOW, near, s * 1.3 * (1 - t), 0, rgb, 0.9 * (1 - t));
        if (t < 0.5) {
            pen.facing(Sprite.FLARE, near, s * (1.5 - 1.8 * t), r.nextDouble(), FxPen.mix(rgb, 0xFFFFFF, 0.7F), 1 - 2 * t);
        }
        shards(pen, c, fx.dir.normalize().scale(0.8), fx.colour, fx.colour == WeaponFx.RAINBOW ? 14 : 8, 1.5 * s, 0.24 * s, t, r);
    }

    /** Des eclats de cristal lances autour d'un point : ils tournent, ralentissent et retombent. */
    private static void shards(FxPen pen, Vec3 c, Vec3 push, int colour, int count, double reach, double size, double t, Random r) {
        double go = FxPen.out(t);
        for (int i = 0; i < count; i++) {
            Vec3 d = new Vec3(r.nextGaussian(), r.nextGaussian() * 0.8 + 0.25, r.nextGaussian()).normalize().add(push);
            double far = reach * (0.5 + 0.6 * r.nextDouble());
            double len = size * (0.6 + 0.8 * r.nextDouble()) * (1 - t * t);
            double spin = r.nextDouble() * 6 + t * 7;
            int rgb = FxPen.tint(colour, (float) i / count);
            Vec3 p = c.add(d.scale(far * go)).add(0, -0.9 * reach * t * t * 0.6, 0);
            if (len > 0.01) {
                pen.crystal(p, d.add(0, 0.3 - t, 0), len, len * 0.28, spin, rgb, 0.95);
            }
        }
    }

    /** Le soin : deux anneaux montent des pieds a la tete, des feuilles de lumiere tournent autour. */
    private static void heal(FxPen pen, Live fx, double t, Vec3 feet, Entity follow, Random r) {
        double h = follow == null ? 1.8 : follow.getBbHeight();
        double w = (follow == null ? 0.6 : follow.getBbWidth()) * 0.5 + 0.45;
        double a = FxPen.hold(t, 0.12, 0.4);
        pen.flat(Sprite.STAR, feet.add(0, 0.06, 0), FxPen.UP, w * 1.7, t * 1.5, 0x5CF29A, 0.9 * a);
        for (int i = 0; i < 2; i++) {
            double u = Mth.clamp(t * 1.5 - i * 0.28, 0, 1);
            pen.flat(Sprite.RING, feet.add(0, 0.1 + h * u, 0), FxPen.UP, w * (1.25 - 0.3 * u), i * 2 + t, i == 0 ? 0x7DFFB0 : 0xFFE48A,
                    Math.sin(Math.PI * u) * 0.9);
        }
        for (int i = 0; i < 7; i++) {
            double u = (t * 1.3 + r.nextDouble()) % 1.0;
            double ang = i * 0.9 + t * 4;
            Vec3 p = feet.add(Math.cos(ang) * w, h * 1.1 * u, Math.sin(ang) * w);
            pen.crystal(p, FxPen.UP, 0.20, 0.05, ang, i % 2 == 0 ? 0x5CF29A : 0xFFE48A, a * Math.sin(Math.PI * u));
        }
    }

    /**
     * L'ONDE DE CONCORDE : le sceau se dessine au sol, sept cristaux y poussent, un par branche et par couleur ;
     * un rideau d'aurore part du lanceur et balaie tout le cercle ; sept rubans montent autour de lui.
     */
    private static void concord(FxPen pen, Live fx, double age, double t) {
        double radius = fx.scale;
        Vec3 ground = fx.at.add(0, 0.07, 0);
        double open = FxPen.out(age / 11.0);
        double a = FxPen.hold(t, 0.06, 0.45);
        pen.flat(Sprite.SIGIL, ground, FxPen.UP, radius * open, age * 0.012, 0xBFE9FF, 0.80 * a);
        pen.flat(Sprite.STAR, ground.add(0, 0.02, 0), FxPen.UP, radius * 0.80 * open, -age * 0.018, 0xFFE9A8, 0.75 * a);
        // le front, et son echo
        for (int i = 0; i < 2; i++) {
            double u = (age - i * 7) / 17.0;
            if (u > 0 && u < 1) {
                double go = FxPen.out(u);
                double high = (i == 0 ? 4.2 : 2.4) * (1 - u * 0.75);
                pen.curtain(ground, 0.6 + (radius - 0.6) * go, high, age * 0.03 + i, WeaponFx.RAINBOW, 0.95 * (1 - u * u));
                pen.rainbowRing(ground.add(0, 0.04, 0), FxPen.UP, 0.6 + (radius - 0.6) * go, age * 0.03, 1 - u);
            }
        }
        // les sept cristaux, aux pointes de l'etoile (elle est peinte a 45/64 de son rayon)
        for (int k = 0; k < 7; k++) {
            double grow = FxPen.out((age - 4 - k * 1.3) / 9.0) * Math.min(1, (1 - t) / 0.25);
            if (grow <= 0) {
                continue;
            }
            double ang = Math.PI * 2 * k / 7 + age * 0.018;
            Vec3 p = ground.add(Math.cos(ang) * radius * 0.56 * open, 0, Math.sin(ang) * radius * 0.56 * open);
            int rgb = WeaponFx.PRISM[k];
            pen.crystal(p.add(0, 0.75 * grow, 0), FxPen.UP, 1.7 * grow, 0.24 * grow, age * 0.09 + k, rgb, 0.95);
            pen.facing(Sprite.GLOW, p.add(0, 0.7, 0), 0.9 * grow, 0, rgb, 0.45 * a);
            pen.line(p.add(0, 1.6 * grow, 0), p.add(0, 1.6 * grow + 3.5 * grow, 0), 0.05, 0.0, rgb, 0.65 * a);
        }
        // les rubans autour du lanceur
        double rise = FxPen.out(age / 16.0);
        for (int k = 0; k < 7; k++) {
            pen.helix(ground, new Vec3(0, 3.6 * rise, 0), 1.0, 0.25, 1.1, k * Math.PI * 2 / 7 + age * 0.16, 0.07, WeaponFx.PRISM[k],
                    0.9 * FxPen.hold(t, 0.05, 0.6), 30);
        }
        if (age < 6) {
            pen.facing(Sprite.FLARE, ground.add(0, 1.2, 0), 2.6 * (1 - age / 6), 0.3, 0xFFFFFF, 1 - age / 6);
        }
    }

    /** Un allie couvert par l'Onde : un ecran d'aurore a sa taille, sept eclats qui tournent autour. */
    private static void ward(FxPen pen, double t, Vec3 feet, Entity follow, double time) {
        double h = follow == null ? 1.8 : follow.getBbHeight();
        double w = (follow == null ? 0.6 : follow.getBbWidth()) * 0.5 + 0.5;
        double a = FxPen.hold(t, 0.15, 0.35);
        double close = 1 + 1.4 * Math.max(0, 1 - t * 5);
        pen.curtain(feet.add(0, 0.05, 0), w * close, h * 0.75, time * 0.05, WeaponFx.RAINBOW, 0.45 * a);
        pen.flat(Sprite.SIGIL, feet.add(0, 0.06, 0), FxPen.UP, w * 1.5 * close, time * 0.05, 0xBFE9FF, 0.8 * a);
        for (int k = 0; k < 7; k++) {
            double ang = k * Math.PI * 2 / 7 + time * 0.11;
            Vec3 p = feet.add(Math.cos(ang) * w * close * 1.1, h * 0.55 + Math.sin(time * 0.12 + k) * 0.14, Math.sin(ang) * w * close * 1.1);
            pen.crystal(p, FxPen.UP, 0.42 * a, 0.085 * a, -ang, WeaponFx.PRISM[k], 0.95);
        }
    }

    // ================================================================ les lames

    /** Un croissant qui fauche : l'aplat teinte, son fil clair, et l'echo de la couleur voisine. */
    private static void crescent(FxPen pen, Vec3 pivot, Vec3 dir, double radius, double tilt, double from, double to, double t, int rgb,
                                 int echo, double alpha) {
        Vec3 d = dir.normalize();
        Vec3[] b = FxPen.basis(d);
        Vec3 side = b[0].scale(Math.cos(tilt)).add(b[1].scale(Math.sin(tilt)));
        double go = FxPen.out(t * 1.35);
        for (int i = 1; i >= 0; i--) {
            double ang = Mth.lerp(Math.max(0, go - i * 0.14), from, to);
            double rad = radius * (1 - i * 0.10) * (0.86 + 0.14 * go);
            Vec3 ux = d.scale(Math.cos(ang)).add(side.scale(Math.sin(ang)));
            Vec3 uy = side.scale(Math.cos(ang)).subtract(d.scale(Math.sin(ang)));
            double fade = alpha * (1 - t * t) * (i == 0 ? 1 : 0.55);
            pen.sprite(Sprite.SLASH, pivot, ux.scale(rad), uy.scale(rad), i == 0 ? rgb : echo, fade);
            if (i == 0) {
                pen.sprite(Sprite.EDGE, pivot, ux.scale(rad), uy.scale(rad), FxPen.mix(rgb, 0xFFFFFF, 0.8F), fade);
            }
        }
    }

    private static void slash(FxPen pen, Live fx, double t, Random r) {
        double tilt = (r.nextDouble() - 0.5) * 1.5 + (r.nextBoolean() ? 0 : Math.PI);
        Vec3 pivot = fx.at.subtract(fx.dir.normalize().scale(1.15));
        int next = (fx.colour + 1) % 7;
        crescent(pen, pivot, fx.dir, 1.75 * fx.scale, tilt, -0.75, 0.45, t, WeaponFx.PRISM[fx.colour % 7], WeaponFx.PRISM[next], 0.95);
        shards(pen, fx.at, fx.dir.normalize().scale(0.7), fx.colour, 5, 0.9, 0.17, t, r);
        if (t < 0.45) {
            pen.facing(Sprite.FLARE, pen.toward(fx.at, 0.5), 1.1 * (1 - t * 2.2), r.nextDouble(), 0xFFFFFF, 1 - t * 2.2);
        }
    }

    /** Un cristal de l'epee ou de l'arc se decharge : chaque couleur a SA forme, celle de son effet. */
    private static void gem(FxPen pen, Live fx, double age, double t, Random r) {
        Vec3 feet = fx.at;
        double h = fx.scale;                                     // la hauteur de la cible
        double w = 0.55 + 0.18 * h;
        double a = FxPen.hold(t, 0.08, 0.4);
        switch (fx.colour) {
            case 0 -> {                                          // rouge, le feu : une couronne de flammes
                for (int i = 0; i < 18; i++) {
                    double ang = Math.PI * 2 * i / 18 + r.nextDouble() * 0.3;
                    double beat = 0.75 + 0.25 * Math.sin(age * 0.9 + i * 2);
                    Vec3 p = feet.add(Math.cos(ang) * w * (0.75 + 0.35 * (i % 2)), 0, Math.sin(ang) * w * (0.75 + 0.35 * (i % 2)));
                    double tall = h * (0.6 + 0.7 * r.nextDouble()) * beat * FxPen.out(t * 4) * (1 - t * 0.4);
                    pen.standing(Sprite.PETAL, p, 0.34 * beat, tall, i % 2 == 0 ? 0xFF4A2A : 0xFF9A2E, a);
                }
                pen.flat(Sprite.RING, feet.add(0, 0.06, 0), FxPen.UP, w * (0.6 + 1.6 * FxPen.out(t)), 1, 0xFF6A2A, 0.9 * (1 - t));
            }
            case 1 -> {                                          // orange, la repulsion : trois ondes qui filent
                Vec3 d = fx.dir.normalize();
                Vec3 mid = feet.add(0, h * 0.55, 0);
                for (int i = 0; i < 3; i++) {
                    double u = Mth.clamp(t * 1.8 - i * 0.18, 0, 1);
                    pen.flat(Sprite.RING, mid.add(d.scale(3.2 * FxPen.out(u))), d, 0.45 + 1.0 * u, i, i == 1 ? 0xFFD07A : 0xFF8A2B, Math.sin(Math.PI * u));
                }
                for (int i = 0; i < 8; i++) {
                    Vec3 o = FxPen.rim(mid, FxPen.basis(d), 0.25 + 0.6 * r.nextDouble(), r.nextDouble() * 6.3);
                    double go = 3.4 * FxPen.out(t * 1.4) * (0.6 + 0.5 * r.nextDouble());
                    pen.line(Sprite.STREAK, o.add(d.scale(go * 0.45)), o.add(d.scale(go)), 0.05, 0.05, 0xFFB040, 1 - t);
                }
            }
            case 2 -> {                                          // jaune, l'aveuglement : un soleil devant les yeux
                Vec3 head = pen.toward(feet.add(0, h * 0.88, 0), 0.6);
                pen.facing(Sprite.STAR, head, 0.75 + 0.35 * FxPen.out(t), age * 0.09, 0xFFE25A, a);
                pen.facing(Sprite.FLARE, head, (1.7 - 0.7 * t) * a, age * 0.05, 0xFFF3B0, a);
                pen.facing(Sprite.FLARE, head, (1.1 - 0.4 * t) * a, 0.78 - age * 0.07, 0xFFC92E, a);
                pen.facing(Sprite.GLOW, head, 1.3, 0, 0xFFC93A, 0.9 * a);
            }
            case 6 -> {                                          // rose, le poison : le venin coule le long du corps et fume
                for (int i = 0; i < 14; i++) {
                    double ang = r.nextDouble() * 6.3, u = (t * 1.6 + r.nextDouble()) % 1.0;
                    double y = h * (1.05 - u * u);
                    Vec3 p = feet.add(Math.cos(ang) * w * 0.85, y, Math.sin(ang) * w * 0.85);
                    int rgb = i % 2 == 0 ? 0xF25AC0 : 0xB04CFF;
                    pen.line(Sprite.STREAK, p.add(0, h * 0.20 * (0.4 + u), 0), p, 0.02, 0.07, rgb, a * Math.min(1, 6 * (1 - u)));
                    pen.facing(Sprite.GLOW, p, 0.10, 0, rgb, a * (1 - u));
                }
                for (int i = 0; i < 8; i++) {
                    double ang = i * 0.785 + r.nextDouble();
                    Vec3 p = feet.add(Math.cos(ang) * w * (0.8 + t), 0.12 + 0.35 * t * r.nextDouble(), Math.sin(ang) * w * (0.8 + t));
                    pen.facing(Sprite.GLOW, p, 0.30 + 0.30 * t, 0, 0xC050E0, 0.35 * a);
                }
                pen.flat(Sprite.STAR, feet.add(0, 0.06, 0), FxPen.UP, w * 1.7, -age * 0.06, 0xF25AC0, 0.8 * a);
            }
            default -> {                                         // vert ou bleu, la prise : des cristaux sortent du sol
                int rgb = fx.colour == 4 ? 0x7FDCFF : 0x4DEB82;
                for (int i = 0; i < 9; i++) {
                    double ang = Math.PI * 2 * i / 9 + r.nextDouble() * 0.35;
                    double grow = FxPen.out((age - r.nextDouble() * 4) / 5.0) * Math.min(1, (1 - t) / 0.3);
                    if (grow <= 0) {
                        continue;
                    }
                    double tall = h * (0.45 + 0.45 * r.nextDouble()) * grow;
                    Vec3 p = feet.add(Math.cos(ang) * w, tall * 0.34, Math.sin(ang) * w);
                    pen.crystal(p, new Vec3(-Math.cos(ang) * 0.35, 1, -Math.sin(ang) * 0.35), tall, 0.13 * grow, ang, i % 3 == 0 ? FxPen.mix(rgb, 0xFFFFFF, 0.4F) : rgb, 0.92);
                }
                pen.flat(Sprite.RING, feet.add(0, 0.06, 0), FxPen.UP, w * (0.5 + 1.5 * FxPen.out(t * 1.5)), 2, rgb, 0.8 * (1 - t));
            }
        }
    }

    /**
     * LE TONNERRE CRISTALLIN : la foudre a trois epaisseurs, les couleurs la descendent, elle se redessine deux
     * fois avant de s'eteindre ; au pied, le sol se fend, l'onde part, des cristaux giclent.
     */
    private static void thunder(FxPen pen, Live fx, double age, double t) {
        Vec3 foot = fx.at;
        double flick = age < 2 ? 1 : age < 3.5 ? 0.35 : age < 6 ? 1 : Math.max(0, 1 - (age - 6) / 6);
        if (flick > 0) {
            Random r = new Random(fx.seed + (age < 3.5 ? 0 : 77));
            int nodes = 34;
            Vec3 last = foot;
            for (int i = 1; i <= nodes; i++) {
                double u = (double) i / nodes;
                double wide = 0.35 + 1.1 * u;
                Vec3 p = foot.add((r.nextDouble() - 0.5) * wide * 1.6, 26 * u, (r.nextDouble() - 0.5) * wide * 1.6);
                int rgb = FxPen.tint(WeaponFx.RAINBOW, (float) (u * 1.4 + age * 0.05));
                bolt(pen, last, p, 1.0, rgb, flick);
                if (i > 5 && r.nextDouble() < 0.30) {
                    Vec3 b = p;
                    Vec3 way = new Vec3(r.nextDouble() - 0.5, -0.55, r.nextDouble() - 0.5).normalize();
                    for (int k = 0; k < 7; k++) {
                        Vec3 q = b.add(way.scale(0.7)).add((r.nextDouble() - 0.5) * 0.6, (r.nextDouble() - 0.5) * 0.4, (r.nextDouble() - 0.5) * 0.6);
                        bolt(pen, b, q, 0.6 - 0.07 * k, FxPen.tint(WeaponFx.RAINBOW, (float) u + k * 0.1F), flick);
                        b = q;
                    }
                }
                last = p;
            }
            pen.facing(Sprite.GLOW, pen.toward(foot.add(0, 0.6, 0), 0.8), 3.2, 0, 0x9FC8FF, 0.8 * flick);
            pen.facing(Sprite.FLARE, pen.toward(foot.add(0, 0.6, 0), 0.8), 3.4 * flick, 0.3, 0xFFFFFF, flick);
        }
        Random r = new Random(fx.seed + 5);
        Vec3 ground = foot.add(0, 0.07, 0);
        pen.flat(Sprite.CRACK, ground, FxPen.UP, 3.3 * FxPen.out(t * 5), r.nextDouble() * 6, FxPen.tint(WeaponFx.RAINBOW, (float) t * 1.5F), 1 - t * t);
        for (int i = 0; i < 3; i++) {
            double u = t * 1.5 - i * 0.12;
            if (u > 0 && u < 1) {
                pen.rainbowRing(ground.add(0, 0.03 * i, 0), FxPen.UP, 0.5 + 4.2 * FxPen.out(u), i * 2, 1 - u);
            }
        }
        shards(pen, ground, new Vec3(0, 0.9, 0), WeaponFx.RAINBOW, 16, 2.4, 0.42, t, r);
    }

    /** Un brin de foudre : un halo, la couleur, le coeur blanc. */
    private static void bolt(FxPen pen, Vec3 a, Vec3 b, double w, int rgb, double alpha) {
        Vec3 over = b.subtract(a).scale(0.06);                   // les segments se chevauchent : pas de jour aux coudes
        pen.line(Sprite.SOFT, a, b, 0.62 * w, 0.62 * w, rgb, 0.45 * alpha);
        pen.line(Sprite.SOFT, a.subtract(over), b.add(over), 0.22 * w, 0.22 * w, rgb, alpha);
        pen.line(a.subtract(over), b.add(over), 0.035 * w, 0.035 * w, 0xFFFFFF, alpha);
    }

    // ================================================================ le glaive

    private static int ember(double heat) {
        return EMBER[Mth.clamp((int) Math.round(heat * (EMBER.length - 1)), 0, EMBER.length - 1)];
    }

    /** Le croissant de Rage : a chaque cran il est plus large, plus rouge, et la foudre court sur son fil. */
    private static void rage(FxPen pen, Live fx, double t, Random r) {
        double heat = fx.colour / 5.0;
        double tilt = (r.nextDouble() - 0.5) * 0.9 + (r.nextBoolean() ? 0 : Math.PI);
        Vec3 d = fx.dir.normalize();
        Vec3 pivot = fx.at.subtract(d.scale(1.5));
        double radius = 2.0 + 0.9 * heat;
        crescent(pen, pivot, d, radius, tilt, -0.95, 0.65, t, ember(heat), ember(heat + 0.35), 1.0);
        Vec3[] b = FxPen.basis(d);
        Vec3 side = b[0].scale(Math.cos(tilt)).add(b[1].scale(Math.sin(tilt)));
        Vec3 last = null;
        int links = 4 + fx.colour * 2;
        for (int i = 0; i <= links; i++) {
            double ang = -1.0 + 1.9 * i / links;
            double rad = radius * (0.90 + 0.16 * r.nextDouble());
            Vec3 p = pivot.add(d.scale(Math.cos(ang) * rad)).add(side.scale(Math.sin(ang) * rad));
            if (last != null && fx.colour > 0) {
                bolt(pen, last, p, 0.30, ember(heat + 0.2), 1 - t);
            }
            last = p;
        }
        shards(pen, fx.at, d.scale(0.9), 1, 4 + fx.colour, 1.2, 0.2, t, r);
    }

    /** LA CUREE : trois lames de braise font le tour du porteur, le sol se marque, un mur de feu bas s'ecarte. */
    private static void cull(FxPen pen, Live fx, double t, Random r) {
        double radius = fx.scale;
        Vec3 c = fx.at;
        double go = FxPen.out(t);
        for (int i = 0; i < 3; i++) {
            double ang = i * Math.PI * 2 / 3 + go * Math.PI * 1.7;
            double y = 0.55 + 0.45 * i;
            double rad = radius * (0.55 + 0.45 * go);
            Vec3 ux = new Vec3(Math.cos(ang), 0.06 * (i - 1), Math.sin(ang));
            Vec3 uy = new Vec3(-Math.sin(ang), 0, Math.cos(ang));
            double a = 1 - t * t;
            pen.sprite(Sprite.SLASH, c.add(0, y, 0), ux.scale(rad), uy.scale(rad), ember(0.5 + 0.25 * i), a);
            pen.sprite(Sprite.EDGE, c.add(0, y, 0), ux.scale(rad), uy.scale(rad), 0xFFE9B8, a);
        }
        pen.curtain(c.add(0, 0.05, 0), 0.8 + (radius - 0.8) * go, 1.5 * (1 - t), t * 2, 0, 0.9 * (1 - t));
        pen.flat(Sprite.RING, c.add(0, 0.08, 0), FxPen.UP, 0.8 + (radius - 0.8) * go, 1, 0xFF9A3A, 1 - t);
        pen.flat(Sprite.CRACK, c.add(0, 0.07, 0), FxPen.UP, radius * 0.75 * FxPen.out(t * 3), r.nextDouble() * 6, 0xFF4A20, 1 - t);
        shards(pen, c.add(0, 0.8, 0), Vec3.ZERO, 0, 12, radius * 0.7, 0.34, t, r);
    }

    /** LA RUEE : un sillage de lames le long du bond, qui s'eteint de l'arriere vers l'avant. */
    private static void dash(FxPen pen, Live fx, double t, Random r) {
        double length = fx.dir.length();
        Vec3 d = fx.dir.normalize();
        double heat = fx.colour / 5.0;
        Vec3 from = fx.at;
        for (int k = 0; k < 4; k++) {
            pen.helix(from, fx.dir, 0.35, 0.95, 1.6, k * Mth.HALF_PI + t * 3, 0.13 * (1 - t), ember(heat + 0.2 * (k % 2)), 1 - t, 26);
        }
        for (int i = 0; i < 6; i++) {
            double u = (i + 0.5) / 6;
            double a = Mth.clamp(1.0 - (t - u * 0.35) * 2.0, 0, 1) * (t > u * 0.25 ? 1 : 0);
            Vec3 p = from.add(d.scale(length * u));
            pen.flat(Sprite.RING, p, d, 0.55 + 0.9 * FxPen.out(t * 1.2 - u * 0.2), i, ember(heat + u * 0.4), 0.75 * a);
            crescent(pen, p.subtract(d.scale(0.9)), d, 1.5, i * 1.1, -0.35, 0.25, t, ember(heat + 0.3), ember(heat), 0.65 * a);
        }
        for (int i = 0; i < 12; i++) {
            Vec3 o = FxPen.rim(from.add(d.scale(length * r.nextDouble() * 0.7)), FxPen.basis(d), 0.3 + r.nextDouble(), r.nextDouble() * 6.3);
            pen.line(Sprite.STREAK, o, o.add(d.scale(1.4 + r.nextDouble() * 1.6)), 0.06, 0.06, 0xFFDFA0, 0.9 * (1 - t));
        }
    }

    // ================================================================ l'arc

    /** La couleur du cran : rouge, orange, bleu, rose, puis l'arc-en-ciel. */
    private static int notch(int stage) {
        return switch (stage) {
            case 0, 1 -> 0;
            case 2 -> 1;
            case 3 -> 4;
            case 4 -> 6;
            default -> WeaponFx.RAINBOW;
        };
    }

    /** LA TENSION : devant l'archer, un cercle par cran atteint ; au cinquieme, le sceau entier s'allume. */
    private static void tension(FxPen pen, Player archer, float partial, double time) {
        float used = archer.getUseItem().getUseDuration(archer) - archer.getUseItemRemainingTicks() + partial;
        int stage = ArcenciumBowItem.stageForTicks((int) used, archer.getUseItem());
        if (stage == 0) {
            return;
        }
        Vec3 look = archer.getViewVector(partial);
        boolean own = archer == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
        if (own) {
            sight(pen, archer.getEyePosition(partial).add(look.scale(1.9)), look, archer, used, stage, time);
            return;
        }
        Vec3 c = archer.getEyePosition(partial).add(look.scale(1.35)).add(0, -0.12, 0);
        for (int i = 1; i <= stage; i++) {
            double fresh = Mth.clamp((used - ArcenciumBowItem.ticksForStage(i, archer.getUseItem())) / 5.0, 0, 1);
            double r = (0.20 + 0.085 * i) * (1.6 - 0.6 * FxPen.out(fresh));
            int rgb = FxPen.tint(notch(i), (float) (time * 0.02));
            pen.flat(i % 2 == 0 ? Sprite.SIGIL : Sprite.RING, c.add(look.scale(0.05 * i)), look, r, time * 0.05 * (i % 2 == 0 ? 1 : -1), rgb,
                    0.9 * fresh);
            double ang = time * 0.12 + i * Math.PI * 2 / 5;
            pen.crystal(FxPen.rim(c, FxPen.basis(look), r, ang), look, 0.13, 0.028, ang, rgb, fresh);
        }
        if (stage >= ArcenciumBowItem.MAX_STAGE) {
            pen.flat(Sprite.STAR, c.add(look.scale(0.3)), look, 0.5, -time * 0.08, FxPen.tint(WeaponFx.RAINBOW, (float) (time * 0.03)), 0.95);
        }
    }

    /** Ce qu'en voit l'archer : un seul cercle fin, vide au milieu (on vise a travers), et un cristal par cran. */
    private static void sight(FxPen pen, Vec3 c, Vec3 look, Player archer, float used, int stage, double time) {
        double fresh = Mth.clamp((used - ArcenciumBowItem.ticksForStage(stage, archer.getUseItem())) / 5.0, 0, 1);
        double r = 0.30 * (1.25 - 0.25 * FxPen.out(fresh));
        boolean full = stage >= ArcenciumBowItem.MAX_STAGE;
        pen.flat(Sprite.RING, c, look, r, time * 0.03, FxPen.tint(notch(stage), (float) (time * 0.02)), full ? 0.55 : 0.32);
        for (int i = 1; i <= stage; i++) {
            double ang = time * 0.04 + i * Math.PI * 2 / 5;
            pen.crystal(FxPen.rim(c, FxPen.basis(look), r, ang), look, 0.075, 0.016, ang, FxPen.tint(notch(i), (float) (time * 0.02)),
                    i == stage ? fresh : 1);
        }
    }

    /** La trainee d'une fleche : un trait vif et, selon le cran, un a sept rubans qui s'enroulent. */
    private static void arrow(FxPen pen, Live fx, Vec3 now, Entity arrow, double time) {
        if (fx.path.isEmpty()) {
            return;
        }
        double fade = fx.gone < 0 ? 1 : Mth.clamp(1 - (time - fx.gone) / 8.0, 0, 1);
        List<Vec3> path = new ArrayList<>();
        if (arrow != null && fx.gone < 0) {
            path.add(now);
        }
        path.addAll(fx.path);
        trail(pen, path, notch(fx.colour), fx.colour >= 5 ? 5 : Math.max(1, fx.colour - 1), fx.colour >= 5 ? 0.30 : 0.16, 0.05 + 0.012 * fx.colour, time, fade);
        if (fx.gone < 0) {
            int rgb = FxPen.tint(notch(fx.colour), (float) time * 0.05F);
            pen.facing(Sprite.GLOW, path.get(0), 0.30 + 0.06 * fx.colour, 0, rgb, 0.8);
            pen.facing(Sprite.FLARE, path.get(0), 0.35 + 0.10 * fx.colour, time * 0.2, FxPen.mix(rgb, 0xFFFFFF, 0.6F), 0.9);
        }
    }

    /**
     * Une trainee le long d'un chemin (le plus recent d'abord) : le coeur, son halo, et « strands » rubans en
     * helice qui s'ouvrent vers l'arriere.
     */
    static void trail(FxPen pen, List<Vec3> path, int colour, int strands, double spread, double width, double time, double fade) {
        double done = 0;
        double total = 0;
        for (int i = 1; i < path.size(); i++) {
            total += path.get(i).distanceTo(path.get(i - 1));
        }
        if (total < 0.05) {
            return;
        }
        for (int i = 1; i < path.size(); i++) {
            Vec3 a = path.get(i - 1);
            Vec3 b = path.get(i);
            double len = a.distanceTo(b);
            if (len < 1.0e-4) {
                continue;
            }
            Vec3[] basis = FxPen.basis(a.subtract(b));
            int cuts = Math.max(1, Math.min(8, (int) (len * 3.2)));
            for (int k = 0; k < cuts; k++) {
                double s0 = done + len * k / cuts;
                double s1 = done + len * (k + 1) / cuts;
                Vec3 p0 = a.lerp(b, (double) k / cuts);
                Vec3 p1 = a.lerp(b, (double) (k + 1) / cuts);
                double q0 = (1 - s0 / total) * pen.clear(p0);
                double q1 = (1 - s1 / total) * pen.clear(p1);
                int rgb = FxPen.tint(colour, (float) (s0 * 0.16 - time * 0.04));
                pen.line(Sprite.SOFT, p0, p1, width * 4.2 * q0, width * 4.2 * q1, rgb, 0.75 * fade * q0);
                pen.line(p0, p1, width * q0, width * q1, FxPen.mix(rgb, 0xFFFFFF, 0.55F), 0.95 * fade * q0);
                for (int n = 0; n < strands; n++) {
                    double open0 = spread * Math.min(1, s0 * 0.8);
                    double open1 = spread * Math.min(1, s1 * 0.8);
                    double base = n * Math.PI * 2 / strands + time * 0.35;
                    int strand = colour == WeaponFx.RAINBOW ? WeaponFx.PRISM[n * 7 / strands % 7] : FxPen.mix(rgb, 0xFFFFFF, n % 2 * 0.35F);
                    pen.line(FxPen.rim(p0, basis, open0, base + s0 * 1.9), FxPen.rim(p1, basis, open1, base + s1 * 1.9),
                            width * 0.55 * q0, width * 0.55 * q1, strand, 0.9 * fade * q0);
                }
            }
            done += len;
        }
    }

    /** La Fleche Prismatique eclate : trois sceaux croises, une couronne de rayons, des cristaux de toutes les couleurs. */
    private static void burst(FxPen pen, Live fx, double t, Random r) {
        double s = fx.scale;
        double go = FxPen.out(t);
        double a = 1 - t * t;
        for (int i = 0; i < 3; i++) {
            Vec3 n = i == 0 ? FxPen.UP : i == 1 ? new Vec3(1, 0.4, 0.2) : new Vec3(-0.3, 0.4, 1);
            pen.flat(i == 0 ? Sprite.SIGIL : Sprite.RING, fx.at, n, s * (0.5 + 2.3 * go) * (1 - 0.15 * i), t * (i + 1), WeaponFx.PRISM[(i * 2 + 4) % 7], a);
        }
        for (int i = 0; i < 14; i++) {
            Vec3 d = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize();
            double far = s * (1.4 + 1.8 * r.nextDouble()) * go;
            pen.line(Sprite.STREAK, fx.at.add(d.scale(far * 0.35)), fx.at.add(d.scale(far)), 0.08, 0.08, WeaponFx.PRISM[i % 7], a);
        }
        pen.rainbowRing(fx.at, new Vec3(0.2, 1, -0.3), s * 3.0 * go, t * 2, a);
        pen.facing(Sprite.GLOW, pen.toward(fx.at, 0.5), s * 2.2 * (1 - t), 0, 0xC9A8FF, a);
        if (t < 0.4) {
            pen.facing(Sprite.FLARE, pen.toward(fx.at, 0.5), s * 2.8 * (1 - t * 2.5), 0.4, 0xFFFFFF, 1 - t * 2.5);
        }
        shards(pen, fx.at, Vec3.ZERO, WeaponFx.RAINBOW, 18, 2.2 * s, 0.34, t, r);
    }

    /** La Marque Prismatique : l'etoile a sept branches se referme sur la cible, a ses pieds et sur sa tete. */
    private static void mark(FxPen pen, double t, Vec3 feet, Entity follow, double time) {
        double h = follow == null ? 1.8 : follow.getBbHeight();
        double w = (follow == null ? 0.6 : follow.getBbWidth()) * 0.5 + 0.55;
        double close = 1 + 1.5 * Math.max(0, 1 - t * 4);
        double a = FxPen.hold(t, 0.12, 0.4);
        int rgb = FxPen.tint(WeaponFx.RAINBOW, (float) (time * 0.02));
        pen.flat(Sprite.STAR, feet.add(0, 0.06, 0), FxPen.UP, w * 1.5 * close, time * 0.06, rgb, a);
        pen.flat(Sprite.STAR, feet.add(0, h + 0.35, 0), FxPen.UP, 0.5 * close, -time * 0.10, rgb, a);
        for (int k = 0; k < 7; k++) {
            double ang = k * Math.PI * 2 / 7 + time * 0.06;
            pen.crystal(feet.add(Math.cos(ang) * w * close, h * (0.2 + 0.6 * t), Math.sin(ang) * w * close), FxPen.UP, 0.26 * a, 0.06 * a, ang,
                    WeaponFx.PRISM[k], 0.95);
        }
    }

    /** Un eclat qui saute d'une cible a l'autre : un trait de foudre de sa couleur. */
    private static void beam(FxPen pen, Live fx, double t, Random r) {
        Vec3 last = fx.at;
        int rgb = FxPen.tint(fx.colour, r.nextFloat());
        int n = Math.max(3, (int) (fx.dir.length() * 1.6));
        for (int i = 1; i <= n; i++) {
            double bend = i == n ? 0 : 0.22;
            Vec3 p = fx.at.add(fx.dir.scale((double) i / n)).add((r.nextDouble() - 0.5) * bend, (r.nextDouble() - 0.5) * bend, (r.nextDouble() - 0.5) * bend);
            bolt(pen, last, p, 0.55 * (1 - 0.6 * t), rgb, 1 - t);
            last = p;
        }
        Vec3 head = fx.at.add(fx.dir.scale(FxPen.out(t * 2)));
        pen.crystal(head, fx.dir, 0.42 * (1 - t), 0.11 * (1 - t), t * 9, rgb, 1 - t);
    }
}
