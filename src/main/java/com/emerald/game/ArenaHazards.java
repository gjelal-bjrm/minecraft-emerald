package com.emerald.game;

import com.emerald.network.ArenaFxPayload;
import com.emerald.network.WeatherPulsePayload;
import com.emerald.weather.StormRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * LES DANGERS DE L'ARENE (cahier §133). « Qu'on sente le danger, qu'il y ait la lave, qu'il y ait plein de choses » (le
 * joueur, 24 dec.) : le lieu lui-meme se bat, a sa facon pour chaque boss.
 *
 *   FOURNAISE  des bombes de lave tombent de la colonne ; les fosses jaillissent.
 *   VIDE       de petits trous noirs s'ouvrent, tirent les joueurs a eux, puis crevent.
 *   FORGE      a chaque coup de marteau du ciel, des fissures de feu d'ame partent du centre, et deux fosses jaillissent.
 *   DESERT     des diables de sable courent dans l'arene et envoient en l'air qui les touche.
 *
 * TROIS REGLES. Tout S'ANNONCE : le sol montre ou il va frapper, une seconde et demie a quatre secondes avant. Un coup
 * retire une part de la vie maximale et ne tue JAMAIS a lui seul (StormRules.blow). Le boss et ses gardes n'en souffrent
 * pas : le lieu est avec eux. Plus le boss perd de vie, plus le lieu s'emballe ; il tombe, tout s'arrete.
 */
public final class ArenaHazards {

    /** La part de la vie maximale que prend chaque danger. */
    static final float BOMB = 0.14F;
    static final float GEYSER = 0.14F;
    static final float HOLE = 0.16F;
    static final float LINE = 0.13F;
    static final float DEVIL = 0.07F;

    /** On n'inquiete que les joueurs qui sont dans l'arene. */
    private static final double INSIDE = 62.0;
    /** Un repit en entrant, le temps de voir ou l'on est. */
    private static final int GRACE = 70;

    /** Un danger en cours ; places relatives au centre du sol de l'arene. */
    private static final class Threat {
        private final int kind;
        private final double x;
        private final double y;
        private final double z;
        private final double angle;
        private final double length;
        private final long hit;
        private final Set<UUID> struck = new HashSet<>();
        private boolean landed;

        private Threat(int kind, double x, double y, double z, double angle, double length, long hit) {
            this.kind = kind;
            this.x = x;
            this.y = y;
            this.z = z;
            this.angle = angle;
            this.length = length;
            this.hit = hit;
        }
    }

    private static final List<Threat> LIVE = new ArrayList<>();
    private static final Map<UUID, Long> RESTED = new HashMap<>();
    private static long nextMain;
    private static long nextPit;
    private static long entered = -1L;
    /** Le palier de colere deja annonce : 0, puis 1 aux deux tiers de la vie du boss, 2 au dernier tiers. */
    private static int stage;

    private ArenaHazards() {
    }

    static void clear() {
        LIVE.clear();
        RESTED.clear();
        nextMain = 0L;
        nextPit = 0L;
        entered = -1L;
        stage = 0;
    }

    /** Un joueur affronte le boss : la meteo lui laisse le ciel (WeatherManager). */
    public static boolean fighting() {
        return entered >= 0L;
    }

    /** Les dangers en cours : pour le banc. */
    static int live() {
        return LIVE.size();
    }

    static void tick(ServerLevel level) {
        GameState state = GameState.get(level);
        BlockPos at = state.finale();
        if (at.equals(BlockPos.ZERO) || state.finaleWon() != 0L || state.status() == GameState.Status.LOST) {
            if (!LIVE.isEmpty() || stage != 0 || entered >= 0L) {
                clear();
            }
            return;
        }
        step(level, at, ArenaTheme.of(state.finaleBoss()), () -> Finale.boss(level), level.players(), level.getGameTime());
    }

    /**
     * Une tique de l'arene : ce qui doit frapper frappe, puis, toutes les cinq tiques, le lieu decide.
     *
     * @param crowd les joueurs du monde ; le banc (ArcenciumAutotest) y met les siens, et fait courir l'heure
     */
    static void step(ServerLevel level, BlockPos at, ArenaTheme theme, Supplier<LivingEntity> who, List<? extends ServerPlayer> crowd, long now) {
        land(level, at, theme, crowd, now);
        if (now % 5 != 0) {
            return;
        }
        LivingEntity boss = who.get();
        List<ServerPlayer> targets = boss == null ? List.of() : targets(crowd, at);
        if (targets.isEmpty()) {
            entered = -1L;
            return;
        }
        if (entered < 0L) {
            entered = now;
            nextMain = now + GRACE;
            nextPit = now + GRACE * 2L;
        }
        float rage = Mth.clamp(1.0F - boss.getHealth() / boss.getMaxHealth(), 0.0F, 1.0F);
        anger(level, at, theme, crowd, rage, now);
        if (now - entered >= GRACE) {
            plan(level, at, theme, crowd, targets, rage, now);
        }
    }

    /** Les joueurs que l'arene attaque : vivants, en survie, dans ses murs. */
    private static List<ServerPlayer> targets(List<? extends ServerPlayer> crowd, BlockPos at) {
        List<ServerPlayer> found = new ArrayList<>();
        for (ServerPlayer player : crowd) {
            if (player.isAlive() && !player.isSpectator() && !player.isCreative()
                    && Math.hypot(player.getX() - at.getX() - 0.5, player.getZ() - at.getZ() - 0.5) < INSIDE
                    && player.getY() > at.getY() - 8 && player.getY() < at.getY() + 70) {
                found.add(player);
            }
        }
        return found;
    }

    /** Aux deux tiers et au dernier tiers de la vie du boss, le lieu s'emballe : on le voit, on l'entend, et c'est dit. */
    private static void anger(ServerLevel level, BlockPos at, ArenaTheme theme, List<? extends ServerPlayer> crowd, float rage, long now) {
        int next = rage >= 0.67F ? 2 : rage >= 0.34F ? 1 : 0;
        if (next <= stage) {
            if (rage < 0.10F) {
                stage = 0;                                   // le boss s'est soigne : le palier pourra se redire
            }
            return;
        }
        stage = next;
        nextMain = now;
        nextPit = now + 10;
        for (ServerPlayer player : crowd) {
            if (away(player, at) < 140.0) {
                PacketDistributor.sendToPlayer(player, new WeatherPulsePayload(theme.color, 34, 120));
                player.displayClientMessage(Component.translatable(theme.key("rage" + next)).withColor(theme.color), true);
            }
        }
        sound(level, at, 0, 6, 0, SoundEvents.WARDEN_ROAR, 6.0F, 0.6F);
        sound(level, at, 0, 6, 0, SoundEvents.LIGHTNING_BOLT_THUNDER, 6.0F, 0.55F);
    }

    // ---------------------------------------------------------------- qui, ou, quand

    private static void plan(ServerLevel level, BlockPos at, ArenaTheme theme, List<? extends ServerPlayer> crowd, List<ServerPlayer> targets,
                             float rage, long now) {
        RandomSource random = level.random;
        ServerPlayer target = targets.get(random.nextInt(targets.size()));
        switch (theme) {
            case FOURNAISE -> {
                if (now >= nextMain) {
                    nextMain = now + (long) Mth.lerp(rage, 105.0F, 58.0F);
                    int n = 1 + (rage > 0.34F ? 1 : 0) + (rage > 0.67F ? 1 : 0);
                    for (int i = 0; i < n; i++) {
                        bomb(level, at, crowd, target, i == 0 ? 0.0 : 6.0 + random.nextDouble() * 9.0, now);
                    }
                }
                if (now >= nextPit) {
                    nextPit = now + (long) Mth.lerp(rage, 170.0F, 85.0F);
                    geyser(level, at, crowd, random.nextInt(ArenaPaths.PITS.length), now, 0);
                }
            }
            case VIDE -> {
                if (now >= nextMain) {
                    nextMain = now + (long) Mth.lerp(rage, 165.0F, 100.0F);
                    hole(level, at, crowd, target, 3.5 + random.nextDouble() * 4.0, now);
                    if (rage > 0.55F) {
                        hole(level, at, crowd, targets.get(random.nextInt(targets.size())), 9.0 + random.nextDouble() * 6.0, now);
                    }
                }
            }
            case FORGE -> {
                // le ciel et le sol frappent ensemble : client/arena/Foundry leve son marteau a la meme heure
                if (now % ArenaTheme.BLOW == ArenaTheme.BLOW - ArenaPaths.LINE_WARN) {
                    int n = 3 + (int) (2.99F * rage);
                    double first = Math.atan2(target.getZ() - at.getZ() - 0.5, target.getX() - at.getX() - 0.5);
                    for (int i = 0; i < n; i++) {
                        line(level, at, crowd, first + Math.PI * 2.0 * i / n + (i == 0 ? 0.0 : (random.nextDouble() - 0.5) * 0.7), now);
                    }
                    int pit = random.nextInt(ArenaPaths.PITS.length);
                    geyser(level, at, crowd, pit, now, 0);
                    geyser(level, at, crowd, (pit + 3 + random.nextInt(3)) % ArenaPaths.PITS.length, now, 8);
                }
            }
            case DESERT -> devils(level, at, targets, rage, now);
        }
    }

    /** Une bombe au pied d'un joueur (ou pas loin) ; sous un plafond, c'est le sol qui creve. */
    private static void bomb(ServerLevel level, BlockPos at, List<? extends ServerPlayer> crowd, ServerPlayer target, double spread, long now) {
        double[] spot = near(level, at, target, spread);
        if (spot == null) {
            return;
        }
        boolean open = level.canSeeSky(BlockPos.containing(at.getX() + 0.5 + spot[0], at.getY() + spot[1] + 1.0, at.getZ() + 0.5 + spot[2]));
        open(crowd, at, ArenaPaths.BOMB, spot[0], spot[1], spot[2], ArenaPaths.BOMB_REACH, level.random.nextDouble() * Math.PI * 2.0,
                open ? 0.0 : 1.0, now, ArenaPaths.BOMB_WARN);
        sound(level, at, spot[0], spot[1], spot[2], SoundEvents.LAVA_POP, 2.2F, 0.5F);
        sound(level, at, spot[0], spot[1] + 8, spot[2], SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.6F, 0.5F);
    }

    private static void geyser(ServerLevel level, BlockPos at, List<? extends ServerPlayer> crowd, int pit, long now, int late) {
        int[] p = ArenaPaths.PITS[pit];
        open(crowd, at, ArenaPaths.GEYSER, p[0], -1.0, p[1], ArenaPaths.GEYSER_REACH, 0.0, 0.0, now, ArenaPaths.GEYSER_WARN + late);
        sound(level, at, p[0], 0, p[1], SoundEvents.LAVA_AMBIENT, 3.0F, 0.5F);
    }

    private static void hole(ServerLevel level, BlockPos at, List<? extends ServerPlayer> crowd, ServerPlayer target, double spread, long now) {
        double[] spot = near(level, at, target, spread);
        if (spot == null) {
            return;
        }
        // qui vole au-dessus de l'arene en trouve un a sa hauteur : l'air n'est pas un abri
        double high = Math.max(2.6, target.getY() - at.getY() - spot[1] - 1.0);
        if (high < 9.0) {
            high = 2.6;
        }
        open(crowd, at, ArenaPaths.HOLE, spot[0], spot[1] + high, spot[2], ArenaPaths.HOLE_REACH, 0.0, high, now, ArenaPaths.HOLE_LAST);
        sound(level, at, spot[0], spot[1] + high, spot[2], SoundEvents.WARDEN_SONIC_CHARGE, 2.4F, 0.55F);
    }

    /** Du centre vers les gradins, jusqu'au premier rocher. */
    private static void line(ServerLevel level, BlockPos at, List<? extends ServerPlayer> crowd, double angle, long now) {
        double length = 0.0;
        for (double d = 2.0; d <= 31.0; d += 1.0) {
            double g = ground(level, at, Math.cos(angle) * d, Math.sin(angle) * d);
            if (Double.isNaN(g) || Math.abs(g) > 0.6) {
                break;
            }
            length = d;
        }
        if (length < 7.0) {
            return;
        }
        open(crowd, at, ArenaPaths.LINE, 0.0, 0.0, 0.0, ArenaPaths.LINE_REACH, angle, length, now, ArenaPaths.LINE_WARN);
        sound(level, at, Math.cos(angle) * length * 0.5, 0, Math.sin(angle) * length * 0.5, SoundEvents.SOUL_ESCAPE.value(), 3.0F, 0.6F);
    }

    /** Les diables de sable n'attendent pas : on les voit courir. Qui les touche s'envole. */
    private static void devils(ServerLevel level, BlockPos at, List<ServerPlayer> targets, float rage, long now) {
        double[] spot = new double[2];
        for (int i = 0; i < ArenaPaths.devils(rage); i++) {
            ArenaPaths.devil(i, now / 20.0, spot);
            if (now % 40 == 0) {
                sound(level, at, spot[0], 2, spot[1], SoundEvents.BREEZE_WHIRL, 1.4F, 0.6F);
            }
            for (ServerPlayer player : targets) {
                double dx = player.getX() - at.getX() - 0.5 - spot[0];
                double dz = player.getZ() - at.getZ() - 0.5 - spot[1];
                double up = player.getY() - at.getY();
                if (dx * dx + dz * dz > ArenaPaths.DEVIL_REACH * ArenaPaths.DEVIL_REACH || up < -2.0 || up > ArenaPaths.DEVIL_HIGH
                        || RESTED.getOrDefault(player.getUUID(), 0L) > now) {
                    continue;
                }
                RESTED.put(player.getUUID(), now + 40L);
                StormRules.blow(player, level.damageSources().magic(), DEVIL);
                double d = Math.max(0.2, Math.hypot(dx, dz));
                // il tourne : il jette de cote autant qu'il ecarte
                push(player, (dx - dz) / d * 0.55, 0.95, (dz + dx) / d * 0.55);
                sound(level, at, spot[0], 1, spot[1], SoundEvents.WIND_CHARGE_BURST.value(), 1.6F, 0.7F);
            }
        }
    }

    /** Un danger s'ouvre : on le retient, on l'annonce a tous ceux qui peuvent le voir. */
    private static void open(List<? extends ServerPlayer> crowd, BlockPos at, int kind, double x, double y, double z, double size, double angle,
                             double length, long now, int warn) {
        LIVE.add(new Threat(kind, x, y, z, angle, length, now + warn));
        ArenaFxPayload payload = new ArenaFxPayload(kind, (float) x, (float) y, (float) z, (float) size, (float) angle, (float) length, now, now + warn);
        for (ServerPlayer player : crowd) {
            if (away(player, at) < 260.0) {
                PacketDistributor.sendToPlayer(player, payload);
            }
        }
    }

    /** L'entree en scene du boss : une onde de sa couleur, une colonne qui monte ; elle se voit du village. */
    static void arrival(ServerLevel level, BlockPos at, Vec3 where) {
        long now = level.getGameTime();
        ArenaFxPayload payload = new ArenaFxPayload(ArenaPaths.ARRIVAL, (float) (where.x - at.getX() - 0.5), (float) (where.y - at.getY()),
                (float) (where.z - at.getZ() - 0.5), 1.0F, 0.0F, 0.0F, now, now + 1);
        for (ServerPlayer player : level.players()) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    /** Pour les prises d'images et l'essai (/arcencium finale danger) : le danger du theme, autour d'un point. */
    public static void show(ServerLevel level, double[] around) {
        GameState state = GameState.get(level);
        BlockPos at = state.finale();
        long now = level.getGameTime();
        List<ServerPlayer> crowd = level.players();
        switch (ArenaTheme.of(state.finaleBoss())) {
            case FOURNAISE -> {
                for (int i = 0; i < 3; i++) {
                    double a = i * 2.1 + 0.4;
                    double x = around[0] + (i == 0 ? 0 : 7.5 * Math.cos(a));
                    double z = around[1] + (i == 0 ? 0 : 7.5 * Math.sin(a));
                    double g = ground(level, at, x, z);
                    if (!Double.isNaN(g)) {
                        open(crowd, at, ArenaPaths.BOMB, x, g, z, ArenaPaths.BOMB_REACH, a, 0.0, now, ArenaPaths.BOMB_WARN + 6 * i);
                    }
                }
                for (int i = 0; i < ArenaPaths.PITS.length; i++) {
                    geyser(level, at, crowd, i, now, 0);
                }
            }
            case VIDE -> {
                for (int i = 0; i < 2; i++) {
                    double x = around[0] + 11.0 * i - 5.0;
                    double z = around[1] - 3.0 * i;
                    double g = ground(level, at, x, z);
                    if (!Double.isNaN(g)) {
                        open(crowd, at, ArenaPaths.HOLE, x, g + 2.6, z, ArenaPaths.HOLE_REACH, 0.0, 2.6, now, ArenaPaths.HOLE_LAST);
                    }
                }
            }
            case FORGE -> {
                for (int i = 0; i < 6; i++) {
                    line(level, at, crowd, 0.2 + Math.PI * 2.0 * i / 6.0, now);
                }
            }
            case DESERT -> {
            }
        }
    }

    // ---------------------------------------------------------------- les coups

    private static void land(ServerLevel level, BlockPos at, ArenaTheme theme, List<? extends ServerPlayer> crowd, long now) {
        for (Iterator<Threat> it = LIVE.iterator(); it.hasNext(); ) {
            Threat t = it.next();
            if (now < t.hit) {
                continue;
            }
            boolean first = !t.landed;
            t.landed = true;
            if (first) {
                noise(level, at, t);
            }
            boolean still = t.kind == ArenaPaths.GEYSER && now < t.hit + ArenaPaths.GEYSER_LAST;
            if (first || still && now % 5 == 0) {
                for (ServerPlayer player : targets(crowd, at)) {
                    if (!t.struck.contains(player.getUUID()) && touches(t, player, at)) {
                        t.struck.add(player.getUUID());
                        strike(level, at, theme, t, player);
                    }
                }
            }
            if (!still) {
                it.remove();
            }
        }
    }

    /** Ce que montre le sol est ce qui touche : la meme place, la meme taille (client/arena/Strikes). */
    private static boolean touches(Threat t, ServerPlayer player, BlockPos at) {
        double x = player.getX() - at.getX() - 0.5;
        double y = player.getY() - at.getY();
        double z = player.getZ() - at.getZ() - 0.5;
        return touches(t.kind, t.x, t.y, t.z, t.angle, t.length, x, y, z);
    }

    /** Les pieds d'un joueur en (x, y, z) sont-ils touches par ce danger ? */
    static boolean touches(int kind, double tx, double ty, double tz, double angle, double length, double x, double y, double z) {
        double dx = x - tx;
        double dz = z - tz;
        double flat = Math.sqrt(dx * dx + dz * dz);
        return switch (kind) {
            case ArenaPaths.BOMB -> flat <= ArenaPaths.BOMB_REACH && y > ty - 2.0 && y < ty + 3.5;
            case ArenaPaths.GEYSER -> flat <= ArenaPaths.GEYSER_REACH && y > ty - 3.0 && y < ty + 14.0;
            case ArenaPaths.HOLE -> {
                double dy = y + 0.9 - ty;
                yield Math.sqrt(flat * flat + dy * dy) <= ArenaPaths.HOLE_REACH;
            }
            case ArenaPaths.LINE -> {
                double along = dx * Math.cos(angle) + dz * Math.sin(angle);
                double side = Math.abs(dz * Math.cos(angle) - dx * Math.sin(angle));
                yield along >= 0.0 && along <= length + 0.5 && side <= ArenaPaths.LINE_REACH && y > ty - 1.5 && y < ty + 3.0;
            }
            default -> false;
        };
    }

    private static void strike(ServerLevel level, BlockPos at, ArenaTheme theme, Threat t, ServerPlayer player) {
        float share = switch (t.kind) {
            case ArenaPaths.BOMB -> BOMB;
            case ArenaPaths.GEYSER -> GEYSER;
            case ArenaPaths.HOLE -> HOLE;
            default -> LINE;
        };
        StormRules.blow(player, level.damageSources().magic(), share);
        double dx = player.getX() - at.getX() - 0.5 - t.x;
        double dz = player.getZ() - at.getZ() - 0.5 - t.z;
        double d = Math.max(0.3, Math.hypot(dx, dz));
        switch (t.kind) {
            case ArenaPaths.BOMB -> push(player, dx / d * 0.55, 0.42, dz / d * 0.55);
            case ArenaPaths.GEYSER -> push(player, dx / d * 0.75, 0.70, dz / d * 0.75);
            case ArenaPaths.HOLE -> push(player, dx / d * 0.95, 0.50, dz / d * 0.95);
            default -> push(player, 0.0, 0.45, 0.0);
        }
        PacketDistributor.sendToPlayer(player, new WeatherPulsePayload(theme.color, 26, 90));
    }

    private static void noise(ServerLevel level, BlockPos at, Threat t) {
        switch (t.kind) {
            case ArenaPaths.BOMB -> {
                sound(level, at, t.x, t.y, t.z, SoundEvents.GENERIC_EXPLODE.value(), 3.2F, 0.62F);
                sound(level, at, t.x, t.y, t.z, SoundEvents.FIRECHARGE_USE, 1.6F, 0.6F);
            }
            case ArenaPaths.GEYSER -> {
                sound(level, at, t.x, t.y, t.z, SoundEvents.BLAZE_SHOOT, 3.0F, 0.45F);
                sound(level, at, t.x, t.y, t.z, SoundEvents.GENERIC_EXPLODE.value(), 2.0F, 0.5F);
            }
            case ArenaPaths.HOLE -> sound(level, at, t.x, t.y, t.z, SoundEvents.WARDEN_SONIC_BOOM, 3.0F, 0.75F);
            case ArenaPaths.LINE -> {
                double mid = t.length * 0.5;
                sound(level, at, Math.cos(t.angle) * mid, 0, Math.sin(t.angle) * mid, SoundEvents.FIRECHARGE_USE, 2.4F, 0.5F);
                sound(level, at, Math.cos(t.angle) * mid, 0, Math.sin(t.angle) * mid, SoundEvents.MACE_SMASH_GROUND_HEAVY, 1.6F, 0.6F);
            }
            default -> {
            }
        }
    }

    // ---------------------------------------------------------------- l'outillage

    private static double away(ServerPlayer player, BlockPos at) {
        return Math.hypot(player.getX() - at.getX() - 0.5, player.getZ() - at.getZ() - 0.5);
    }

    private static void push(ServerPlayer player, double x, double y, double z) {
        Vec3 now = player.getDeltaMovement();
        player.setDeltaMovement(now.x * 0.3 + x, y, now.z * 0.3 + z);
        player.hurtMarked = true;
    }

    private static void sound(ServerLevel level, BlockPos at, double x, double y, double z, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.getX() + 0.5 + x, at.getY() + y, at.getZ() + 0.5 + z, Holder.direct(sound), SoundSource.HOSTILE, volume,
                pitch * (0.94F + 0.12F * level.random.nextFloat()));
    }

    /** Un point du sol a cette distance d'un joueur, sur du plat ; null si l'on n'en trouve pas. */
    private static double[] near(ServerLevel level, BlockPos at, ServerPlayer target, double spread) {
        RandomSource random = level.random;
        double px = target.getX() - at.getX() - 0.5;
        double pz = target.getZ() - at.getZ() - 0.5;
        for (int i = 0; i < 9; i++) {
            double a = random.nextDouble() * Math.PI * 2.0;
            double d = spread + (i < 3 ? 0.0 : i * 0.7);
            double x = px + Math.cos(a) * d;
            double z = pz + Math.sin(a) * d;
            double g = ground(level, at, x, z);
            if (!Double.isNaN(g)) {
                return new double[]{x, g, z};
            }
        }
        return null;
    }

    /** La hauteur du sol en ce point, le sol de l'arene pour zero ; NaN : un rocher, un trou, de la lave. */
    static double ground(ServerLevel level, BlockPos at, double x, double z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(Mth.floor(at.getX() + 0.5 + x), at.getY() + 3, Mth.floor(at.getZ() + 0.5 + z));
        if (!level.isLoaded(pos) || level.getBlockState(pos).blocksMotion()) {
            return Double.NaN;
        }
        for (int y = at.getY() + 2; y >= at.getY() - 3; y--) {
            BlockState found = level.getBlockState(pos.setY(y));
            if (!found.getFluidState().isEmpty()) {
                return Double.NaN;
            }
            if (found.blocksMotion()) {
                return y + 1 - at.getY();
            }
        }
        return Double.NaN;
    }
}
