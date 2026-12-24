package com.emerald.menu;

import com.emerald.item.ModItems;
import com.emerald.specialization.Specialization;
import com.emerald.specialization.SpecializationStore;
import com.emerald.specialization.WingSkin;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * LE PARI DES AILES (cahier §128) : on mise des matieres pour changer l'apparence de ses ailes.
 *
 * Chaque matiere vaut des points ; un point, c'est un pour cent de chance. Une apparence AU HASARD parmi celles qu'on n'a pas
 * coute le plein tarif ; en viser UNE coute le double. Un pari perdu prend la mise, mais une part s'ajoute a la chance du
 * prochain : on finit toujours par gagner. Revenir a une apparence deja gagnee est gratuit.
 *
 * TOUT SE DECIDE AU SERVEUR. L'ecran ne fait que cliquer (clickMenuButton) et lire des DataSlot. Le tirage est rendu une
 * seconde et demie apres la mise, le temps du suspense ; fermer l'ecran le rend tout de suite, il ne se perd jamais.
 */
public class WingWagerMenu extends AbstractContainerMenu {

    public static final int STAKES = 4;
    /** Le bouton du pari ; en dessous, le choix d'une apparence ; RANDOM : au hasard. */
    public static final int BET = 100;
    public static final int RANDOM = 50;
    public static final int SUSPENSE = 30;
    public static final int CAP_RANDOM = 75;
    public static final int CAP_TARGET = 50;
    public static final int LUCK_CAP = 40;
    public static final int W = 236;
    public static final int H = 230;
    public static final int STAKE_X = 131;
    public static final int STAKE_Y = 88;
    private static final int INV_X = 37;
    private static final int INV_Y = 146;

    public enum Result { NONE, ROLLING, WON, LOST }

    private final Player player;
    private final Container stakes = new SimpleContainer(STAKES);
    private final DataSlot target = DataSlot.standalone();
    private final DataSlot result = DataSlot.standalone();
    private final DataSlot luck = DataSlot.standalone();
    private final DataSlot owned = DataSlot.standalone();
    private final DataSlot wings = DataSlot.standalone();
    private final DataSlot worn = DataSlot.standalone();
    private final DataSlot prize = DataSlot.standalone();
    private int countdown;
    private boolean winning;

    public WingWagerMenu(int id, Inventory inventory) {
        super(ModMenus.WING_WAGER.get(), id);
        this.player = inventory.player;
        for (int i = 0; i < STAKES; i++) {
            this.addSlot(new Slot(this.stakes, i, STAKE_X + 1 + i * 22, STAKE_Y + 1) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return worth(stack.getItem()) > 0;
                }

                @Override
                public boolean mayPickup(Player who) {
                    return WingWagerMenu.this.result() != Result.ROLLING;
                }
            });
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inventory, 9 + row * 9 + col, INV_X + col * 18, INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inventory, col, INV_X + col * 18, INV_Y + 58));
        }
        for (DataSlot slot : new DataSlot[]{this.target, this.result, this.luck, this.owned, this.wings, this.worn, this.prize}) {
            this.addDataSlot(slot);
        }
        this.target.set(RANDOM);
        this.prize.set(-1);
        this.refresh();
    }

    /** Ce que vaut une matiere, en points : un point, un pour cent. */
    public static int worth(Item item) {
        if (item == ModItems.SKIN_FEATHER.get()) {
            return 30;
        }
        if (item == Items.NETHERITE_INGOT) {
            return 8;
        }
        if (item == ModItems.FATE_SHARD.get()) {
            return 5;
        }
        if (item == ModItems.ARCENCIUM_INGOT.get()) {
            return 4;
        }
        if (item == Items.NETHERITE_SCRAP) {
            return 2;
        }
        return item == Items.DIAMOND || item == ModItems.ARCENCIUM_FEATHER.get() ? 1 : 0;
    }

    // ------------------------------------------------------------ lu par l'ecran

    public int target() {
        return this.target.get();
    }

    public Result result() {
        return Result.values()[Math.floorMod(this.result.get(), Result.values().length)];
    }

    public int luck() {
        return this.luck.get();
    }

    public int prize() {
        return this.prize.get();
    }

    public boolean owns(int skin) {
        return (this.owned.get() & 1 << skin) != 0;
    }

    public boolean ownsAll() {
        return this.owned.get() == (1 << WingSkin.values().length) - 1;
    }

    public int worn() {
        return this.worn.get();
    }

    /** Les ailes sont-elles assez hautes pour changer d'apparence ? */
    public boolean ready() {
        return this.wings.get() >= Specialization.WINGS_FULL;
    }

    public int points() {
        int points = 0;
        for (int i = 0; i < STAKES; i++) {
            ItemStack stack = this.slots.get(i).getItem();
            points += worth(stack.getItem()) * stack.getCount();
        }
        return points;
    }

    private int cap() {
        return this.target() == RANDOM ? CAP_RANDOM : CAP_TARGET;
    }

    /** Les chances de cette mise, malchance rattrapee comprise. Sans mise, aucune. */
    public int odds() {
        int points = this.points();
        if (points <= 0 || this.target() == RANDOM && this.ownsAll()) {
            return 0;
        }
        int share = this.target() == RANDOM ? points : points / 2;
        return Math.min(95, Math.min(this.cap(), share) + this.luck());
    }

    /** Vise-t-on une apparence qu'on a deja ? La porter est alors gratuit. */
    public boolean free() {
        return this.target() != RANDOM && this.owns(this.target());
    }

    // ------------------------------------------------------------ au serveur

    private void refresh() {
        if (!(this.player instanceof ServerPlayer server)) {
            return;
        }
        int mask = 0;
        for (WingSkin skin : WingSkin.values()) {
            mask |= Specialization.unlocked(server, skin) ? 1 << skin.ordinal() : 0;
        }
        this.owned.set(mask);
        this.wings.set(Specialization.level(server));
        this.worn.set(Specialization.skin(server).ordinal());
        this.luck.set(SpecializationStore.get(server.getUUID()).luck);
    }

    @Override
    public boolean clickMenuButton(Player who, int id) {
        if (!(who instanceof ServerPlayer server) || this.result() == Result.ROLLING) {
            return false;
        }
        this.refresh();
        if (id == RANDOM || id >= 0 && id < WingSkin.values().length) {
            this.target.set(id);
            this.result.set(Result.NONE.ordinal());
            return true;
        }
        if (id != BET || !this.ready()) {
            return false;
        }
        if (this.free()) {
            Specialization.wear(server, WingSkin.values()[this.target()], false);
            this.refresh();
            return true;
        }
        if (this.odds() <= 0 || this.target() == RANDOM && this.ownsAll()) {
            return false;
        }
        int odds = this.odds();
        int staked = this.pay();
        this.winning = server.getRandom().nextInt(100) < odds;
        this.countdown = SUSPENSE;
        this.result.set(Result.ROLLING.ordinal());
        SpecializationStore.Entry entry = SpecializationStore.get(server.getUUID());
        // le tirage est ecrit des maintenant : quitter le jeu pendant le suspense ne rejoue rien
        entry.luck = this.winning ? 0 : Math.min(LUCK_CAP, entry.luck + Math.max(1, staked / 4));
        this.prize.set(this.winning ? this.draw(server).ordinal() : -1);
        SpecializationStore.save();
        server.level().playSound(null, server.blockPosition(), SoundEvents.ENDER_EYE_LAUNCH, SoundSource.PLAYERS, 0.7F, 0.7F);
        return true;
    }

    /** Prend la mise, JUSTE ce qu'il faut pour atteindre le plafond : le surplus reste au joueur. Rend les pour cent payes. */
    private int pay() {
        int need = this.target() == RANDOM ? CAP_RANDOM : CAP_TARGET * 2;
        int paid = 0;
        for (int i = 0; i < STAKES; i++) {
            ItemStack stack = this.stakes.getItem(i);
            int each = worth(stack.getItem());
            while (paid < need && !stack.isEmpty() && each > 0) {
                stack.shrink(1);
                paid += each;
            }
            this.stakes.setItem(i, stack.isEmpty() ? ItemStack.EMPTY : stack);
        }
        return Math.min(this.cap(), this.target() == RANDOM ? paid : paid / 2);
    }

    private WingSkin draw(ServerPlayer server) {
        if (this.target() != RANDOM) {
            return WingSkin.values()[this.target()];
        }
        List<WingSkin> missing = new ArrayList<>();
        for (WingSkin skin : WingSkin.values()) {
            if (!Specialization.unlocked(server, skin)) {
                missing.add(skin);
            }
        }
        return missing.get(server.getRandom().nextInt(missing.size()));
    }

    @Override
    public void broadcastChanges() {
        if (this.countdown > 0 && --this.countdown == 0) {
            this.settle();
        }
        super.broadcastChanges();
    }

    /** Rend le tirage : l'apparence gagnee est debloquee ET portee. */
    private void settle() {
        this.countdown = 0;
        if (!(this.player instanceof ServerPlayer server)) {
            return;
        }
        if (this.winning) {
            Specialization.wear(server, WingSkin.values()[this.prize.get()], true);
            server.level().playSound(null, server.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8F, 1.0F);
        } else {
            server.level().playSound(null, server.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.5F, 0.8F);
        }
        this.result.set((this.winning ? Result.WON : Result.LOST).ordinal());
        this.refresh();
    }

    @Override
    public void removed(Player who) {
        super.removed(who);
        if (this.countdown > 0) {
            this.settle();
        }
        this.clearContainer(who, this.stakes);
    }

    @Override
    public boolean stillValid(Player who) {
        return who.isAlive();
    }

    @Override
    public ItemStack quickMoveStack(Player who, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(who)) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack before = stack.copy();
        boolean moved = index < STAKES ? this.moveItemStackTo(stack, STAKES, this.slots.size(), true)
                : worth(stack.getItem()) > 0 && this.moveItemStackTo(stack, 0, STAKES, false);
        if (!moved) {
            return ItemStack.EMPTY;
        }
        slot.setByPlayer(stack.isEmpty() ? ItemStack.EMPTY : stack);
        return before;
    }
}
