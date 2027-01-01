package com.genecore.items;

import java.util.List;

import com.genecore.registry.ModDataComponents;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * Biological tissue sample taken from a species.
 *
 * <p>Naturally mutated species use dedicated sample items whose constructor-provided species is
 * used as a fallback when older stacks have no component. The old shared
 * {@code genecore:biological_sample} item for vanilla hosts has been removed.</p>
 */
public class SampleItem extends Item {
    private final String defaultSpecies;

    public SampleItem(Properties properties) {
        this(properties, null);
    }

    public SampleItem(Properties properties, String species) {
        super(properties);
        this.defaultSpecies = species;
    }

    /** Species fixed by a dedicated item id, or null for a legacy untagged stack. */
    public String species() {
        return this.defaultSpecies;
    }

    /** Species carried by this stack, reading the data component first. */
    public String species(ItemStack stack) {
        if (stack == null) {
            return this.defaultSpecies;
        }
        String stored = stack.get(ModDataComponents.SPECIES.get());
        return stored != null ? stored : this.defaultSpecies;
    }

    @Override
    public Component getName(ItemStack stack) {
        if (this.defaultSpecies == null) {
            String species = this.species(stack);
            if (species != null) {
                return Component.translatable(this.getDescriptionId() + ".named", GeneCoreStacks.speciesName(species));
            }
        }
        return super.getName(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("tooltip.genecore.sample.species", GeneCoreStacks.speciesName(GeneCoreStacks.speciesOf(stack)))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.genecore.sample.genes", GeneCoreStacks.geneList(GeneCoreStacks.genesOf(stack)))
                .withStyle(ChatFormatting.GRAY));
        if (stack.get(ModDataComponents.MUTATION_SOURCE.get()) != null
                || stack.get(ModDataComponents.MUTATION_GENE.get()) != null) {
            tooltip.add(Component.translatable("tooltip.genecore.sample.edited").withStyle(ChatFormatting.AQUA));
        }
        tooltip.add(Component.translatable("tooltip.genecore.sample.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
