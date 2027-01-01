package com.genecore.items;

import java.util.List;

import com.genecore.registry.ModDataComponents;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * Base embryo of a supported species, used as the host in the embryo culture chamber.
 *
 * <p>{@code genecore:embryo} is the single shared base-embryo item and stores its species in the
 * {@code genecore:species} data component. The constructor-provided species remains available for
 * dedicated legacy item instances.</p>
 */
public class EmbryoItem extends Item {
    private final String defaultSpecies;

    public EmbryoItem(Properties properties) {
        this(properties, null);
    }

    public EmbryoItem(Properties properties, String species) {
        super(properties);
        this.defaultSpecies = species;
    }

    /** Species fixed by a dedicated item id, or null for the shared embryo item. */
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
        tooltip.add(Component.translatable("tooltip.genecore.embryo.species", GeneCoreStacks.speciesName(GeneCoreStacks.speciesOf(stack)))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.genecore.embryo.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
