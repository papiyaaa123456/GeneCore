package com.genecore.machine;

import com.genecore.items.Stage20Stacks;
import com.genecore.registry.ModBlocks;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public class BioProductionChamberBlock extends MachineBlock {
    public static final MapCodec<BioProductionChamberBlock> CODEC = simpleCodec(BioProductionChamberBlock::new);

    public BioProductionChamberBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BioProductionChamberBlockEntity(pos, state);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hitResult) {
        var animal = Stage20Stacks.animalOf(stack);
        if (animal != null) {
            if (level instanceof ServerLevel server && server.getBlockEntity(pos) instanceof BioProductionChamberBlockEntity chamber) {
                if (chamber.insertAnimal(server, animal, player)) {
                    stack.shrink(1);
                }
            }
            return ItemInteractionResult.SUCCESS;
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hitResult);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (player.isShiftKeyDown()) {
            if (level instanceof ServerLevel server
                    && server.getBlockEntity(pos) instanceof BioProductionChamberBlockEntity chamber) {
                chamber.handleAction(BioProductionChamberBlockEntity.ACTION_RELEASE_ANIMAL, player);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return super.useWithoutItem(state, level, pos, player, hitResult);
    }
}
