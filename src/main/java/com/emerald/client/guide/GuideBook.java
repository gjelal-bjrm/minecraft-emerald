package com.emerald.client.guide;

import com.emerald.block.ModBlocks;
import com.emerald.client.GameHudClient;
import com.emerald.client.WeatherClient;
import com.emerald.game.GameState;
import com.emerald.haven.Haven;
import com.emerald.item.ModItems;
import com.emerald.main.EmeraldWeaponsMod;
import com.emerald.weather.Weather;
import com.emerald.world.forest.ArcenciumForest;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * LE GUIDE (cahier §126) : une fiche par chose a savoir, trois phrases au plus.
 *
 * « Il doit savoir a quoi sert chaque element, chaque objet, et que ce soit pas repetitif : il y a des choses qu'on explique
 * une seule fois. » Chaque fiche porte donc ce qui la rend utile -- on vise la Forge, on ramasse une plume, l'Orage arrive -- et
 * se montre a CE moment-la, une seule fois (GuideCards). Ensuite elle reste dans le Guide, ou on la relit quand on veut.
 *
 * Ce qui a ete lu se garde DANS LES REGLAGES DU JOUEUR, pas dans le monde : qui recommence une partie ne recommence pas l'ecole.
 */
public final class GuideBook {

    /** Une fiche : ses textes (guide.emeraldweapons.<id> et .text), son chapitre, son image, et quand elle sert. */
    public record Entry(String id, String chapter, Supplier<ItemStack> icon, Predicate<LocalPlayer> useful) {
        public Component title() {
            return Component.translatable("guide.emeraldweapons." + this.id);
        }

        public Component text() {
            // les fiches de l'inventaire disent les touches du joueur (%1$s : ranger) ; les autres n'en ont pas besoin
            return Component.translatable("guide.emeraldweapons." + this.id + ".text", com.emerald.client.InventoryHints.stashKey());
        }
    }

    public static final List<String> CHAPTERS = List.of("partie", "atelier", "armes", "objets", "meteo", "haven");

    public static final List<Entry> ENTRIES = List.of(
            new Entry("but", "partie", () -> new ItemStack(ModItems.ARCENCIUM_INGOT.get()), state(GameState.Status.LOBBY)),
            new Entry("modes", "partie", () -> new ItemStack(Items.CLOCK), never()),
            new Entry("lame", "partie", () -> new ItemStack(Items.NETHERITE_SWORD), looking(ModBlocks.OATH_BLADE)),
            new Entry("siege", "partie", () -> new ItemStack(Items.SHIELD), state(GameState.Status.PROLOGUE)),
            new Entry("sanctuaire", "partie", () -> new ItemStack(Items.CHISELED_SANDSTONE), goal("sanctuaire", "lingots")),
            new Entry("sceaux", "partie", () -> new ItemStack(ModBlocks.TOMB_SEAL.get()), goal("sceaux")),
            new Entry("ancre", "partie", () -> new ItemStack(Items.RESPAWN_ANCHOR), goal("ancre", "tenir")),
            new Entry("maree", "partie", () -> new ItemStack(Items.AMETHYST_BLOCK), tide()),
            new Entry("faisceau", "partie", () -> new ItemStack(Items.BEACON), goal("faisceau")),
            new Entry("contrats", "partie", () -> new ItemStack(Items.PAPER), player -> ObjectiveHud.contracted()),
            new Entry("filons", "partie", () -> new ItemStack(ModItems.RAW_ARCENCIUM.get()), below(0)),
            new Entry("mort", "partie", () -> new ItemStack(Items.TOTEM_OF_UNDYING), dead()),
            new Entry("foret", "partie", () -> new ItemStack(ModBlocks.PRISM_SAPLING.get()), biome()),
            new Entry("forge", "atelier", () -> new ItemStack(ModBlocks.ARCENCIUM_FORGE.get()), looking(ModBlocks.ARCENCIUM_FORGE)),
            new Entry("etabli", "atelier", () -> new ItemStack(ModBlocks.SOCKET_BENCH.get()), looking(ModBlocks.SOCKET_BENCH)),
            new Entry("autel", "atelier", () -> new ItemStack(ModBlocks.SPECIALIZATION_ALTAR.get()), looking(ModBlocks.SPECIALIZATION_ALTAR)),
            new Entry("heros", "atelier", () -> new ItemStack(Items.EXPERIENCE_BOTTLE), never()),
            new Entry("epee", "armes", () -> new ItemStack(ModItems.EMERALD_SWORD.get()), holding(ModItems.EMERALD_SWORD)),
            new Entry("arc", "armes", () -> new ItemStack(ModItems.ARCENCIUM_BOW.get()), holding(ModItems.ARCENCIUM_BOW)),
            new Entry("sceptre", "armes", () -> new ItemStack(ModItems.ARCENCIUM_SCEPTER.get()), holding(ModItems.ARCENCIUM_SCEPTER)),
            new Entry("glaive", "armes", () -> new ItemStack(ModItems.ARCENCIUM_GLAIVE.get()), holding(ModItems.ARCENCIUM_GLAIVE)),
            new Entry("bouclier", "armes", () -> new ItemStack(ModItems.ARCENCIUM_SHIELD.get()), holding(ModItems.ARCENCIUM_SHIELD)),
            new Entry("rarete", "armes", () -> new ItemStack(Items.NETHER_STAR), never()),
            new Entry("element", "armes", () -> new ItemStack(ModItems.ELEMENT_STONE.get()), owning(ModItems.ELEMENT_STONE)),
            new Entry("ailes", "armes", () -> new ItemStack(Items.ELYTRA), wings()),
            new Entry("inventaire", "objets", () -> new ItemStack(Items.CHEST), player -> com.emerald.client.ArcInventoryClient.opened()),
            new Entry("rangement", "objets", () -> new ItemStack(Items.BUNDLE), player -> com.emerald.client.ArcInventoryClient.looted()),
            new Entry("brut", "objets", () -> new ItemStack(ModItems.RAW_ARCENCIUM.get()), owning(ModItems.RAW_ARCENCIUM)),
            new Entry("eclat", "objets", () -> new ItemStack(ModItems.ARCENCIUM_SHARD.get()), owning(ModItems.ARCENCIUM_SHARD)),
            new Entry("lingot", "objets", () -> new ItemStack(ModItems.ARCENCIUM_INGOT.get()), owning(ModItems.ARCENCIUM_INGOT)),
            new Entry("branche", "objets", () -> new ItemStack(ModItems.PRISM_BRANCH.get()), owning(ModItems.PRISM_BRANCH)),
            new Entry("pierre_forge", "objets", () -> new ItemStack(ModItems.FORGE_STONE.get()), owning(ModItems.FORGE_STONE)),
            new Entry("destin", "objets", () -> new ItemStack(ModItems.FATE_SHARD.get()), owning(ModItems.FATE_SHARD)),
            new Entry("plume", "objets", () -> new ItemStack(ModItems.ARCENCIUM_FEATHER.get()), owning(ModItems.ARCENCIUM_FEATHER)),
            new Entry("plume_ailes", "objets", () -> new ItemStack(ModItems.SKIN_FEATHER.get()), owning(ModItems.SKIN_FEATHER)),
            new Entry("pari", "objets", () -> new ItemStack(ModItems.WING_WAGER.get()), owning(ModItems.WING_WAGER)),
            new Entry("rune", "objets", () -> new ItemStack(ModItems.RUNE.get()), owning(ModItems.RUNE)),
            new Entry("artefact", "objets", () -> new ItemStack(ModItems.ARTIFACT.get()), owning(ModItems.ARTIFACT)),
            new Entry("portail", "objets", () -> new ItemStack(ModItems.HAVEN_PORTAL.get()), owning(ModItems.HAVEN_PORTAL)),
            new Entry("meteos", "meteo", () -> new ItemStack(Items.LIGHTNING_ROD), anyWeather()),
            new Entry("meteo_aurore", "meteo", () -> new ItemStack(Items.BLUE_ICE), weather(Weather.AURORE)),
            new Entry("meteo_nuit", "meteo", () -> new ItemStack(Items.LIGHTNING_ROD), weather(Weather.NUIT)),
            new Entry("meteo_meteores", "meteo", () -> new ItemStack(Items.MAGMA_BLOCK), weather(Weather.METEORES)),
            new Entry("meteo_dechirure", "meteo", () -> new ItemStack(Items.CHORUS_FRUIT), weather(Weather.DECHIRURE)),
            new Entry("meteo_orage", "meteo", () -> new ItemStack(Items.TRIDENT), weather(Weather.ORAGE)),
            new Entry("meteo_battue", "meteo", () -> new ItemStack(Items.GOAT_HORN), weather(Weather.BATTUE)),
            new Entry("meteo_heure_doree", "meteo", () -> new ItemStack(Items.SUNFLOWER), weather(Weather.HEURE_DOREE)),
            new Entry("meteo_embellie", "meteo", () -> new ItemStack(Items.DANDELION), weather(Weather.EMBELLIE)),
            new Entry("meteo_eclipse", "meteo", () -> new ItemStack(Items.ENDER_EYE), weather(Weather.ECLIPSE)),
            new Entry("haven", "haven", () -> new ItemStack(ModBlocks.HAVEN_WINDOW.get()), haven(200)),
            new Entry("appartement", "haven", () -> new ItemStack(ModBlocks.HAVEN_FURNISH_CHEST.get()), looking(ModBlocks.HAVEN_FURNISH_CHEST)),
            new Entry("vote", "haven", () -> new ItemStack(Items.LECTERN), looking(ModBlocks.HAVEN_VOTE)),
            new Entry("agenda", "haven", () -> new ItemStack(ModItems.HAVEN_AGENDA.get()), holding(ModItems.HAVEN_AGENDA)),
            new Entry("habitants", "haven", () -> new ItemStack(Items.EMERALD), facing("haven_pnj")),
            new Entry("orbes", "haven", () -> new ItemStack(Items.SNOWBALL), near("haven_orb", 8)),
            new Entry("invasion", "haven", () -> new ItemStack(Items.ZOMBIE_HEAD), looking(ModBlocks.HAVEN_INVASION_BUTTON)),
            new Entry("morph_gun", "haven", () -> new ItemStack(ModItems.MORPH_GUN.get()), owning(ModItems.MORPH_GUN)),
            new Entry("vehicules", "haven", () -> new ItemStack(Items.MINECART), facing("jak_vehicle")),
            new Entry("jetboard", "haven", () -> new ItemStack(ModItems.JET_BOARD.get()), owning(ModItems.JET_BOARD)));

    private static final Set<String> READ = new TreeSet<>();
    private static boolean loaded;

    private GuideBook() {
    }

    // ------------------------------------------------------------ quand une fiche sert

    private static Predicate<LocalPlayer> never() {
        return player -> false;
    }

    private static boolean overworld(LocalPlayer player) {
        return player.level().dimension().equals(Level.OVERWORLD);
    }

    private static Predicate<LocalPlayer> state(GameState.Status status) {
        return player -> overworld(player) && GameHudClient.statusOrdinal() == status.ordinal() && !ObjectiveHud.current().key().isEmpty();
    }

    private static Predicate<LocalPlayer> goal(String... keys) {
        return player -> List.of(keys).contains(ObjectiveHud.current().key());
    }

    private static Predicate<LocalPlayer> looking(Supplier<? extends Block> block) {
        return player -> Minecraft.getInstance().hitResult instanceof BlockHitResult hit
                && hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && player.level().getBlockState(hit.getBlockPos()).is(block.get());
    }

    private static Predicate<LocalPlayer> facing(String entity) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(EmeraldWeaponsMod.MODID, entity);
        return player -> Minecraft.getInstance().hitResult instanceof EntityHitResult hit && id.equals(kind(hit.getEntity()));
    }

    private static Predicate<LocalPlayer> near(String entity, double range) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(EmeraldWeaponsMod.MODID, entity);
        return player -> !player.level().getEntities(player, player.getBoundingBox().inflate(range), e -> id.equals(kind(e))).isEmpty();
    }

    private static ResourceLocation kind(Entity entity) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
    }

    private static Predicate<LocalPlayer> holding(Supplier<? extends net.minecraft.world.item.Item> item) {
        return player -> player.isHolding(item.get());
    }

    private static Predicate<LocalPlayer> owning(Supplier<? extends net.minecraft.world.item.Item> item) {
        return player -> player.getInventory().hasAnyMatching(stack -> stack.is(item.get()));
    }

    private static Predicate<LocalPlayer> wings() {
        return player -> com.emerald.specialization.Specialization.level(player) >= 1;
    }

    private static Predicate<LocalPlayer> tide() {
        return player -> overworld(player) && GameHudClient.statusOrdinal() == GameState.Status.RUNNING.ordinal() && GameHudClient.timed();
    }

    private static Predicate<LocalPlayer> below(int y) {
        return player -> overworld(player) && player.getY() < y && GameHudClient.statusOrdinal() == GameState.Status.RUNNING.ordinal();
    }

    private static Predicate<LocalPlayer> dead() {
        return player -> GuideCards.diedInGame();
    }

    private static Predicate<LocalPlayer> biome() {
        return player -> player.level().getBiome(player.blockPosition()).is(ArcenciumForest.BIOME);
    }

    private static Predicate<LocalPlayer> weather(Weather weather) {
        return player -> WeatherClient.current() == weather;
    }

    private static Predicate<LocalPlayer> anyWeather() {
        return player -> WeatherClient.pendingOrdinal() >= 0;
    }

    private static Predicate<LocalPlayer> haven(int after) {
        return player -> Haven.is(player.level()) && player.tickCount > after;
    }

    // ------------------------------------------------------------ ce qui a ete lu

    private static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("emeraldweapons-guide.txt");
    }

    private static void load() {
        if (!loaded) {
            loaded = true;
            try {
                if (Files.exists(file())) {
                    READ.addAll(Files.readAllLines(file()));
                }
            } catch (IOException ignored) {
                // illisible : les fiches se remontreront, ce n'est pas grave
            }
        }
    }

    public static boolean read(String id) {
        load();
        return READ.contains(id);
    }

    public static void markRead(String id) {
        load();
        if (READ.add(id)) {
            save();
        }
    }

    /** Tout oublier : les fiches se remontreront. */
    public static void forget() {
        load();
        READ.clear();
        save();
    }

    private static void save() {
        try {
            Files.createDirectories(file().getParent());
            Files.write(file(), READ);
        } catch (IOException ignored) {
            // sans ecriture possible, elles se remontreront a la session suivante
        }
    }
}
