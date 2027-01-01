package com.genecore.machine;

import java.util.List;

import com.genecore.compat.CombinationEngine;
import com.genecore.items.CulturedEmbryoItem;
import com.genecore.items.GeneCoreStacks;
import com.genecore.recipe.IncubationRecipe;
import com.genecore.recipe.MachineRecipeInput;
import com.genecore.registry.ModBlockEntities;
import com.genecore.registry.ModDataComponents;
import com.genecore.registry.ModItems;
import com.genecore.registry.ModMenus;
import com.genecore.registry.ModRecipes;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Embryo Growth Chamber: only grows an already edited ({@code genecore:cultured_embryo}) embryo into
 * a juvenile creature. Editing/fusing genes with an embryo was moved to the Embryo Editor.
 *
 * <p>slot 0 = edited embryo, slot 1 = culture medium; no gene vector slots. When the growth cycle
 * finishes, the creature spawns in the two free blocks above the machine.</p>
 */
public class EmbryoCultureBlockEntity extends AbstractMachineBlockEntity {
    public static final int SLOT_EMBRYO = 0;
    public static final int SLOT_MEDIUM = 1;
    public static final int SLOT_COUNT = 2;

    private IncubationRecipe incubationRecipe;

    public EmbryoCultureBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.EMBRYO_CULTURE_CHAMBER.get(), pos, state, MachineLayout.EMBRYO_CULTURE);
    }

    @Override
    protected boolean isItemValid(int slot, ItemStack stack) {
        return switch (slot) {
            case SLOT_EMBRYO -> stack.is(ModItems.CULTURED_EMBRYO.get());
            case SLOT_MEDIUM -> stack.is(ModItems.CULTURE_MEDIUM.get());
            default -> false;
        };
    }

    @Override
    protected void tickServer(ServerLevel level) {
        if (this.shouldRecheckRecipe()) {
            IncubationRecipe newRecipe = findIncubationRecipe(level);
            if (newRecipe != this.incubationRecipe) {
                this.progress = 0;
            }
            this.incubationRecipe = newRecipe;
        }
        boolean anyInput = !this.inventory.getStackInSlot(SLOT_EMBRYO).isEmpty()
                || !this.inventory.getStackInSlot(SLOT_MEDIUM).isEmpty();
        if (!anyInput) {
            this.progress = 0;
            this.status = MachineStatus.IDLE;
            return;
        }
        ItemStack mediumStack = this.inventory.getStackInSlot(SLOT_MEDIUM);
        if (this.incubationRecipe == null
                || !mediumStack.is(ModItems.CULTURE_MEDIUM.get())
                || mediumStack.getCount() < this.incubationRecipe.medium()) {
            this.progress = 0;
            this.status = MachineStatus.NO_RECIPE;
            return;
        }
        ItemStack embryo = this.inventory.getStackInSlot(SLOT_EMBRYO);
        String species = embryo.get(ModDataComponents.SPECIES.get());
        List<String> genes = embryo.get(ModDataComponents.GENES.get());
        if (genes == null) {
            genes = List.of();
        }
        if (species == null || species.isBlank()) {
            this.progress = 0;
            this.status = MachineStatus.INVALID_INPUT;
            return;
        }
        BlockPos above = this.getBlockPos().above();
        if (!canSpawnAt(level, above)) {
            this.status = MachineStatus.NO_SPACE;
            return;
        }
        int baseTime = Math.max(1, this.incubationRecipe.time());
        int time = this.scaledTime(baseTime);
        if (this.progress == 0) {
            this.maxProgress = time;
        }
        if (!this.consumeCycleEnergy(level, this.incubationRecipe.energy(), time)) {
            return;
        }
        this.progress++;
        if (this.progress >= time) {
            if (this.grow(level, embryo, species, genes, above)) {
                this.progress = 0;
                this.status = MachineStatus.COMPLETE;
                this.inventoryChanged = true;
                this.setChanged();
            } else {
                // Never report COMPLETE or consume inputs when entity creation/add failed.
                this.progress = 0;
                this.status = MachineStatus.INVALID_INPUT;
                this.setChanged();
            }
            return;
        }
        this.status = MachineStatus.WORKING;
        this.setChanged();
    }

    private static boolean canSpawnAt(ServerLevel level, BlockPos pos) {
        return isFree(level, pos) && isFree(level, pos.above());
    }

    private static boolean isFree(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.isAir() || state.canBeReplaced();
    }

    private boolean grow(ServerLevel level, ItemStack embryo, String species, List<String> genes, BlockPos above) {
        ResourceLocation key = ResourceLocation.tryParse(species);
        EntityType<?> type = key == null ? null : BuiltInRegistries.ENTITY_TYPE.get(key);
        if (type == null) {
            return false;
        }
        Entity entity = type.create(level);
        if (entity == null) {
            return false;
        }
        entity.moveTo(above.getX() + 0.5, above.getY(), above.getZ() + 0.5, level.random.nextFloat() * 360.0F, 0.0F);
        // Same profile path as the unified embryo pipeline, preserving mutation/combinations.
        CulturedEmbryoItem.applyEmbryoProfile(entity, embryo, species, genes,
                CombinationEngine.SOURCE_EMBRYO_INCUBATION);
        if (entity instanceof AgeableMob ageable) {
            ageable.setBaby(true);
        }
        if (!level.addFreshEntity(entity)) {
            return false;
        }
        this.inventory.extractItem(SLOT_EMBRYO, 1, false);
        this.inventory.extractItem(SLOT_MEDIUM, Math.max(1, this.incubationRecipe.medium()), false);
        ServerPlayer ownerPlayer = this.getOwnerPlayer(level);
        if (ownerPlayer != null) {
            ownerPlayer.displayClientMessage(Component.translatable("message.genecore.embryo.hatched",
                    entity.getDisplayName()).withStyle(ChatFormatting.GREEN), false);
        }
        level.playSound(null, above, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 1.0F, 1.0F);
        return true;
    }

    private IncubationRecipe findIncubationRecipe(ServerLevel level) {
        ItemStack embryo = this.inventory.getStackInSlot(SLOT_EMBRYO);
        if (embryo.isEmpty()) {
            return null;
        }
        MachineRecipeInput input = new MachineRecipeInput(List.of(embryo));
        for (RecipeHolder<IncubationRecipe> holder : level.getRecipeManager()
                .getAllRecipesFor(ModRecipes.INCUBATION_TYPE.get())) {
            if (holder.value().matches(input, level)) {
                return holder.value();
            }
        }
        return null;
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new MachineMenu(ModMenus.EMBRYO_CULTURE.get(), containerId, inventory, this.getBlockPos(), this.layout);
    }
}
