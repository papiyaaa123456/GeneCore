package com.genecore.items;

import java.util.List;
import java.util.Locale;

import javax.annotation.Nullable;

import com.genecore.machine.BatteryBlockEntity;
import com.genecore.registry.ModDataComponents;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Stage 28 battery block item: carries the block's stored FE in the {@code battery_energy}
 * data component so the inventory tooltip/bar shows its charge and breaking/placing the block
 * preserves energy.
 */
public class BatteryBlockItem extends BlockItem {
    public BatteryBlockItem(Block block, Properties properties) {
        super(block, properties);
    }

    public static int energyOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0;
        }
        return Mth.clamp(stack.getOrDefault(ModDataComponents.BATTERY_ENERGY.get(), 0),
                0, BatteryBlockEntity.CAPACITY);
    }

    public static void setEnergy(ItemStack stack, int energy) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        stack.set(ModDataComponents.BATTERY_ENERGY.get(),
                Mth.clamp(energy, 0, BatteryBlockEntity.CAPACITY));
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13.0F * energyOf(stack) / (float) BatteryBlockEntity.CAPACITY);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        float ratio = energyOf(stack) / (float) BatteryBlockEntity.CAPACITY;
        return Mth.hsvToRgb(ratio / 3.0F, 1.0F, 1.0F);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip,
            TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("tooltip.genecore.battery.energy",
                formatEnergy(energyOf(stack)), formatEnergy(BatteryBlockEntity.CAPACITY))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.genecore.battery.keep_charge")
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    protected boolean updateCustomBlockEntityTag(BlockPos pos, Level level, @Nullable Player player,
            ItemStack stack, BlockState state) {
        boolean restored = super.updateCustomBlockEntityTag(pos, level, player, stack, state);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof BatteryBlockEntity battery) {
            // Prefer the item component when present (normal survival drops always have it); if an
            // older/custom stack only carried BLOCK_ENTITY_DATA, keep the restored block entity value.
            if (stack.has(ModDataComponents.BATTERY_ENERGY.get())) {
                battery.setStoredEnergy(energyOf(stack));
            }
            return true;
        }
        return restored;
    }

    private static String formatEnergy(int value) {
        return String.format(Locale.ROOT, "%,d", value);
    }
}
