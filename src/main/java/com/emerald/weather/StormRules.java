package com.emerald.weather;

import com.emerald.artifact.Artifact;
import com.emerald.artifact.Artifacts;
import com.emerald.game.GameState;
import com.emerald.game.MobScaling;
import com.emerald.game.Prowl;
import com.emerald.game.WorldSetup;
import com.emerald.main.EmeraldWeaponsMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * LES REGLES COMMUNES DES METEOS (cahier §115) : ce qu'elles blessent, ce qu'elles epargnent, et le
 * calme de l'Embellie.
 *
 *   - LES DEGATS SONT UNE PART DE LA VIE, armure comprise. Ils etaient fixes (cinq, huit, dix) :
 *     mortels au debut, invisibles en fin de partie. Un coup direct retire desormais un quart de la
 *     vie a tout niveau, et ne tue jamais : il laisse au pire un demi-coeur, aux monstres d'achever.
 *   - LE VILLAGE, LES SANCTUAIRES ET L'ARENE SONT HORS D'ATTEINTE, et une meteo ne brise que du
 *     terrain NATUREL : ni planche, ni vitre, ni coffre, ou qu'ils soient.
 *   - PENDANT L'EMBELLIE, ce que la tempete a fait naitre s'en va, et rien ne prend un joueur pour
 *     cible sans avoir ete frappe.
 */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID)
public final class StormRules {

    /** Un coup direct : un quart de la vie. */
    public static final float DIRECT = 0.25F;
    /** L'onde jaune de la Nuit. */
    public static final float WAVE = 0.12F;
    /** Le bord d'un impact de meteore. */
    public static final float EDGE = 0.08F;

    /** Aucune frappe a moins de cela du village : la zone sure de la Traque. */
    public static final int VILLAGE = 48;
    private static final int SANCTUARY = 22;
    private static final int ARENA = 60;

    /** Le coup en cours : a qui, et combien il doit retirer. */
    @Nullable
    private static LivingEntity struck;
    private static float landing;

    private StormRules() {
    }

    // ================================================================ les degats

    /**
     * Un coup de meteo. « share » est la part de la vie maximale retiree a un joueur ; un monstre
     * prend la meme part, un boss le seul plancher (la foudre n'abat pas un boss).
     */
    public static void hurt(LivingEntity entity, DamageSource source, float share, float floor) {
        if (entity instanceof Player player) {
            if (Artifacts.wearing(player, Artifact.FILTRE_DE_BRUME)) {
                return;
            }
            struck = player;
            landing = share * player.getMaxHealth();
            try {
                player.hurt(source, Math.max(floor, landing));
            } finally {
                struck = null;
            }
            return;
        }
        entity.hurt(source, MobScaling.isBoss(entity) ? floor : Math.max(floor, share * entity.getMaxHealth()));
    }

    /** Un coup du lieu (l'arene du boss, §133) : la meme regle -- une part de la vie maximale, jamais la mort --, sans abri. */
    public static void blow(Player player, DamageSource source, float share) {
        struck = player;
        landing = share * player.getMaxHealth();
        try {
            player.hurt(source, landing);
        } finally {
            struck = null;
        }
    }

    /** Le dernier mot, apres l'armure et les runes : la part prevue, et jamais la mort. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent.Pre event) {
        if (struck != null && event.getEntity() == struck) {
            event.setNewDamage(Math.min(landing, Math.max(0.0F, struck.getHealth() - 1.0F)));
        }
    }

    // ================================================================ les lieux epargnes

    /** Vrai la ou aucune frappe ne tombe : le village, l'atelier, les sanctuaires, l'arene. */
    public static boolean sheltered(ServerLevel level, double x, double z) {
        GameState state = GameState.get(level);
        if (within(state.village(), x, z, VILLAGE) || within(state.workshop(), x, z, VILLAGE)
                || within(state.finale(), x, z, ARENA)) {
            return true;
        }
        for (BlockPos anchor : state.anchors()) {
            if (within(anchor, x, z, SANCTUARY)) {
                return true;
            }
        }
        return false;
    }

    private static boolean within(@Nullable BlockPos at, double x, double z, int radius) {
        if (at == null || at.equals(BlockPos.ZERO)) {
            return false;                       // pas de partie : pas de village
        }
        double dx = at.getX() + 0.5 - x;
        double dz = at.getZ() + 0.5 - z;
        return dx * dx + dz * dz < (double) radius * radius;
    }

    /** Un point du sol autour du joueur, hors des lieux epargnes et charge ; null si rien ne convient. */
    @Nullable
    public static BlockPos spot(ServerLevel level, Player player, double min, double span) {
        for (int attempt = 0; attempt < 8; attempt++) {
            double angle = level.random.nextDouble() * Math.PI * 2;
            double dist = min + level.random.nextDouble() * span;
            int x = Mth.floor(player.getX() + Math.cos(angle) * dist);
            int z = Mth.floor(player.getZ() + Math.sin(angle) * dist);
            if (!sheltered(level, x, z) && level.isLoaded(new BlockPos(x, player.getBlockY(), z))) {
                return new BlockPos(x, WorldSetup.surfaceY(level, x, z), z);
            }
        }
        return null;
    }

    /**
     * Du terrain naturel, et rien d'autre. On jugeait a la resistance (douze au plus) : planches,
     * vitres, lits et coffres y passaient tous. Les minerais sont gardes : les detruire volerait le
     * mineur. Un tronc ne compte que s'il porte des feuilles qui ont pousse la.
     */
    public static boolean natural(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0.0F
                || !state.getFluidState().isEmpty() || state.is(Tags.Blocks.ORES)) {
            return false;
        }
        if (state.is(BlockTags.LEAVES)) {
            return !state.hasProperty(LeavesBlock.PERSISTENT) || !state.getValue(LeavesBlock.PERSISTENT);
        }
        if (state.is(BlockTags.LOGS)) {
            for (BlockPos near : BlockPos.betweenClosed(pos.offset(-2, 0, -2), pos.offset(2, 7, 2))) {
                BlockState leaf = level.getBlockState(near);
                if (leaf.is(BlockTags.LEAVES) && leaf.hasProperty(LeavesBlock.PERSISTENT)
                        && !leaf.getValue(LeavesBlock.PERSISTENT)) {
                    return true;
                }
            }
            return false;
        }
        return state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(BlockTags.BASE_STONE_OVERWORLD)
                || state.is(BlockTags.BASE_STONE_NETHER) || state.is(BlockTags.SNOW) || state.is(BlockTags.ICE)
                || state.is(BlockTags.TERRACOTTA) || state.is(BlockTags.FLOWERS) || state.is(BlockTags.SAPLINGS)
                || state.is(BlockTags.REPLACEABLE) || state.is(Tags.Blocks.GRAVELS) || state.is(Blocks.CLAY)
                || state.is(Blocks.SANDSTONE) || state.is(Blocks.RED_SANDSTONE) || state.is(Blocks.CALCITE)
                || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.POINTED_DRIPSTONE)
                || state.is(Blocks.DRIPSTONE_BLOCK);
    }

    // ================================================================ le calme de l'Embellie

    /** Chaque seconde de l'Embellie : ce que la tempete a apporte s'en va, par petits groupes. */
    static void calm(ServerLevel level) {
        List<Mob> gone = new ArrayList<>();
        for (Entity entity : level.getEntities().getAll()) {
            if (!(entity instanceof Mob mob) || !mob.isAlive() || !wild(mob)) {
                continue;
            }
            // celui qu'on est en train d'abattre reste : il paiera
            if (mob.getLastHurtByMob() instanceof Player && mob.tickCount - mob.getLastHurtByMobTimestamp() < 100) {
                continue;
            }
            mob.setTarget(null);
            gone.add(mob);
        }
        int left = Math.max(6, gone.size() / 4);
        for (Mob mob : gone) {
            if (left-- <= 0) {
                break;
            }
            level.sendParticles(ParticleTypes.CLOUD, mob.getX(), mob.getY() + mob.getBbHeight() * 0.5, mob.getZ(),
                    14, 0.3, 0.5, 0.3, 0.02);
            mob.discard();
        }
    }

    public static void calmForAutotest(ServerLevel level) {
        calm(level);
    }

    /** Ne de la tempete ou de la Traque : ni garde de sanctuaire, ni siege, ni boss. */
    private static boolean wild(Mob mob) {
        return mob.getTags().contains(WeatherEffects.TAG_STORM) || mob.getTags().contains(Prowl.TAG);
    }

    /** « Rien ne viendra » : pendant l'Embellie, un monstre du dehors n'attaque que qui l'a frappe. */
    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent event) {
        if (WeatherManager.isEmbellie() && event.getEntity() instanceof Mob mob
                && event.getNewAboutToBeSetTarget() instanceof ServerPlayer player
                && mob.level().dimension().equals(Level.OVERWORLD)
                && (wild(mob) || mob.getSpawnType() == MobSpawnType.NATURAL)
                && mob.getLastHurtByMob() != player) {
            event.setCanceled(true);
        }
    }
}
