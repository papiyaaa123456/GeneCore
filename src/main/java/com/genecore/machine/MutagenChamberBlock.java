package com.genecore.machine;

import com.genecore.items.Stage20Stacks;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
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

public class MutagenChamberBlock extends MachineBlock {
    public static final MapCodec<MutagenChamberBlock> CODEC = simpleCodec(MutagenChamberBlock::new);

    public MutagenChamberBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MutagenChamberBlockEntity(pos, state);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hitResult) {
        var animal = Stage20Stacks.animalOf(stack);
        if (animal != null) {
            if (level instanceof ServerLevel server && server.getBlockEntity(pos) instanceof MutagenChamberBlockEntity chamber) {
                if (chamber.insertLiveAnimal(animal, player)) {
                    Stage20Stacks.replaceHeldStack(player, hand, stack, Stage20Stacks.bioContainer(null));
                }
            }
            return ItemInteractionResult.SUCCESS;
        }
        if (Stage20Stacks.isEmptyBioContainer(stack) && player.isShiftKeyDown()) {
            if (level instanceof ServerLevel server && server.getBlockEntity(pos) instanceof MutagenChamberBlockEntity chamber) {
                chamber.extractLiveTargetToHand(player, hand);
            }
            return ItemInteractionResult.SUCCESS;
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hitResult);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        return super.useWithoutItem(state, level, pos, player, hitResult);
    }
}
