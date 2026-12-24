package com.emerald.game;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * LES QUATRE ARENES DU BOSS (cahier §133) : une matiere, un ciel, une couleur et des dangers par boss.
 *
 * « Il faudrait que selon les boss, il y ait une ambiance differente dans l'arene. Qu'on sente le danger, qu'il y ait la
 * lave, qu'il y ait plein de choses, des effets speciaux [...] Parce que ca manque un peu d'ambiance » (le joueur, 24 dec.).
 *
 * MEME PLAN, QUATRE MATIERES, comme les sanctuaires (§90) : le volume de Spargus ne nomme que quatre matieres -- le sol,
 * les parois, le dessus des rochers, la lave --, et chacune reste d'UN seul bloc. S'y ajoutent des coulees : des veines
 * continues qui descendent des cimes (ArenaSkin).
 *
 * Le phenomene du ciel (client/arena) porte le meme theme : c'est lui qui montre de loin ou est le boss.
 */
public enum ArenaTheme {

    /** IGNIS : un volcan. Des orgues de basalte, du magma qui coule des cimes, des chutes de lave dans les fosses. */
    FOURNAISE("fournaise", "cataclysm:ignis", 0xFF7A2A,
            "minecraft:smooth_basalt", "minecraft:basalt", "minecraft:blackstone", "minecraft:magma_block", true, "cataclysm:ignis_death"),
    /** LE GARDIEN DE L'ENDER : un lambeau de l'End que son trou noir devore. */
    VIDE("vide", "cataclysm:ender_guardian", 0xB45CFF,
            "minecraft:end_stone", "minecraft:amethyst_block", "minecraft:obsidian", "minecraft:crying_obsidian", false, "cataclysm:enderguardiandeath"),
    /** LA MONSTRUOSITE DE NETHERITE : la forge du ciel. De l'ardoise, du metal en fusion, un orage enchaine. */
    FORGE("forge", "cataclysm:netherite_monstrosity", 0x56C8E8,
            "minecraft:polished_deepslate", "minecraft:deepslate_bricks", "minecraft:deepslate", "minecraft:magma_block", true, "cataclysm:monstrosityawaken"),
    /** LE VESTIGE ANCIEN : le desert de Spargus, l'oeil de la tempete. */
    DESERT("desert", "cataclysm:ancient_remnant", 0xE8B45A,
            "minecraft:smooth_sandstone", "minecraft:terracotta", "minecraft:smooth_red_sandstone", null, false, "cataclysm:remnant_roar");

    /** Un coup de marteau de la Forge, en tiques : le ciel (client/arena/Foundry) et le sol frappent ensemble. */
    public static final int BLOW = 140;
    /** Le phenomene se leve en douze secondes, et s'effondre en huit. */
    public static final int RISE = 240;
    public static final int FALL = 170;

    private final String id;
    private final String boss;
    /** La couleur de l'interface : le titre, la fleche, la barre. */
    public final int color;
    private final String floor;
    private final String walls;
    private final String tops;
    private final String veins;
    /** La lave tombe-t-elle du plafond dans les fosses ? */
    public final boolean falls;
    /** Son cri : un son du mod du boss ; sans lui, celui du Gardien du jeu. */
    private final String roar;

    ArenaTheme(String id, String boss, int color, String floor, String walls, String tops, String veins, boolean falls, String roar) {
        this.id = id;
        this.boss = boss;
        this.color = color;
        this.floor = floor;
        this.walls = walls;
        this.tops = tops;
        this.veins = veins;
        this.falls = falls;
        this.roar = roar;
    }

    public String id() {
        return this.id;
    }

    /** A quel moment de la chute, de 0 a 1, le ciel eclate. */
    public double breaks() {
        return this == VIDE ? ArenaPaths.VOID_BREAK : ArenaPaths.BREAK;
    }

    /** Le theme d'un boss ; un boss hors de la liste (le Wither, la commande) prend le Vide. */
    public static ArenaTheme of(String bossId) {
        for (ArenaTheme theme : values()) {
            if (theme.boss.equals(bossId)) {
                return theme;
            }
        }
        return VIDE;
    }

    public static ArenaTheme at(int ordinal) {
        return values()[Math.floorMod(ordinal, values().length)];
    }

    /** Le cri du boss, s'il est installe. */
    public String roar() {
        return BuiltInRegistries.SOUND_EVENT.containsKey(ResourceLocation.parse(this.roar)) ? this.roar : "minecraft:entity.warden.roar";
    }

    public SoundEvent roarSound() {
        return BuiltInRegistries.SOUND_EVENT.getOptional(ResourceLocation.parse(roar())).orElse(SoundEvents.WARDEN_ROAR);
    }

    /** Ce boss est-il le sien ? */
    public boolean owns(String bossId) {
        return this.boss.equals(bossId);
    }

    /** Le nom du boss dans la langue du joueur (Cataclysm n'en traduit que trois) ; un boss hors de la liste garde le sien. */
    public Component bossName(String bossId, Component own) {
        return this.boss.equals(bossId) ? Component.translatable(key("boss")) : own;
    }

    /** Ce que le titre dit du boss. */
    public Component subtitle(String bossId, Component own) {
        return this.boss.equals(bossId) ? Component.translatable(key("sub")) : Component.translatable("arena.emeraldweapons.sub", own);
    }

    /** Une cle de texte du theme : « arena.emeraldweapons.fournaise.title ». */
    public String key(String what) {
        return "arena.emeraldweapons." + this.id + "." + what;
    }

    /** Les blocs du theme, dans l'ordre du volume : rien, le sol, les parois, le dessus, la lave, les coulees. */
    BlockState[] palette() {
        return new BlockState[]{Blocks.AIR.defaultBlockState(), block(this.floor), block(this.walls), block(this.tops),
                Blocks.LAVA.defaultBlockState(), this.veins == null ? null : block(this.veins)};
    }

    private static BlockState block(String id) {
        Block block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).orElse(Blocks.STONE);
        BlockState state = block.defaultBlockState();
        return state.hasProperty(RotatedPillarBlock.AXIS) ? state.setValue(RotatedPillarBlock.AXIS, net.minecraft.core.Direction.Axis.Y) : state;
    }
}
