package com.emerald.item;

import com.emerald.menu.WingWagerMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Le Medaillon du Pari (cahier §128) : un clic droit ouvre le pari des ailes. Il ne s'use pas ; seule la mise se joue. */
public class WingWagerItem extends Item {

    public WingWagerItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (!level.isClientSide) {
            player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new WingWagerMenu(id, inventory),
                    Component.translatable("wager.emeraldweapons.title")));
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }
}
