package com.genecore.items;

import com.genecore.client.ClientHooks;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * The single fixed tutorial-book item. All legacy guide/codex/journal item ids are aliased to
 * this item; opening it shows the chapter/page handbook built from {@code TutorialCatalog}.
 */
public class TutorialBookItem extends Item {
    public TutorialBookItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            ClientHooks.openTutorialBook();
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
