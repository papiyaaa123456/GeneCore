package com.genecore.machine;

import java.util.List;

import com.genecore.items.BatteryBlockItem;
import com.genecore.registry.ModBlockEntities;
import com.genecore.registry.ModBlocks;
import com.mojang.serialization.MapCodec;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;

/** Generic machine block: has a horizontal facing, an appearance-only active flag, opens its block entity menu and drops contents when removed. */
@SuppressWarnings("deprecation")
public class MachineBlock extends BaseEntityBlock {
    public static final MapCodec<MachineBlock> CODEC = simpleCodec(MachineBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    /** Appearance-only state used to select the active front texture; it never changes machine behaviour. */
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");

    public MachineBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(ACTIVE, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    @Nullable
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        if (this == ModBlocks.GENE_EXTRACTOR.get()) {
            return new GeneExtractorBlockEntity(pos, state);
        }
        if (this == ModBlocks.PCR_CYCLER.get()) {
            return new PcrCyclerBlockEntity(pos, state);
        }
        if (this == ModBlocks.REVERSE_TRANSCRIPTION_MACHINE.get()) {
            return new ReverseTranscriptionBlockEntity(pos, state);
        }
        if (this == ModBlocks.ELECTROPHORESIS_UNIT.get()) {
            return new ElectrophoresisBlockEntity(pos, state);
        }
        if (this == ModBlocks.GENE_SCANNER.get()) {
            return new GeneScannerBlockEntity(pos, state);
        }
        if (this == ModBlocks.EMBRYO_CULTURE_CHAMBER.get()) {
            return new EmbryoCultureBlockEntity(pos, state);
        }
        if (this == ModBlocks.EMBRYO_EDITOR.get()) {
            return new EmbryoEditorBlockEntity(pos, state);
        }
        if (this == ModBlocks.BIO_GENERATOR.get()) {
            return new BioGeneratorBlockEntity(pos, state);
        }
        if (this == ModBlocks.BATTERY.get()) {
            return new BatteryBlockEntity(pos, state);
        }
        if (this == ModBlocks.DNA_TRANSCRIBER.get()) {
            return new DnaTranscriberBlockEntity(ModBlockEntities.DNA_TRANSCRIBER.get(), pos, state);
        }
        if (this == ModBlocks.PROTEIN_SYNTHESIZER.get()) {
            return new ProteinSynthesizerBlockEntity(ModBlockEntities.PROTEIN_SYNTHESIZER.get(), pos, state);
        }
        return null;
    }

    @Override
    @Nullable
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> blockEntityType) {
        if (level.isClientSide) {
            return null;
        }
        return (lvl, pos, st, be) -> {
            if (be instanceof AbstractMachineBlockEntity machine) {
                machine.serverTick();
            }
        };
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, ACTIVE);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (blockEntity instanceof MenuProvider provider && player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(provider, buf -> buf.writeBlockPos(pos));
        }
        return InteractionResult.CONSUME;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            if (level.getBlockEntity(pos) instanceof AbstractMachineBlockEntity machine) {
                machine.dropAllContents(level, pos);
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    /**
     * Stage 28: the battery's loot drop carries the block entity's stored FE in its item
     * component, so breaking (player, explosion or command) preserves the charge. Other machines
     * use their ordinary loot table drops unchanged.
     */
    @SuppressWarnings("deprecation")
    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        BlockEntity blockEntity = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        List<ItemStack> drops = super.getDrops(state, params);
        if (this == ModBlocks.BATTERY.get() && blockEntity instanceof BatteryBlockEntity battery) {
            int stored = battery.getStoredEnergy();
            for (ItemStack stack : drops) {
                if (stack.is(ModBlocks.BATTERY.get().asItem())) {
                    BatteryBlockItem.setEnergy(stack, stored);
                }
            }
        }
        return drops;
    }
}
