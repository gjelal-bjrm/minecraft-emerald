package com.emerald.weather;

import com.emerald.game.GameState;
import com.emerald.game.WorldSetup;
import com.emerald.main.EmeraldWeaponsMod;
import com.emerald.mine.RiftRooms;
import com.emerald.network.RiftSightPayload;
import com.emerald.network.RiftSyncPayload;
import com.emerald.network.WeatherFxPayload;
import com.emerald.particles.ModParticles;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * LES FAILLES DE LA DECHIRURE (cahier §134) : « des petites failles qui apparaissaient en bas, qu'on pouvait prendre, qui
 * pouvaient nous amener dans des endroits utiles, ou nous teleporter dans des endroits dangereux [...] j'en ai pas vu beaucoup
 * [...] et que certaines nous fassent apparaitre en haut, puis on retombe, etant donne que la gravite est reduite [...]
 * certaines seulement, pour pas que ca soit derangeant » (le joueur, 24 dec.).
 *
 * Il y en avait trois au plus, au hasard jusqu'a trente-cinq blocs, larges de soixante centimetres, et toutes menaient pres d'un
 * sanctuaire. Il y en a desormais jusqu'a cinq autour de chacun, la premiere devant ses yeux, de trois sortes qu'on reconnait a
 * leur couleur et a ce qu'on voit au travers :
 *
 *   - VERTE, un lieu utile : devant un sanctuaire a prendre, au village, ou une geode et son coffre (RiftRooms) ;
 *   - ROUGE, un lieu dangereux : un repaire garde et son meilleur coffre, ou la cour d'un sanctuaire, garnison comprise ;
 *   - BLEUE, le ciel : lance a pres de cent blocs, on redescend doucement, des eclats d'Arcencium a cueillir en vol.
 *
 * ON VOIT AU TRAVERS OU ELLE MENE, et c'est le vrai lieu : il est choisi, charge ou creuse pendant que l'air se fend, et photographie
 * en blocs (RiftSight) avant que le trou s'ouvre. On arrive exactement la ou l'on regardait.
 *
 * UNE FAILLE DE RETOUR s'ouvre toujours a l'arrivee, et ramene exactement d'ou l'on vient : personne n'est puni d'etre entre.
 * Celle d'un endroit dangereux ne s'ouvre qu'une fois ses gardes morts, ou apres vingt-cinq secondes.
 */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID)
public final class Rifts {

    /** La sorte d'une faille ; son rang voyage jusqu'au client (client/RiftClient). */
    public enum Kind {
        USEFUL("useful", 0x8CFFB0),
        DEN("den", 0xFF6A58),
        SKY("sky", 0x8CDCFF),
        BACK("back", 0xE2C4FF);

        public final String id;
        public final int color;

        Kind(String id, int color) {
            this.id = id;
            this.color = color;
        }

        Component hint() {
            return Component.translatable("game.emeraldweapons.rift." + this.id).withStyle(style -> style.withColor(this.color));
        }
    }

    /** Ce qu'il y a de l'autre cote. */
    public enum Place {
        SANCTUARY, VILLAGE, GEODE, COURT, DEN, SKY, RETURN
    }

    private record Exit(Place place, Vec3 at, float yaw) {
    }

    private static final class Rift {
        final int id;
        Kind kind;
        /** Son pied. */
        final Vec3 at;
        /** Vers ou regarde qui l'a devant lui quand elle s'ouvre : cette direction devient celle de l'arrivee. */
        final float face;
        int life;
        int age;
        /** Depuis quel age le trou est ouvert ; -1 : l'air est fendu, rien de plus. */
        int since = -1;
        /** L'autre cote est choisi, charge, creuse ; et depuis quel age. */
        boolean ready;
        int readyAt;
        @Nullable
        Exit exit;
        @Nullable
        RiftRooms.Room room;
        /** Ce qu'on voit au travers, et ceux a qui on l'a envoye. */
        @Nullable
        RiftSightPayload sight;
        final Set<UUID> told = new HashSet<>();
        /** Encore fermee : la faille de retour d'un endroit dangereux. */
        int locked;
        List<UUID> guards = List.of();
        /** Une faille de retour sous terre dure tant que quelqu'un est la. */
        boolean faithful;
        /** Au jour, elle peut donner sur le ciel ; dans une grotte, non. */
        boolean outside = true;
        /** Le dernier passage, et par qui : ce qui le poursuivait peut suivre. */
        long crossed = Long.MIN_VALUE;
        @Nullable
        UUID by;

        Rift(int id, Kind kind, Vec3 at, float face, int life) {
            this.id = id;
            this.kind = kind;
            this.at = at;
            this.face = face;
            this.life = life;
        }

        boolean open() {
            return this.since >= 0 && this.age - this.since >= OPENING && this.life - this.age > CLOSING;
        }
    }

    private static final class Flight {
        final List<UUID> gifts = new ArrayList<>();
        int age;
    }

    /** Combien de failles autour d'un joueur, et a quelle distance on les compte. */
    private static final int AROUND = 5;
    private static final double NEAR = 60.0;
    private static final double APART = 9.0;
    private static final int LIFE = 1100;
    /** L'air se fend, puis le trou s'ouvre, puis il se referme : le client l'anime, et l'on n'y passe pas. */
    private static final int CRACKING = 14;
    private static final int OPENING = 8;
    private static final int CLOSING = 14;
    /** Passe une faille, elle reste ouverte le temps que les amis suivent. */
    private static final int AFTER = 120;
    /** Un endroit dangereux : le retour s'ouvre au pire apres cela. */
    private static final int HOLD = 500;
    private static final int RETURN_LIFE = 700;
    /** Le vol : on apparait a cette hauteur, lance vers le haut ; vingt-sept blocs de plus, puis la descente. */
    private static final int SKY_HEIGHT = 62;
    private static final double SKY_THROW = 2.4;

    private static final String TAG_ROOM = "ArcenciumRiftRoom";
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    private static final List<Rift> RIFTS = new ArrayList<>();
    private static final Map<UUID, Long> NEXT = new HashMap<>();
    private static final Map<UUID, Integer> SEEN = new HashMap<>();
    private static final Map<UUID, Vec3> LAST = new HashMap<>();
    private static final Map<UUID, Long> REST = new HashMap<>();
    private static final Map<UUID, Long> QUIET = new HashMap<>();
    private static final Map<UUID, Flight> FLIGHTS = new HashMap<>();
    /** Ceux qui viennent d'arriver tout contre une faille : elle ne les reprend qu'une fois qu'ils s'en sont eloignes. */
    private static final Set<UUID> CLOSE = new HashSet<>();
    private static final ArrayDeque<Kind> BAG = new ArrayDeque<>();
    /** Une salle se creuse par tique, pas deux. */
    private static boolean digging;
    private static int ids;
    private static boolean dirty;
    /** Les plus longs, en millisecondes : creuser une salle, photographier un lieu. */
    private static double digMs;
    private static double sightMs;

    private Rifts() {
    }

    // ================================================================ la vie des failles

    static void begin(ServerLevel level) {
        NEXT.clear();
        SEEN.clear();
        BAG.clear();
    }

    /** La tempete finie, elles se referment ; pas les failles de retour : quelqu'un est peut-etre encore de l'autre cote. */
    static void end(ServerLevel level) {
        for (Rift rift : RIFTS) {
            if (rift.kind != Kind.BACK) {
                rift.life = Math.min(rift.life, rift.age + CLOSING);
            }
        }
        sync(level);
    }

    static void clearAll() {
        RIFTS.clear();
        NEXT.clear();
        SEEN.clear();
        LAST.clear();
        REST.clear();
        QUIET.clear();
        FLIGHTS.clear();
        CLOSE.clear();
        BAG.clear();
    }

    /** Chaque tique du monde, tempete ou non : un vol commence se finit, une faille de retour reste. */
    static void tick(ServerLevel level) {
        if (WeatherManager.current() == Weather.DECHIRURE && WeatherManager.remainingTicks() > 200) {
            sprout(level);
        }
        if (!FLIGHTS.isEmpty()) {
            fly(level);
        }
        if (RIFTS.isEmpty()) {
            LAST.clear();
            if (dirty) {
                sync(level);
            }
            return;
        }
        digging = false;
        for (Rift rift : new ArrayList<>(RIFTS)) {
            rift.age++;
            if (rift.faithful && rift.life - rift.age < 200 && someone(level, rift.at, 26.0)) {
                rift.life = rift.age + 200;
            }
            if (rift.age >= rift.life) {
                RIFTS.remove(rift);
                dirty = true;
                if (rift.room != null && rift.crossed == Long.MIN_VALUE && !someone(level, Vec3.atCenterOf(rift.room.arrival()), 16.0)) {
                    RiftRooms.refill(level, rift.room);
                }
                continue;
            }
            if (rift.locked > 0) {
                guard(level, rift);
            }
            ripen(level, rift);
            show(level, rift);
            breathe(level, rift);
        }
        for (ServerPlayer player : new ArrayList<>(level.players())) {
            touch(level, player);
        }
        follow(level);
        if (dirty || level.getGameTime() % 20 == 0) {
            sync(level);
        }
    }

    private static boolean someone(ServerLevel level, Vec3 at, double reach) {
        for (ServerPlayer player : level.players()) {
            if (player.isAlive() && player.distanceToSqr(at) < reach * reach) {
                return true;
            }
        }
        return false;
    }

    /** De nouvelles failles autour de chacun : la premiere dans les secondes qui suivent, et devant lui. */
    private static void sprout(ServerLevel level) {
        for (ServerPlayer player : level.players()) {
            if (!player.isSpectator() && player.isAlive() && !FLIGHTS.containsKey(player.getUUID())) {
                sprout(level, player, level.getGameTime());
            }
        }
    }

    private static void sprout(ServerLevel level, ServerPlayer player, long now) {
        long next = NEXT.computeIfAbsent(player.getUUID(), k -> now + 50);
        if (now < next) {
            return;
        }
        int near = 0;
        for (Rift rift : RIFTS) {
            near += rift.kind != Kind.BACK && rift.at.distanceTo(player.position()) < NEAR ? 1 : 0;
        }
        if (near >= AROUND) {
            NEXT.put(player.getUUID(), now + 40);
            return;
        }
        int seen = SEEN.getOrDefault(player.getUUID(), 0);
        BlockPos spot = spot(level, player, seen < 2);
        if (spot == null) {
            NEXT.put(player.getUUID(), now + 15);
            return;
        }
        boolean outside = outside(level, player);
        // la premiere est utile, la deuxieme donne le ciel : on decouvre les deux sans risque. Au fond d'une mine, pas de ciel :
        // on n'en arrache personne
        Kind kind = seen == 0 ? Kind.USEFUL : seen == 1 ? Kind.SKY : draw(level.random);
        open(level, kind == Kind.SKY && !outside ? Kind.USEFUL : kind, Vec3.atBottomCenterOf(spot), player, null).outside = outside;
        SEEN.put(player.getUUID(), seen + 1);
        NEXT.put(player.getUUID(), now + (near < 2 ? 30 : 55 + level.random.nextInt(50)));
    }

    /** Un sac de neuf qu'on vide avant de le remplir : quatre utiles, trois ciels, deux dangers, jamais de longue serie. */
    private static Kind draw(RandomSource random) {
        if (BAG.isEmpty()) {
            List<Kind> nine = new ArrayList<>(List.of(Kind.USEFUL, Kind.USEFUL, Kind.USEFUL, Kind.USEFUL,
                    Kind.SKY, Kind.SKY, Kind.SKY, Kind.DEN, Kind.DEN));
            Collections.shuffle(nine, new java.util.Random(random.nextLong()));
            BAG.addAll(nine);
        }
        return BAG.poll();
    }

    /** Une place pour une faille : au jour, ou dans la grotte ou le joueur se trouve. */
    @Nullable
    private static BlockPos spot(ServerLevel level, ServerPlayer player, boolean ahead) {
        RandomSource random = level.random;
        boolean outside = outside(level, player);
        for (int attempt = 0; attempt < 14; attempt++) {
            double angle = ahead ? Math.toRadians(player.getYRot() + 90.0 + (random.nextDouble() - 0.5) * 84.0)
                    : random.nextDouble() * Math.PI * 2;
            double far = !outside ? 5.0 + random.nextDouble() * 13.0 : ahead ? 11.0 + random.nextDouble() * 8.0 : 11.0 + random.nextDouble() * 27.0;
            int x = Mth.floor(player.getX() + Math.cos(angle) * far);
            int z = Mth.floor(player.getZ() + Math.sin(angle) * far);
            if (!level.hasChunk(x >> 4, z >> 4)) {
                continue;
            }
            BlockPos feet = null;
            if (outside) {
                BlockPos at = new BlockPos(x, WorldSetup.surfaceY(level, x, z), z);
                if (Math.abs(at.getY() - player.getY()) <= 16 && roomy(level, at, 4)) {
                    feet = at;
                }
            } else {
                for (int dy = 5; dy >= -7 && feet == null; dy--) {
                    BlockPos at = new BlockPos(x, player.getBlockY() + dy, z);
                    if (roomy(level, at, 3)) {
                        feet = at;
                    }
                }
            }
            if (feet != null && free(level, feet)) {
                return feet;
            }
        }
        return null;
    }

    private static boolean outside(ServerLevel level, ServerPlayer player) {
        return player.getY() >= WorldSetup.surfaceY(level, player.getBlockX(), player.getBlockZ()) - 9;
    }

    /** Un sol ferme et sec, et de l'air au-dessus. */
    private static boolean roomy(ServerLevel level, BlockPos feet, int tall) {
        if (!level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP)) {
            return false;
        }
        for (int i = 0; i < tall; i++) {
            BlockPos pos = feet.above(i);
            if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() || !level.getFluidState(pos).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /** Ni sur quelqu'un, ni contre une autre, ni au coeur du village, d'un sanctuaire ou de l'arene. */
    private static boolean free(ServerLevel level, BlockPos feet) {
        Vec3 at = Vec3.atBottomCenterOf(feet);
        for (Rift rift : RIFTS) {
            if (rift.at.distanceToSqr(at) < APART * APART) {
                return false;
            }
        }
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(at) < 5.0 * 5.0) {
                return false;
            }
        }
        GameState state = GameState.get(level);
        if (close(state.village(), feet, 14) || close(state.workshop(), feet, 14) || close(state.finale(), feet, 60)) {
            return false;
        }
        for (BlockPos anchor : state.anchors()) {
            if (close(anchor, feet, 22)) {
                return false;
            }
        }
        return true;
    }

    private static boolean close(@Nullable BlockPos a, BlockPos b, int radius) {
        return a != null && !a.equals(BlockPos.ZERO) && flat(a, b.getX(), b.getZ()) < radius;
    }

    private static double flat(BlockPos a, double x, double z) {
        return Math.hypot(a.getX() + 0.5 - x, a.getZ() + 0.5 - z);
    }

    private static Rift open(ServerLevel level, Kind kind, Vec3 at, @Nullable ServerPlayer near, @Nullable Place forced) {
        float face = near == null ? 0.0F : (float) Math.toDegrees(Math.atan2(near.getX() - at.x, at.z - near.getZ()));
        Rift rift = new Rift(++ids, kind, at, face, LIFE + level.random.nextInt(300));
        if (kind == Kind.USEFUL || kind == Kind.DEN) {
            wish(level, rift, near == null ? at : near.position(), forced);
        }
        RIFTS.add(rift);
        dirty = true;
        // l'air se fend
        level.playSound(null, at.x, at.y + 2.0, at.z, SoundEvents.GLASS_HIT, SoundSource.WEATHER, 2.0F, 0.4F);
        return rift;
    }

    // ================================================================ ou elles menent

    /**
     * Le choix se fait a l'ouverture : un sanctuaire a mille blocs demande des chunks, qu'on charge pendant que l'air se fend.
     * Pris a l'entree, ce chargement figeait le jeu.
     */
    private static void wish(ServerLevel level, Rift rift, Vec3 from, @Nullable Place forced) {
        RandomSource random = level.random;
        GameState state = GameState.get(level);
        List<BlockPos> free = new ArrayList<>();
        for (BlockPos anchor : state.anchors()) {
            if (!state.isActivated(anchor) && flat(anchor, from.x, from.z) > 210.0) {
                free.add(anchor);
            }
        }
        BlockPos anchor = free.isEmpty() ? null : free.get(random.nextInt(free.size()));
        boolean village = !state.village().equals(BlockPos.ZERO) && (forced != null || flat(state.village(), from.x, from.z) > 220.0);
        int roll = random.nextInt(100);
        Place place = forced != null ? forced
                : rift.kind == Kind.DEN ? (roll < 28 ? Place.COURT : Place.DEN)
                : roll < 38 ? Place.SANCTUARY : roll >= 86 ? Place.VILLAGE : Place.GEODE;
        if ((place == Place.SANCTUARY || place == Place.COURT) && anchor != null) {
            Direction side = Direction.Plane.HORIZONTAL.getRandomDirection(random);
            // le mur est a quatre-vingt-seize blocs du centre : devant la porte, ou au milieu de la cour
            BlockPos at = anchor.relative(side, place == Place.COURT ? 52 : 115);
            rift.exit = new Exit(place, Vec3.atBottomCenterOf(at), side.getOpposite().toYRot());
        } else if (place == Place.VILLAGE && village) {
            rift.exit = new Exit(place, Vec3.atBottomCenterOf(state.village().offset(6, 0, 6)), 135.0F);
        }
        if (rift.exit != null) {
            warm(level, BlockPos.containing(rift.exit.at()));
        }
    }

    private static void warm(ServerLevel level, BlockPos at) {
        level.getChunkSource().addRegionTicket(TicketType.PORTAL, new ChunkPos(at), 4, at);
    }

    /** L'air est fendu ; le trou s'ouvre quand l'autre cote est pret. */
    private static void ripen(ServerLevel level, Rift rift) {
        if (rift.since >= 0 || rift.age < 4) {
            return;
        }
        if (!rift.ready) {
            if (rift.kind != Kind.SKY && rift.kind != Kind.BACK && !prepare(level, rift)) {
                if (rift.age > 400) {
                    rift.life = Math.min(rift.life, rift.age + CLOSING);
                }
                return;
            }
            rift.ready = true;
            rift.readyAt = rift.age;
        }
        // la lumiere d'une salle toute neuve met quelques tiques a s'installer : on la photographie apres
        if (rift.locked > 0 || rift.age < CRACKING || rift.age < rift.readyAt + (rift.room == null ? 2 : 10)) {
            return;
        }
        rift.since = rift.age;
        if (rift.kind != Kind.BACK) {
            rift.life = Math.max(rift.life, rift.age + LIFE);
        }
        dirty = true;
        // du verre qui cede, grave et long
        level.playSound(null, rift.at.x, rift.at.y + 2.0, rift.at.z, SoundEvents.GLASS_BREAK, SoundSource.WEATHER, 1.8F, 0.45F);
        level.playSound(null, rift.at.x, rift.at.y + 2.0, rift.at.z, SoundEvents.TRIDENT_THUNDER.value(), SoundSource.WEATHER, 0.35F, 1.7F);
    }

    /**
     * Le lieu precis, avant que le trou s'ouvre : un sol ferme pres du point choisi une fois le pays charge, ou une salle creusee dans
     * la roche d'ici. Faux : pas encore.
     */
    private static boolean prepare(ServerLevel level, Rift rift) {
        if (rift.exit != null) {
            if (!RiftSight.ready(level, rift.exit.at(), rift.exit.yaw())) {
                return false;
            }
            BlockPos ground = WorldSetup.findOpenGround(level, BlockPos.containing(rift.exit.at()), 14);
            if (level.getFluidState(ground).isEmpty() && level.getFluidState(ground.below()).isEmpty()) {
                rift.exit = new Exit(rift.exit.place(), Vec3.atBottomCenterOf(ground), rift.exit.yaw());
                return true;
            }
            rift.exit = null;                               // un lac devant la porte : une salle sous nos pieds fera l'affaire
        }
        if (digging) {
            return false;                                   // une salle par tique
        }
        digging = true;
        BlockPos here = BlockPos.containing(rift.at);
        boolean den = rift.kind == Kind.DEN;
        long began = System.nanoTime();
        RiftRooms.Room room = den ? RiftRooms.den(level, here) : RiftRooms.geode(level, here);
        digMs = Math.max(digMs, (System.nanoTime() - began) / 1.0e6);
        if (room == null) {
            // pas assez de roche pleine par ici : elle donnera sur le ciel, ou se refermera
            if (!rift.outside) {
                rift.life = Math.min(rift.life, rift.age + CLOSING);
                return false;
            }
            rift.kind = Kind.SKY;
            dirty = true;
            return true;
        }
        rift.room = room;
        rift.exit = new Exit(den ? Place.DEN : Place.GEODE, Vec3.atBottomCenterOf(room.arrival()), room.facing().toYRot());
        return true;
    }

    /** Ce qu'on voit au travers : pris une fois, envoye a qui s'approche. */
    private static void show(ServerLevel level, Rift rift) {
        if (rift.exit == null || !rift.ready || rift.age < rift.readyAt + (rift.room == null ? 1 : 9)) {
            return;
        }
        if (rift.sight == null) {
            if (rift.age % 4 != 0 && rift.since >= 0 || !RiftSight.ready(level, rift.exit.at(), rift.exit.yaw())) {
                return;
            }
            long began = System.nanoTime();
            // le retour garde le regard tel quel : on ressort en regardant ou l'on regardait
            rift.sight = RiftSight.take(level, rift.id, rift.exit.at(), rift.exit.yaw(),
                    rift.exit.place() == Place.RETURN ? 0.0F : rift.exit.yaw() - rift.face);
            sightMs = Math.max(sightMs, (System.nanoTime() - began) / 1.0e6);
        }
        if (rift.age % 5 != 0 && rift.told.size() >= level.players().size()) {
            return;
        }
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(rift.at) < 90.0 * 90.0 && rift.told.add(player.getUUID())) {
                PacketDistributor.sendToPlayer(player, rift.sight);
            }
        }
    }

    /** La faille de retour : elle ramene la ou l'on est entre. */
    private static Rift back(ServerLevel level, Vec3 from, Vec3 at, float face, boolean faithful) {
        Rift back = new Rift(++ids, Kind.BACK, at, face, faithful ? 400 : RETURN_LIFE);
        back.faithful = faithful;
        back.exit = new Exit(Place.RETURN, from, face);
        RIFTS.add(back);
        dirty = true;
        return back;
    }

    /** Les gardes d'un repaire : le bestiaire de la Dechirure, sans ce qui ne tient pas dans une salle. */
    private static List<UUID> post(ServerLevel level, RiftRooms.Room room) {
        int tier = WeatherEffects.stormTier(level);
        List<UUID> guards = new ArrayList<>();
        for (BlockPos post : room.posts()) {
            if (guards.size() >= 2 + tier) {
                break;
            }
            EntityType<?> type = null;
            for (int i = 0; i < 8 && type == null; i++) {
                EntityType<?> pick = WeatherEffects.pickStormType(level, tier, Weather.DECHIRURE);
                if (pick != null && pick != EntityType.PHANTOM && pick.getHeight() < 2.9F && pick.getWidth() < 1.8F) {
                    type = pick;
                }
            }
            Entity guard = type == null ? null : type.spawn(level, post, MobSpawnType.EVENT);
            if (guard == null) {
                continue;
            }
            guard.addTag(WeatherEffects.TAG_STORM);
            if (guard instanceof PathfinderMob mob) {
                mob.restrictTo(post, 14);
            }
            guards.add(guard.getUUID());
        }
        LOGGER.info("Faille : repaire ouvert en {}, {} garde(s) de palier {}", room.arrival(), guards.size(), tier);
        return guards;
    }

    /** Un retour encore ferme : vingt-cinq secondes, ou la mort des gardes. */
    private static void guard(ServerLevel level, Rift rift) {
        rift.locked--;
        boolean cleared = false;
        if (!rift.guards.isEmpty() && rift.age % 5 == 0) {
            cleared = rift.guards.stream().noneMatch(id -> level.getEntity(id) instanceof LivingEntity e && e.isAlive());
        }
        if (cleared) {
            rift.locked = 0;
        }
        if (rift.locked > 0) {
            return;
        }
        dirty = true;
        level.playSound(null, rift.at.x, rift.at.y + 2.0, rift.at.z, SoundEvents.BEACON_ACTIVATE, SoundSource.WEATHER, 1.2F, 1.3F);
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(rift.at) < 40.0 * 40.0) {
                tell(level, player, Component.translatable(cleared ? "game.emeraldweapons.rift.cleared" : "game.emeraldweapons.rift.reopened")
                        .withStyle(style -> style.withColor(Kind.BACK.color)), 80);
            }
        }
    }

    // ================================================================ entrer

    private static void touch(ServerLevel level, ServerPlayer player) {
        UUID id = player.getUUID();
        Vec3 now = player.position();
        Vec3 was = LAST.put(id, now);
        if (player.isSpectator() || !player.isAlive() || FLIGHTS.containsKey(id)) {
            return;
        }
        if (was == null || was.distanceToSqr(now) > 64.0) {
            was = now;
        }
        long time = level.getGameTime();
        Rift nearest = null;
        double best = 7.0;
        for (Rift rift : RIFTS) {
            double away = rift.at.distanceTo(now);
            if (away < best) {
                best = away;
                nearest = rift;
            }
        }
        if (nearest == null || best > 1.8) {
            CLOSE.remove(id);
        }
        if (nearest == null) {
            return;
        }
        // le trajet de la tique, pas la seule position : en courant on passerait au travers
        if (time >= REST.getOrDefault(id, 0L) && !CLOSE.contains(id) && nearest.open() && crosses(was, now, nearest.at)) {
            if (player.isPassenger()) {
                tell(level, player, Component.translatable("game.emeraldweapons.rift.afoot").withStyle(ChatFormatting.GRAY), 0);
                return;
            }
            enter(level, player, nearest, was);
            return;
        }
        if (time % 20 == 0 && time >= QUIET.getOrDefault(id, 0L) && (nearest.since >= 0 || nearest.locked > 0)) {
            player.displayClientMessage(nearest.locked > 0
                    ? Component.translatable("game.emeraldweapons.rift.locked", 1 + nearest.locked / 20).withStyle(ChatFormatting.GRAY)
                    : nearest.kind.hint(), true);
        }
    }

    private static boolean crosses(Vec3 a, Vec3 b, Vec3 rift) {
        double dx = b.x - a.x;
        double dz = b.z - a.z;
        double len = dx * dx + dz * dz;
        double t = len < 1.0e-6 ? 1.0 : Mth.clamp(((rift.x - a.x) * dx + (rift.z - a.z) * dz) / len, 0.0, 1.0);
        double x = a.x + dx * t - rift.x;
        double z = a.z + dz * t - rift.z;
        double y = Mth.lerp(t, a.y, b.y) - rift.y;
        return x * x + z * z < 0.95 * 0.95 && y > -1.5 && y < 4.4;
    }

    private static void tell(ServerLevel level, ServerPlayer player, Component line, int quiet) {
        player.displayClientMessage(line, true);
        if (quiet > 0) {
            QUIET.put(player.getUUID(), level.getGameTime() + quiet);
        }
    }

    private static void enter(ServerLevel level, ServerPlayer player, Rift rift, Vec3 from) {
        Exit exit = rift.kind == Kind.SKY ? null : rift.exit;
        if (rift.room != null && rift.crossed == Long.MIN_VALUE) {
            Rift back = back(level, rift.at, Vec3.atBottomCenterOf(rift.room.back()), rift.room.facing().getOpposite().toYRot(), true);
            if (rift.kind == Kind.DEN) {
                back.locked = HOLD;
                back.life = HOLD + 400;
                back.guards = post(level, rift.room);
            }
        }
        rift.crossed = level.getGameTime();
        rift.by = player.getUUID();
        // elle reste ouverte le temps que les autres suivent, puis se referme : pas de va-et-vient
        rift.life = Math.min(rift.life, rift.age + AFTER);
        dirty = true;
        level.playSound(null, player.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.WEATHER, 1.0F, 0.6F);
        level.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.WEATHER, 0.9F, 0.7F);
        if (exit == null) {
            launch(level, player);
            LOGGER.info("Faille : {} lance dans le ciel depuis {}", player.getScoreboardName(), BlockPos.containing(rift.at));
            return;
        }
        travel(level, player, rift, exit, from);
        LOGGER.info("Faille {} : {} de {} a {} ({})", rift.kind, player.getScoreboardName(), BlockPos.containing(rift.at),
                BlockPos.containing(exit.at()), exit.place());
    }

    private static void travel(ServerLevel level, ServerPlayer player, Rift rift, Exit exit, Vec3 from) {
        long now = level.getGameTime();
        Vec3 to = exit.at();
        if (exit.place() == Place.RETURN) {
            // a cote de la faille d'origine, pas dedans
            BlockPos ground = beside(level, BlockPos.containing(to));
            to = Vec3.atBottomCenterOf(ground);
        }
        // on ressort en regardant ce qu'on regardait au travers ; entre de dos, on se retourne vers le lieu
        float aside = Mth.wrapDegrees(player.getYRot() - rift.face);
        boolean straight = exit.place() == Place.RETURN || Math.abs(aside) < 80.0F;
        float yaw = exit.place() == Place.RETURN ? player.getYRot() : straight ? exit.yaw() + aside : exit.yaw();
        shatter(player, rift.kind);
        player.teleportTo(level, to.x, to.y, to.z, Set.of(), yaw, straight ? player.getXRot() : 0.0F);
        player.resetFallDistance();
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 1, false, false, false));
        LAST.put(player.getUUID(), to);
        REST.put(player.getUUID(), now + 50);
        CLOSE.add(player.getUUID());
        level.playSound(null, BlockPos.containing(to), SoundEvents.ENDERMAN_TELEPORT, SoundSource.WEATHER, 1.0F, 1.2F);
        level.sendParticles(ModParticles.FLOAT_DEBRIS.get(), to.x, to.y + 0.2, to.z, 24, 0.9, 0.2, 0.9, 0.0);
        switch (exit.place()) {
            case RETURN -> {
                player.getPersistentData().remove(TAG_ROOM);
                QUIET.put(player.getUUID(), now + 60);
            }
            case GEODE, DEN -> remember(player, rift, to);
            default -> {
                // au grand jour : la faille de retour se leve derriere, trente-cinq secondes
                boolean there = false;
                for (Rift other : RIFTS) {
                    there |= other.kind == Kind.BACK && other.at.distanceToSqr(to) < 100.0;
                }
                if (!there) {
                    Vec3 behind = to.subtract(Vec3.directionFromRotation(0.0F, yaw).scale(4.5));
                    Rift back = back(level, rift.at, Vec3.atBottomCenterOf(WorldSetup.findOpenGround(level, BlockPos.containing(behind), 3)),
                            Mth.wrapDegrees(yaw + 180.0F), false);
                    if (exit.place() == Place.COURT) {
                        back.locked = HOLD;
                        back.life = HOLD + RETURN_LIFE;
                    }
                }
            }
        }
        if (exit.place() != Place.RETURN) {
            tell(level, player, Component.translatable("game.emeraldweapons.rift.at." + exit.place().name().toLowerCase(java.util.Locale.ROOT))
                    .withStyle(style -> style.withColor(rift.kind.color)), 110);
        }
    }

    /** Un sol libre a deux ou trois blocs : on ne revient pas dans la faille, ni dans un mur. */
    private static BlockPos beside(ServerLevel level, BlockPos at) {
        for (int r = 3; r >= 2; r--) {
            for (int i = 0; i < 12; i++) {
                double angle = i / 12.0 * Math.PI * 2;
                for (int dy : new int[]{0, 1, -1, 2, -2}) {
                    BlockPos feet = at.offset((int) Math.round(Math.cos(angle) * r), dy, (int) Math.round(Math.sin(angle) * r));
                    if (roomy(level, feet, 2)) {
                        return feet;
                    }
                }
            }
        }
        return at;
    }

    /** Le client brise l'image d'avant en eclats (client/RiftClient). */
    private static void shatter(ServerPlayer player, Kind kind) {
        PacketDistributor.sendToPlayer(player, new WeatherFxPayload(WeatherFxPayload.RIFT_JUMP,
                player.getX(), player.getY(), player.getZ(), kind.ordinal(), 0.0, 0));
    }

    /** Ce qui poursuit un joueur peut le suivre, trois secondes durant. Jamais dans le ciel. */
    private static void follow(ServerLevel level) {
        long now = level.getGameTime();
        for (Rift rift : RIFTS) {
            if (rift.by == null || rift.exit == null || rift.kind == Kind.SKY || rift.kind == Kind.BACK || now - rift.crossed > 60) {
                continue;
            }
            for (Mob mob : level.getEntitiesOfClass(Mob.class, new AABB(BlockPos.containing(rift.at)).inflate(1.0, 2.0, 1.0),
                    m -> m.isAlive() && m.getTarget() != null && m.getTarget().getUUID().equals(rift.by))) {
                Vec3 to = rift.exit.at();
                mob.teleportTo(to.x, to.y, to.z);
            }
        }
    }

    // ================================================================ le ciel

    /** Vrai pour qui redescend d'une faille bleue : le choc de gravite l'epargne (GravityShock). */
    static boolean aloft(Entity entity) {
        return FLIGHTS.containsKey(entity.getUUID());
    }

    private static void launch(ServerLevel level, ServerPlayer player) {
        RandomSource random = level.random;
        double x = player.getX();
        double z = player.getZ();
        int ground = WorldSetup.surfaceY(level, player.getBlockX(), player.getBlockZ());
        double y = Math.min(ground + SKY_HEIGHT, level.getMaxBuildHeight() - 45);
        // rien dans le ciel ici : ni ile ni tour
        for (int i = 0; i < 40 && !level.noCollision(player, player.getDimensions(player.getPose()).makeBoundingBox(x, y, z)); i++) {
            y += 2.0;
        }
        shatter(player, Kind.SKY);
        player.teleportTo(level, x, y, z, Set.of(), player.getYRot(), Math.max(player.getXRot(), 12.0F));
        player.setDeltaMovement(0.0, SKY_THROW, 0.0);
        player.hurtMarked = true;
        player.resetFallDistance();
        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 900, 0, false, false, true));
        Flight flight = new Flight();
        FLIGHTS.put(player.getUUID(), flight);
        LAST.remove(player.getUUID());
        // des eclats sur la descente, un peu devant : on les attrape en planant
        Vec3 ahead = Vec3.directionFromRotation(0.0F, player.getYRot());
        double peak = y + rise(SKY_THROW, player.getGravity());
        for (int i = 0; i < 3; i++) {
            double turn = (random.nextDouble() - 0.5) * 1.6;
            Vec3 way = ahead.yRot((float) turn).scale(4.0 + i * 5.0);
            double at = peak - 11.0 - i * 20.0;
            for (int k = 0; k < 2; k++) {
                ItemEntity gift = WeatherEffects.hang(level, x + way.x + random.nextDouble() * 1.6 - 0.8, at + random.nextDouble() * 1.4,
                        z + way.z + random.nextDouble() * 1.6 - 0.8);
                if (gift != null) {
                    flight.gifts.add(gift.getUUID());
                }
            }
        }
        level.playSound(null, x, y, z, SoundEvents.WIND_CHARGE_BURST.value(), SoundSource.WEATHER, 2.0F, 0.6F);
        tell(level, player, Component.translatable("game.emeraldweapons.rift.at.sky").withStyle(style -> style.withColor(Kind.SKY.color)), 100);
    }

    /** De combien monte qui part a cette vitesse : la pesanteur le retient, et l'air le freine, comme dans le jeu. */
    static double rise(double speed, double gravity) {
        double high = 0.0;
        while (speed > 0.0) {
            high += speed;
            speed = (speed - Math.max(0.02, gravity)) * 0.98;
        }
        return high;
    }

    /** Chaque tique d'un vol : ni chute, ni choc ; les eclats proches viennent a la main ; puis on se pose. */
    private static void fly(ServerLevel level) {
        Iterator<Map.Entry<UUID, Flight>> it = FLIGHTS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Flight> entry = it.next();
            Flight flight = entry.getValue();
            if (!(level.getEntity(entry.getKey()) instanceof ServerPlayer player) || !player.isAlive()) {
                drop(level, flight);
                it.remove();
                continue;
            }
            flight.age++;
            player.resetFallDistance();
            for (UUID id : flight.gifts) {
                if (level.getEntity(id) instanceof ItemEntity gift && gift.isAlive()) {
                    Vec3 to = player.position().add(0.0, 0.8, 0.0).subtract(gift.position());
                    double d = to.length();
                    if (d < 8.0) {
                        gift.setNoPickUpDelay();
                        gift.setDeltaMovement(to.scale(Math.min(0.9, 0.25 + 1.2 / Math.max(d, 0.5)) / Math.max(d, 0.5)));
                        gift.hasImpulse = true;
                    }
                }
            }
            if (flight.age % 4 == 0) {
                level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.1, player.getZ(), 1, 0.25, 0.05, 0.25, 0.0);
            }
            boolean landed = flight.age > 25 && (player.onGround() || player.isInWater() || player.isPassenger() || player.isSpectator()
                    || player.onClimbable());
            if (!landed && flight.age < 1200) {
                continue;
            }
            it.remove();
            drop(level, flight);
            player.removeEffect(MobEffects.SLOW_FALLING);
            player.resetFallDistance();
            REST.put(player.getUUID(), level.getGameTime() + 60);
            CLOSE.add(player.getUUID());
            level.sendParticles(ModParticles.QUAKE_DUST.get(), player.getX(), player.getY() + 0.1, player.getZ(), 14, 0.8, 0.1, 0.8, 0.0);
            level.playSound(null, player.blockPosition(), SoundEvents.WIND_CHARGE_BURST.value(), SoundSource.WEATHER, 0.7F, 1.2F);
        }
    }

    /** Ce qu'il n'a pas attrape retombe pres de lui. */
    private static void drop(ServerLevel level, Flight flight) {
        for (UUID id : flight.gifts) {
            if (level.getEntity(id) instanceof ItemEntity gift) {
                WeatherEffects.release(gift);
            }
        }
    }

    // ================================================================ ce qu'on entend, ce qu'on envoie

    private static void breathe(ServerLevel level, Rift rift) {
        int beat = rift.age + rift.id * 13;
        double x = rift.at.x;
        double y = rift.at.y + 2.0;
        double z = rift.at.z;
        if (rift.since < 0) {
            return;
        }
        switch (rift.kind) {
            case USEFUL -> {
                if (beat % 46 == 0) {
                    level.playSound(null, x, y, z, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.WEATHER, 1.5F, 0.7F + level.random.nextFloat() * 0.3F);
                }
            }
            case DEN -> {
                if (beat % 34 == 0) {
                    level.playSound(null, x, y, z, SoundEvents.WARDEN_HEARTBEAT, SoundSource.WEATHER, 1.7F, 0.7F);
                }
            }
            case SKY -> {
                if (beat % 38 == 0) {
                    level.playSound(null, x, y, z, SoundEvents.BREEZE_IDLE_AIR, SoundSource.WEATHER, 1.6F, 0.7F + level.random.nextFloat() * 0.4F);
                }
            }
            case BACK -> {
                if (beat % 60 == 0) {
                    level.playSound(null, x, y, z, SoundEvents.PORTAL_AMBIENT, SoundSource.WEATHER, 0.6F, 1.3F);
                }
            }
        }
    }

    private static void sync(ServerLevel level) {
        dirty = false;
        List<RiftSyncPayload.Entry> entries = new ArrayList<>(RIFTS.size());
        for (Rift rift : RIFTS) {
            entries.add(new RiftSyncPayload.Entry(rift.id, rift.kind.ordinal(), rift.at.x, rift.at.y, rift.at.z, rift.age,
                    rift.since < 0 ? -1 : rift.age - rift.since, rift.life - rift.age));
        }
        RiftSyncPayload payload = new RiftSyncPayload(entries);
        for (ServerPlayer player : level.players()) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    // ================================================================ une partie quittee au fond d'une salle

    /** On retient d'ou venait qui est sous terre : revenu apres un arret, il retrouve sa faille de retour. */
    private static void remember(ServerPlayer player, Rift rift, Vec3 to) {
        CompoundTag tag = new CompoundTag();
        put(tag, "from", rift.at);
        put(tag, "to", to);
        for (Rift other : RIFTS) {
            if (other.kind == Kind.BACK && other.at.distanceTo(to) < 24.0) {
                put(tag, "back", other.at);
            }
        }
        player.getPersistentData().put(TAG_ROOM, tag);
    }

    private static void put(CompoundTag tag, String name, Vec3 at) {
        tag.putDouble(name + "X", at.x);
        tag.putDouble(name + "Y", at.y);
        tag.putDouble(name + "Z", at.z);
    }

    private static Vec3 get(CompoundTag tag, String name) {
        return new Vec3(tag.getDouble(name + "X"), tag.getDouble(name + "Y"), tag.getDouble(name + "Z"));
    }

    @SubscribeEvent
    public static void onJoin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.getPersistentData().contains(TAG_ROOM)
                || !player.level().dimension().equals(Level.OVERWORLD)) {
            return;
        }
        CompoundTag tag = player.getPersistentData().getCompound(TAG_ROOM);
        Vec3 to = get(tag, "to");
        if (player.position().distanceTo(to) > 24.0) {
            player.getPersistentData().remove(TAG_ROOM);
            return;
        }
        for (Rift rift : RIFTS) {
            if (rift.kind == Kind.BACK && rift.at.distanceTo(to) < 24.0) {
                return;
            }
        }
        Vec3 from = get(tag, "from");
        warm(player.serverLevel(), BlockPos.containing(from));
        back(player.serverLevel(), from, tag.contains("backX") ? get(tag, "back") : to, player.getYRot(), true);
        REST.put(player.getUUID(), player.serverLevel().getGameTime() + 60);
    }

    @SubscribeEvent
    public static void onLeave(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        LAST.remove(id);
        NEXT.remove(id);
        QUIET.remove(id);
        REST.remove(id);
        CLOSE.remove(id);
        for (Rift rift : RIFTS) {
            rift.told.remove(id);
        }
    }

    // ================================================================ les essais

    /** Ouvre une faille d'une sorte ; « place » force ce qu'il y a derriere ; « near » : devant qui. */
    public static int debugOpen(ServerLevel level, Kind kind, Vec3 at, @Nullable ServerPlayer near, @Nullable Place place) {
        Rift rift = open(level, kind, at, near, place);
        sync(level);
        return rift.id;
    }

    /** Elle menera la, et pas ailleurs. */
    public static void debugExit(ServerLevel level, int id, Vec3 to, float yaw) {
        for (Rift rift : RIFTS) {
            if (rift.id == id) {
                rift.exit = new Exit(Place.VILLAGE, to, yaw);
                warm(level, BlockPos.containing(to));
            }
        }
    }

    /** Une ligne par faille : sorte, place, age, destination. Pour le banc et le journal. */
    public static List<String> describe() {
        List<String> lines = new ArrayList<>();
        for (Rift rift : RIFTS) {
            lines.add(rift.id + " " + rift.kind + " " + BlockPos.containing(rift.at).toShortString() + " age " + rift.age + "/" + rift.life
                    + " ouverte " + rift.since + " verrou " + rift.locked + " vue " + (rift.sight != null)
                    + " -> " + (rift.exit == null ? "?" : rift.exit.place() + " " + BlockPos.containing(rift.exit.at()).toShortString()));
        }
        return lines;
    }

    public static int count(@Nullable Kind kind) {
        return (int) RIFTS.stream().filter(r -> kind == null || r.kind == kind).count();
    }

    public static List<Vec3> placesForAutotest(Kind kind) {
        return RIFTS.stream().filter(r -> r.kind == kind).map(r -> r.at).toList();
    }

    public static boolean flying(ServerPlayer player) {
        return FLIGHTS.containsKey(player.getUUID());
    }

    /** Le banc fait passer un cobaye : meme chemin que « touch », sans attendre qu'il marche. */
    public static boolean enterForAutotest(ServerLevel level, ServerPlayer player, int id) {
        for (Rift rift : new ArrayList<>(RIFTS)) {
            if (rift.id == id) {
                enter(level, player, rift, player.position());
                return true;
            }
        }
        return false;
    }

    public static void tickForAutotest(ServerLevel level) {
        tick(level);
    }

    /** Une tempete de « ticks » tiques autour d'un cobaye immobile : ou naissent les failles, et de quelles sortes. */
    public static List<Seen> sproutForAutotest(ServerLevel level, ServerPlayer player, int ticks) {
        begin(level);
        List<Seen> seen = new ArrayList<>();
        Set<Integer> known = new HashSet<>();
        long start = level.getGameTime();
        for (int t = 0; t < ticks; t++) {
            sprout(level, player, start + t);
            for (Rift rift : new ArrayList<>(RIFTS)) {
                if (known.add(rift.id)) {
                    seen.add(new Seen(t, rift.kind, rift.at, count(null)));
                }
                // sans rien preparer de l'autre cote : seulement leur duree
                if (++rift.age >= rift.life) {
                    RIFTS.remove(rift);
                }
            }
        }
        RIFTS.clear();
        return seen;
    }

    /** Une faille nee au banc : quand, quelle sorte, ou, et combien elles etaient alors. */
    public record Seen(int tick, Kind kind, Vec3 at, int together) {
    }

    /** Une faille, vue du banc. */
    public record Look(Kind kind, boolean open, boolean ready, boolean seen, int locked, int guards, @Nullable Place place, @Nullable Vec3 exit,
                       @Nullable RiftRooms.Room room, Vec3 at) {
    }

    @Nullable
    public static Look look(int id) {
        for (Rift rift : RIFTS) {
            if (rift.id == id) {
                return new Look(rift.kind, rift.open(), rift.ready, rift.sight != null, rift.locked, rift.guards.size(),
                        rift.exit == null ? null : rift.exit.place(), rift.exit == null ? null : rift.exit.at(), rift.room, rift.at);
            }
        }
        return null;
    }

    /** La derniere faille de retour nee, et ses gardes. */
    public static int lastBack() {
        int id = -1;
        for (Rift rift : RIFTS) {
            id = rift.kind == Kind.BACK ? Math.max(id, rift.id) : id;
        }
        return id;
    }

    public static List<UUID> guardsOf(int id) {
        for (Rift rift : RIFTS) {
            if (rift.id == id) {
                return rift.guards;
            }
        }
        return List.of();
    }

    /** Le temps de creuser une salle, et de photographier un lieu, en millisecondes. */
    public static double[] costsForAutotest() {
        return new double[]{digMs, sightMs};
    }

    public static void clearForAutotest() {
        clearAll();
    }
}
