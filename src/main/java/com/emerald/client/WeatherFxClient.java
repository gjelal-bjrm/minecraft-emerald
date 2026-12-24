package com.emerald.client;

import com.emerald.main.EmeraldWeaponsMod;
import com.emerald.network.WeatherFxPayload;
import com.emerald.particles.ModParticles;
import com.emerald.weather.Weather;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * CE QUI TOMBE ET CE QUI S'ELEVE, EN VRAIS BLOCS (cahier §115).
 *
 *   - LES METEORES : une roche de magma et de pierre noire qui tourne, une langue de feu derriere elle,
 *     une trainee de fumee qui reste dans le ciel, et un anneau de braises qui se resserre au sol. On ne
 *     voyait qu'un point blanc et des carres orange.
 *   - LES ROCHERS DE LA DECHIRURE : des morceaux du sol, le VRAI -- les blocs sont lus la ou ils
 *     s'arrachent, herbe comprise --, qui montent et restent suspendus. Ils tremblent quand la gravite
 *     va revenir, et retombent avec elle. L'eclat de terre en croix faisait dessin d'enfant.
 *
 * Le serveur ne dit que « ici, dans tant de tiques » (WeatherFxPayload). Les blocs se dessinent avec le
 * rendu des entites : un pack de shaders les eclaire comme le reste du monde.
 */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID, value = Dist.CLIENT)
public final class WeatherFxClient {

    private static final int FULL = 0xF000F0;
    /** La hauteur d'ou l'on voit entrer un meteore. */
    private static final double FALL_HEIGHT = 150.0;

    private static final class Meteor {
        final Vec3 target;
        final double driftX;
        final double driftZ;
        final int total;
        final long seed;
        int age;

        Meteor(Vec3 target, double driftX, double driftZ, int total, long seed) {
            this.target = target;
            this.driftX = driftX;
            this.driftZ = driftZ;
            this.total = total;
            this.seed = seed;
        }

        Vec3 at(double age) {
            double k = Math.max(0.0, 1.0 - age / this.total);
            return this.target.add(this.driftX * k, FALL_HEIGHT * k, this.driftZ * k);
        }
    }

    private record Piece(int x, int y, int z, BlockState state, int tint) {
    }

    private static final class Rock {
        final List<Piece> pieces;
        final double x;
        final double z;
        final double ground;
        final double hover;
        final float scale;
        final float spin;
        final float tilt;
        final float phase;
        final int life;
        double y;
        double yo;
        double vy;
        boolean falling;
        int age;

        Rock(List<Piece> pieces, double x, double ground, double z, double hover, float scale, RandomSource random) {
            this.pieces = pieces;
            this.x = x;
            this.z = z;
            this.ground = ground;
            this.hover = hover;
            this.scale = scale;
            this.y = this.yo = ground - 0.6;
            this.vy = 0.0;
            this.spin = (random.nextFloat() - 0.5F) * 0.7F;
            this.tilt = (random.nextFloat() - 0.5F) * 34.0F;
            this.phase = random.nextFloat() * Mth.TWO_PI;
            this.life = 700 + random.nextInt(500);
        }
    }

    private record Smoke(Vec3 at, long until) {
    }

    private static final int ROCKS = 30;

    private static final List<Meteor> meteors = new ArrayList<>();
    private static final List<Rock> rocks = new ArrayList<>();
    private static final List<Smoke> craters = new ArrayList<>();
    /** L'annonce d'un choc de gravite : ce qu'il en reste, et sa duree. */
    private static int warnLeft;
    private static int warnTotal = 1;
    private static int heavyLeft;

    private WeatherFxClient() {
    }

    public static void accept(WeatherFxPayload p) {
        switch (p.kind()) {
            case WeatherFxPayload.METEOR -> meteors.add(new Meteor(new Vec3(p.x(), p.y(), p.z()), p.a(), p.b(),
                    p.ticks(), Double.doubleToLongBits(p.x() * 31 + p.z())));
            case WeatherFxPayload.GRAVITY_WARN -> {
                warnLeft = warnTotal = Math.max(1, p.ticks());
            }
            case WeatherFxPayload.GRAVITY_SHOCK -> {
                warnLeft = 0;
                heavyLeft = p.ticks();
                for (Rock rock : rocks) {
                    rock.falling = true;
                    rock.vy = -0.9;
                }
            }
            case WeatherFxPayload.RIFT_JUMP -> RiftClient.jump((int) p.a());
            default -> {
            }
        }
    }

    /** La tension avant un choc, de 0 a 1 : le ciel s'ecarte, les rochers tremblent. */
    static float strain() {
        return warnLeft <= 0 ? 0.0F : 1.0F - warnLeft / (float) warnTotal;
    }

    // ================================================================ la vie

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        if (level == null || player == null) {
            meteors.clear();
            rocks.clear();
            craters.clear();
            warnLeft = heavyLeft = 0;
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        if (warnLeft > 0) {
            warnLeft--;
        }
        if (heavyLeft > 0) {
            heavyLeft--;
        }
        tickMeteors(level, level.random);
        tickRocks(level, player, level.random);
    }

    private static void tickMeteors(ClientLevel level, RandomSource random) {
        Iterator<Meteor> it = meteors.iterator();
        while (it.hasNext()) {
            Meteor meteor = it.next();
            meteor.age++;
            Vec3 at = meteor.at(meteor.age);
            Vec3 back = meteor.at(meteor.age - 1).subtract(at);
            // la fumee reste ou le meteore est passe, les braises s'en detachent
            for (int i = 0; i < 2; i++) {
                Vec3 p = at.add(back.scale(1.0 + i * 0.5)).add(spread(random, 0.8));
                level.addAlwaysVisibleParticle(ModParticles.CRATER_SMOKE.get(), true, p.x, p.y, p.z, 0, 0.03, 0);
            }
            for (int i = 0; i < 7; i++) {
                Vec3 p = at.add(back.scale(random.nextDouble() * 1.6)).add(spread(random, 1.4));
                level.addAlwaysVisibleParticle(ModParticles.METEOR_EMBER.get(), true, p.x, p.y, p.z,
                        back.x * 0.12 + (random.nextDouble() - 0.5) * 0.12, back.y * 0.10,
                        back.z * 0.12 + (random.nextDouble() - 0.5) * 0.12);
            }
            // L'ANNEAU AU SOL se resserre : ou, et dans combien de temps
            double k = 1.0 - meteor.age / (double) meteor.total;
            double ring = 2.0 + 5.5 * k;
            for (int i = 0; i < 4; i++) {
                double a = random.nextDouble() * Math.PI * 2;
                double x = meteor.target.x + Math.cos(a) * ring;
                double z = meteor.target.z + Math.sin(a) * ring;
                level.addAlwaysVisibleParticle(ModParticles.METEOR_EMBER.get(), true, x, ground(level, x, z) + 0.1, z,
                        0.0, 0.04 + 0.05 * (1.0 - k), 0.0);
            }
            if (meteor.age >= meteor.total) {
                it.remove();
                impact(level, random, meteor.target);
            }
        }
        long now = level.getGameTime();
        craters.removeIf(c -> now > c.until());
        for (Smoke crater : craters) {
            if (random.nextInt(4) == 0) {
                Vec3 p = crater.at().add(spread(random, 2.4));
                level.addAlwaysVisibleParticle(ModParticles.CRATER_SMOKE.get(), true, p.x, crater.at().y - 1.5, p.z,
                        0.0, 0.05, 0.0);
            }
            if (random.nextInt(5) == 0) {
                Vec3 p = crater.at().add(spread(random, 2.8));
                level.addParticle(ModParticles.METEOR_EMBER.get(), p.x, crater.at().y - 1.8, p.z, 0.0, 0.06, 0.0);
            }
        }
    }

    private static void impact(ClientLevel level, RandomSource random, Vec3 at) {
        level.addAlwaysVisibleParticle(ModParticles.GROUND_SHOCK.get(), true, at.x, at.y + 0.2, at.z, 0, 0, 0);
        for (int i = 0; i < 90; i++) {                       // la gerbe
            double a = random.nextDouble() * Math.PI * 2;
            double sp = 0.10 + random.nextDouble() * 0.55;
            level.addAlwaysVisibleParticle(ModParticles.METEOR_EMBER.get(), true, at.x, at.y + 0.8, at.z,
                    Math.cos(a) * sp, 0.25 + random.nextDouble() * 0.75, Math.sin(a) * sp);
        }
        for (int i = 0; i < 34; i++) {                       // la couronne de poussiere, puis la colonne
            double a = i / 34.0 * Math.PI * 2;
            double sp = i % 2 == 0 ? 0.34 : 0.10;
            level.addAlwaysVisibleParticle(ModParticles.CRATER_SMOKE.get(), true, at.x + Math.cos(a) * 1.5,
                    at.y + 0.4 + random.nextDouble() * 2.0, at.z + Math.sin(a) * 1.5, Math.cos(a) * sp,
                    i % 2 == 0 ? 0.02 : 0.28, Math.sin(a) * sp);
        }
        craters.add(new Smoke(at, level.getGameTime() + 900));
    }

    private static Vec3 spread(RandomSource random, double r) {
        return new Vec3((random.nextDouble() - 0.5) * 2 * r, (random.nextDouble() - 0.5) * 2 * r,
                (random.nextDouble() - 0.5) * 2 * r);
    }

    static double ground(ClientLevel level, double x, double z) {
        // la carte des hauteurs « sans feuilles » n'existe que chez le serveur : on part de celle du
        // client, et l'on descend a travers l'arbre
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(Mth.floor(x),
                level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z)) - 1, Mth.floor(z));
        for (int i = 0; i < 40; i++) {
            BlockState state = level.getBlockState(pos);
            if (!state.is(net.minecraft.tags.BlockTags.LEAVES) && !state.is(net.minecraft.tags.BlockTags.LOGS)
                    && !(state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty())) {
                break;
            }
            pos.move(0, -1, 0);
        }
        return pos.getY() + 1;
    }

    // ---------------------------------------------------------------- les rochers

    private static void tickRocks(ClientLevel level, LocalPlayer player, RandomSource random) {
        boolean on = WeatherClient.current() == Weather.DECHIRURE;
        if (on && heavyLeft <= 0 && warnLeft <= 0 && rocks.size() < ROCKS && random.nextInt(5) == 0) {
            Rock rock = tearOff(level, player, random);
            if (rock != null) {
                rocks.add(rock);
            }
        }
        Iterator<Rock> it = rocks.iterator();
        while (it.hasNext()) {
            Rock rock = it.next();
            rock.age++;
            rock.yo = rock.y;
            if (!on || rock.age > rock.life) {
                rock.falling = true;                         // la tempete finie, tout retombe
            }
            double away = Math.hypot(rock.x - player.getX(), rock.z - player.getZ());
            if (away > 90.0) {
                it.remove();
                continue;
            }
            if (rock.falling) {
                rock.vy = Math.max(-2.6, rock.vy - 0.08);
                rock.y += rock.vy;
                if (rock.y <= rock.ground) {
                    it.remove();
                    crash(level, random, rock, away);
                }
                continue;
            }
            double goal = rock.ground + rock.hover + Math.sin(rock.age * 0.03 + rock.phase) * 0.5;
            rock.vy += (Mth.clamp((goal - rock.y) * 0.012, -0.03, 0.075) - rock.vy) * 0.05;
            rock.y += rock.vy;
            if (random.nextInt(rock.age < 60 ? 2 : 14) == 0) {     // la terre qui s'en detache
                level.addParticle(ModParticles.FLOAT_DEBRIS.get(), rock.x + (random.nextDouble() - 0.5) * 2 * rock.scale,
                        rock.y - 0.4, rock.z + (random.nextDouble() - 0.5) * 2 * rock.scale, 0, 0, 0);
            }
        }
    }

    private static void crash(ClientLevel level, RandomSource random, Rock rock, double away) {
        int n = 6 + Math.min(24, rock.pieces.size() * 2);
        for (int i = 0; i < n; i++) {
            Piece piece = rock.pieces.get(random.nextInt(rock.pieces.size()));
            level.addParticle(new net.minecraft.core.particles.BlockParticleOption(
                            net.minecraft.core.particles.ParticleTypes.BLOCK, piece.state()),
                    rock.x + (random.nextDouble() - 0.5) * 2.4, rock.ground + 0.3, rock.z + (random.nextDouble() - 0.5) * 2.4,
                    (random.nextDouble() - 0.5) * 0.3, 0.2, (random.nextDouble() - 0.5) * 0.3);
            level.addParticle(ModParticles.QUAKE_DUST.get(), rock.x + (random.nextDouble() - 0.5) * 3.5, rock.ground + 0.2,
                    rock.z + (random.nextDouble() - 0.5) * 3.5, 0, 0, 0);
        }
        if (away < 40.0) {
            level.playLocalSound(rock.x, rock.ground, rock.z, SoundEvents.DEEPSLATE_BREAK, SoundSource.WEATHER,
                    1.4F, 0.45F + random.nextFloat() * 0.2F, false);
        }
    }

    /** Un morceau du sol, lu sur place. Un sur trois est gros. */
    private static Rock tearOff(ClientLevel level, LocalPlayer player, RandomSource random) {
        double angle = random.nextDouble() * Math.PI * 2;
        double dist = 9.0 + random.nextDouble() * 36.0;
        int x = Mth.floor(player.getX() + Math.cos(angle) * dist);
        int z = Mth.floor(player.getZ() + Math.sin(angle) * dist);
        int top = (int) ground(level, x, z) - 1;
        boolean big = random.nextInt(3) == 0 && dist > 14.0;
        double rx = big ? 1.7 + random.nextDouble() * 1.1 : 0.7 + random.nextDouble() * 0.6;
        double depth = big ? 2.4 + random.nextDouble() * 1.4 : 1.0 + random.nextDouble();
        List<Piece> pieces = new ArrayList<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int dy = 1; dy >= -4; dy--) {
                    // une carotte : large en haut, pointue en bas
                    double narrow = rx * (1.0 - Math.max(0, -dy) / (depth + 0.6));
                    double rough = 0.35 * SkyDraw.hash(dx * 7L + dz * 13L + dy * 3L, x * 31L + z);
                    if (dy < -depth || dx * dx + dz * dz > Math.max(0.0, narrow) * Math.max(0.0, narrow) + rough) {
                        continue;
                    }
                    pos.set(x + dx, top + dy, z + dz);
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir() || state.hasBlockEntity() || !state.getFluidState().isEmpty()
                            || state.getRenderShape() != RenderShape.MODEL) {
                        continue;
                    }
                    if (dy == 1 && !state.getCollisionShape(level, pos).isEmpty()) {
                        continue;                            // l'etage du dessus : l'herbe et les fleurs seules
                    }
                    pieces.add(new Piece(dx, dy, dz, state,
                            Minecraft.getInstance().getBlockColors().getColor(state, level, pos, 0)));
                }
            }
        }
        if (pieces.isEmpty()) {
            return null;
        }
        level.playLocalSound(x, top, z, SoundEvents.ROOTED_DIRT_BREAK, SoundSource.WEATHER, 1.2F, 0.5F, false);
        return new Rock(pieces, x + 0.5, top, z + 0.5, 4.0 + random.nextDouble() * (big ? 20.0 : 11.0),
                big ? 1.0F : 0.75F + random.nextFloat() * 0.25F, random);
    }

    // ================================================================ le dessin

    @SubscribeEvent
    public static void onRenderStage(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = event.getCamera().getPosition();
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES && !(rocks.isEmpty() && meteors.isEmpty())) {
            PoseStack world = event.getPoseStack();
            MultiBufferSource.BufferSource buffer = mc.renderBuffers().bufferSource();
            for (Rock rock : rocks) {
                rock(world, buffer, mc.level, rock, cam, partial);
            }
            for (Meteor meteor : meteors) {
                stone(world, buffer, meteor, cam, partial);
            }
            buffer.endBatch();
        }
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER && !meteors.isEmpty()) {
            MultiBufferSource.BufferSource buffer = SkyDraw.source();
            VertexConsumer vc = buffer.getBuffer(ModRenderTypes.SKY_LIGHT);
            for (Meteor meteor : meteors) {
                flame(event.getPoseStack().last().pose(), vc, meteor, cam, partial);
            }
            buffer.endBatch(ModRenderTypes.SKY_LIGHT);
        }
    }

    private static void rock(PoseStack pose, MultiBufferSource buffer, ClientLevel level, Rock rock, Vec3 cam, float partial) {
        double y = Mth.lerp(partial, rock.yo, rock.y);
        float age = rock.age + partial;
        float shake = strain() * 0.16F;
        pose.pushPose();
        pose.translate(rock.x - cam.x + Math.sin(age * 2.3 + rock.phase) * shake, y - cam.y + Math.sin(age * 3.1) * shake,
                rock.z - cam.z + Math.cos(age * 2.7 + rock.phase) * shake);
        // il ne penche qu'une fois sorti de terre
        float free = Mth.clamp((float) (y - rock.ground) / 2.5F, 0.0F, 1.0F);
        pose.mulPose(Axis.YP.rotationDegrees(age * rock.spin * free));
        pose.mulPose(Axis.ZP.rotationDegrees(rock.tilt * free));
        float s = rock.scale * Mth.clamp(age / 14.0F, 0.2F, 1.0F);
        pose.scale(s, s, s);
        int light = LevelRenderer.getLightColor(level, BlockPos.containing(rock.x, Math.max(y, rock.ground) + 1.5, rock.z));
        for (Piece piece : rock.pieces) {
            pose.pushPose();
            pose.translate(piece.x() - 0.5, piece.y(), piece.z() - 0.5);
            block(pose, buffer, piece.state(), piece.tint(), light);
            pose.popPose();
        }
        pose.popPose();
    }

    private static void block(PoseStack pose, MultiBufferSource buffer, BlockState state, int tint, int light) {
        BlockRenderDispatcher blocks = Minecraft.getInstance().getBlockRenderer();
        float r = tint == -1 ? 1.0F : (tint >> 16 & 255) / 255F;
        float g = tint == -1 ? 1.0F : (tint >> 8 & 255) / 255F;
        float b = tint == -1 ? 1.0F : (tint & 255) / 255F;
        RenderType type = ItemBlockRenderTypes.getRenderType(state, false);
        blocks.getModelRenderer().renderModel(pose.last(), buffer.getBuffer(type), state, blocks.getBlockModel(state),
                r, g, b, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
    }

    private static final BlockState[] CRUST = {Blocks.MAGMA_BLOCK.defaultBlockState(), Blocks.BLACKSTONE.defaultBlockState(),
            Blocks.MAGMA_BLOCK.defaultBlockState(), Blocks.CRYING_OBSIDIAN.defaultBlockState()};

    /** La roche : un amas de cubes de tailles inegales, qui tourne sur lui-meme. */
    private static void stone(PoseStack pose, MultiBufferSource buffer, Meteor meteor, Vec3 cam, float partial) {
        float age = meteor.age + partial;
        Vec3 at = meteor.at(age).subtract(cam);
        pose.pushPose();
        pose.translate(at.x, at.y + 1.0, at.z);
        pose.mulPose(Axis.XP.rotationDegrees(age * 9.0F));
        pose.mulPose(Axis.ZP.rotationDegrees(age * 6.0F));
        for (int i = 0; i < 9; i++) {
            double ox = i == 0 ? 0 : (SkyDraw.hash(i, meteor.seed) - 0.5) * 2.6;
            double oy = i == 0 ? 0 : (SkyDraw.hash(i, meteor.seed + 1) - 0.5) * 2.6;
            double oz = i == 0 ? 0 : (SkyDraw.hash(i, meteor.seed + 2) - 0.5) * 2.6;
            float s = i == 0 ? 2.5F : 1.0F + (float) SkyDraw.hash(i, meteor.seed + 3) * 0.9F;
            pose.pushPose();
            pose.translate(ox, oy, oz);
            pose.scale(s, s, s);
            pose.translate(-0.5, -0.5, -0.5);
            block(pose, buffer, CRUST[i % CRUST.length], -1, FULL);
            pose.popPose();
        }
        pose.popPose();
    }

    /** Le feu : un halo autour de la roche, et une langue qui s'etire derriere elle. */
    private static void flame(Matrix4f m, VertexConsumer vc, Meteor meteor, Vec3 cam, float partial) {
        double age = meteor.age + partial;
        Vec3 head = meteor.at(age).subtract(cam).add(0, 1.0, 0);
        Vec3 back = meteor.at(age - 1).subtract(meteor.at(age)).normalize();
        float in = (float) Math.min(1.0, age / 12.0);
        float beat = 0.9F + 0.1F * Mth.sin((float) age * 1.9F);
        int n = 14;
        Vec3[] path = new Vec3[n];
        double[] wide = new double[n];
        double[] thin = new double[n];
        float[][] fire = new float[n][];
        float[][] heart = new float[n][];
        for (int i = 0; i < n; i++) {
            double u = i / (double) (n - 1);
            path[i] = head.add(back.scale(u * 34.0)).add(Math.sin(age * 0.9 + i) * 0.5 * u, 0, Math.cos(age * 0.7 + i * 1.3) * 0.5 * u);
            wide[i] = (3.6 - 2.6 * u) * beat;
            thin[i] = (1.9 - 1.8 * u) * beat;
            float a = (float) Math.pow(1.0 - u, 1.3) * in;
            fire[i] = new float[]{1.0F, 0.42F - 0.26F * (float) u, 0.08F, 0.75F * a};
            heart[i] = new float[]{1.0F, 0.86F - 0.4F * (float) u, 0.46F - 0.4F * (float) u, 0.9F * a};
        }
        SkyDraw.ribbon(m, vc, path, wide, fire);
        SkyDraw.ribbon(m, vc, path, thin, heart);
        SkyDraw.glow(m, vc, head, 11.0 * beat, 0xFF6A1E, 0.55F * in);
        SkyDraw.glow(m, vc, head, 4.6, 0xFFC878, 0.60F * in);
    }
}
