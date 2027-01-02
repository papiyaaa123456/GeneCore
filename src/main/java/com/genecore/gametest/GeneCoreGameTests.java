package com.genecore.gametest;

import java.util.List;

import com.genecore.GeneCore;
import com.genecore.genecore.ExpressionEngine;
import com.genecore.genecore.Gene;
import com.genecore.genecore.GeneCatalog;
import com.genecore.genecore.GeneticProfile;
import com.genecore.items.GeneCoreStacks;
import com.genecore.machine.AbstractMachineBlockEntity;
import com.genecore.machine.BatteryBlockEntity;
import com.genecore.machine.BioGeneratorBlockEntity;
import com.genecore.machine.ElectrophoresisBlockEntity;
import com.genecore.machine.EmbryoCultureBlockEntity;
import com.genecore.machine.EmbryoEditorBlockEntity;
import com.genecore.machine.GeneExtractorBlockEntity;
import com.genecore.machine.GeneScannerBlockEntity;
import com.genecore.machine.MachineLayout;
import com.genecore.machine.MachineMenu;
import com.genecore.machine.MachineStatus;
import com.genecore.machine.PcrCyclerBlockEntity;
import com.genecore.machine.ReverseTranscriptionBlockEntity;
import com.genecore.registry.ModAttachments;
import com.genecore.registry.ModBlocks;
import com.genecore.registry.ModDataComponents;
import com.genecore.registry.ModItems;
import com.genecore.registry.ModMenus;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game GameTests (run with {@code gradlew runGameTestServer}). They exercise the real blocks,
 * block entities, recipe manager, attachments and events on a dedicated server.
 */
@GameTestHolder(GeneCore.MODID)
@PrefixGameTestTemplate(false)
public class GeneCoreGameTests {
    private static final String TEMPLATE = "genecore_platform";

    private static void tickMachine(AbstractMachineBlockEntity machine, int ticks) {
        for (int i = 0; i < ticks; i++) {
            machine.serverTick();
        }
    }

    private static void clearMachine(AbstractMachineBlockEntity machine) {
        for (int i = 0; i < machine.getRawInventory().getSlots(); i++) {
            machine.getRawInventory().setStackInSlot(i, ItemStack.EMPTY);
        }
    }

    // 1. placement / breaking / block entity creation / contents drop
    @GameTest(template = TEMPLATE)
    public static void machines_place_and_break(GameTestHelper helper) {
        Object[][] defs = {
                {ModBlocks.GENE_EXTRACTOR.get(), GeneExtractorBlockEntity.class},
                {ModBlocks.PCR_CYCLER.get(), PcrCyclerBlockEntity.class},
                {ModBlocks.REVERSE_TRANSCRIPTION_MACHINE.get(), ReverseTranscriptionBlockEntity.class},
                {ModBlocks.ELECTROPHORESIS_UNIT.get(), ElectrophoresisBlockEntity.class},
                {ModBlocks.GENE_SCANNER.get(), GeneScannerBlockEntity.class},
                {ModBlocks.EMBRYO_CULTURE_CHAMBER.get(), EmbryoCultureBlockEntity.class},
                {ModBlocks.BIO_GENERATOR.get(), BioGeneratorBlockEntity.class},
                {ModBlocks.BATTERY.get(), BatteryBlockEntity.class}};
        for (int i = 0; i < defs.length; i++) {
            BlockPos pos = new BlockPos(i, 1, 2);
            helper.setBlock(pos, (Block) defs[i][0]);
            Object be = helper.getBlockEntity(pos);
            helper.assertTrue(((Class<?>) defs[i][1]).isInstance(be), "wrong block entity at index " + i + ": " + be);
        }
        BlockPos first = new BlockPos(0, 1, 2);
        GeneExtractorBlockEntity extractor = helper.getBlockEntity(first);
        extractor.getRawInventory().setStackInSlot(0, GeneCoreStacks.sampleOf(GeneCatalog.SPECIES_LUMINOUS_CHICKEN));
        helper.destroyBlock(first);
        helper.assertTrue(helper.getLevel().getBlockEntity(helper.absolutePos(first)) == null, "block entity must be removed when the block is broken");
        helper.assertItemEntityPresent(ModItems.LUMINOUS_CHICKEN_SAMPLE.get(), first, 2.0);
        for (int i = 1; i < defs.length; i++) {
            BlockPos pos = new BlockPos(i, 1, 2);
            helper.destroyBlock(pos);
            helper.assertTrue(helper.getLevel().getBlockEntity(helper.absolutePos(pos)) == null, "block entity must be removed at index " + i);
        }
        helper.succeed();
    }

    // 2. energy consumption + NO_ENERGY state
    @GameTest(template = TEMPLATE)
    public static void energy_consumption_and_no_energy_state(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, ModBlocks.PCR_CYCLER.get());
        PcrCyclerBlockEntity pcr = helper.getBlockEntity(pos);
        pcr.getRawInventory().setStackInSlot(0, com.genecore.items.DnaStacks.ofGene(GeneCatalog.CHICKEN_FEATHER, "gametest", "", ""));
        pcr.getRawInventory().setStackInSlot(1, new ItemStack(ModItems.PCR_PRIMER.get()));
        pcr.getRawInventory().setStackInSlot(2, new ItemStack(ModItems.POLYMERASE.get()));
        pcr.getRawInventory().setStackInSlot(3, new ItemStack(ModItems.BUFFER.get()));
        tickMachine(pcr, 10);
        helper.assertTrue(pcr.getStatus() == MachineStatus.NO_ENERGY, "empty machine must report NO_ENERGY, got " + pcr.getStatus());
        helper.assertTrue(pcr.getProgress() == 0, "no progress without energy, got " + pcr.getProgress());
        pcr.getEnergyStorage().setEnergy(1000);
        tickMachine(pcr, 5);
        helper.assertTrue(pcr.getProgress() == 5, "progress should be 5 after 5 powered ticks, got " + pcr.getProgress());
        helper.assertTrue(pcr.getEnergyStorage().getEnergyStored() == 700, "PCR should consume 60 FE/t (expect 700), got " + pcr.getEnergyStorage().getEnergyStored());
        tickMachine(pcr, 20);
        helper.assertTrue(pcr.getStatus() == MachineStatus.NO_ENERGY, "should stop with NO_ENERGY after battery drains, got " + pcr.getStatus());
        helper.assertTrue(pcr.getProgress() == 16, "progress should pause at 16, got " + pcr.getProgress());
        helper.assertTrue(pcr.getEnergyStorage().getEnergyStored() == 40, "40 FE should be left (expect 40), got " + pcr.getEnergyStorage().getEnergyStored());
        helper.assertTrue(pcr.getRawInventory().getStackInSlot(4).isEmpty(), "nothing may be produced while starved");
        helper.succeed();
    }

    // 3. extraction cycle + progress/energy/inventory persistence through NBT
    @GameTest(template = TEMPLATE)
    public static void extraction_and_progress_persistence(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, ModBlocks.GENE_EXTRACTOR.get());
        GeneExtractorBlockEntity ex = helper.getBlockEntity(pos);
        ex.getRawInventory().setStackInSlot(0, GeneCoreStacks.sampleOf(GeneCatalog.SPECIES_LUMINOUS_CHICKEN));
        ex.getEnergyStorage().setEnergy(50000);
        tickMachine(ex, 200);
        helper.assertTrue(ex.getStatus() == MachineStatus.IDLE, "extractor should be idle after finishing, got " + ex.getStatus());
        helper.assertTrue(ex.getRawInventory().getStackInSlot(0).isEmpty(), "sample should be consumed");
        ItemStack out = ex.getRawInventory().getStackInSlot(1);
        helper.assertTrue(out.is(ModItems.BIOLOGICAL_EXTRACT.get()), "first output should be a crude biological extract, got " + out);
        com.genecore.foundation.dna.BiologicalExtractData extractData = com.genecore.items.ExtractStacks.dataOf(out);
        helper.assertTrue(extractData != null && GeneCatalog.LUMINOUS.equals(extractData.geneId()),
                "extract should carry luminous, got " + (extractData == null ? "null" : extractData.geneId()));
        helper.assertTrue(ex.getEnergyStorage().getEnergyStored() == 38000, "extractor should consume 12000 FE per cycle, got " + ex.getEnergyStorage().getEnergyStored());

        clearMachine(ex);
        ex.getRawInventory().setStackInSlot(0, GeneCoreStacks.sampleOf(GeneCatalog.SPECIES_LUMINOUS_CHICKEN));
        ex.getEnergyStorage().setEnergy(50000);
        tickMachine(ex, 50);
        helper.assertTrue(ex.getProgress() == 50, "progress should be 50, got " + ex.getProgress());
        ServerLevel level = helper.getLevel();
        CompoundTag saved = ex.saveWithoutMetadata(level.registryAccess());
        GeneExtractorBlockEntity copy = new GeneExtractorBlockEntity(helper.absolutePos(pos), ex.getBlockState());
        copy.loadWithComponents(saved, level.registryAccess());
        helper.assertTrue(copy.getProgress() == 50, "saved progress should reload as 50, got " + copy.getProgress());
        helper.assertTrue(copy.getEnergyStorage().getEnergyStored() == 47000, "saved energy should reload as 47000, got " + copy.getEnergyStorage().getEnergyStored());
        helper.assertTrue(copy.getRawInventory().getStackInSlot(0).is(ModItems.LUMINOUS_CHICKEN_SAMPLE.get()), "saved inventory should reload");
        helper.succeed();
    }

    // 4. PCR amplification
    @GameTest(template = TEMPLATE)
    public static void pcr_amplification_cycle(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, ModBlocks.PCR_CYCLER.get());
        PcrCyclerBlockEntity pcr = helper.getBlockEntity(pos);
        pcr.getRawInventory().setStackInSlot(0, com.genecore.items.DnaStacks.ofGene(GeneCatalog.COW_MILK, "gametest", "", ""));
        pcr.getRawInventory().setStackInSlot(1, new ItemStack(ModItems.PCR_PRIMER.get()));
        pcr.getRawInventory().setStackInSlot(2, new ItemStack(ModItems.POLYMERASE.get()));
        pcr.getRawInventory().setStackInSlot(3, new ItemStack(ModItems.BUFFER.get()));
        pcr.getEnergyStorage().setEnergy(60000);
        tickMachine(pcr, 240);
        ItemStack out = pcr.getRawInventory().getStackInSlot(4);
        helper.assertTrue(out.is(ModItems.DNA_SAMPLE_TUBE.get()), "PCR should output unified DNA, status=" + pcr.getStatus() + " out=" + out);
        helper.assertTrue(GeneCatalog.COW_MILK.equals(GeneCoreStacks.geneOf(out)), "fragment should carry cow_milk, got " + GeneCoreStacks.geneOf(out));
        for (int i = 0; i < 4; i++) {
            helper.assertTrue(pcr.getRawInventory().getStackInSlot(i).isEmpty(), "PCR input slot " + i + " should be consumed");
        }
        helper.assertTrue(pcr.getEnergyStorage().getEnergyStored() == 60000 - 14400, "PCR energy mismatch: " + pcr.getEnergyStorage().getEnergyStored());
        helper.succeed();
    }

    // 5. reverse transcription
    @GameTest(template = TEMPLATE)
    public static void reverse_transcription_cycle(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, ModBlocks.REVERSE_TRANSCRIPTION_MACHINE.get());
        ReverseTranscriptionBlockEntity rt = helper.getBlockEntity(pos);
        rt.getRawInventory().setStackInSlot(0, com.genecore.items.SampleTubeStacks.rnaTubeForGene(GeneCatalog.CHICKEN_LAY_EGG));
        rt.getRawInventory().setStackInSlot(1, new ItemStack(ModItems.REVERSE_TRANSCRIPTASE.get()));
        rt.getRawInventory().setStackInSlot(2, new ItemStack(ModItems.BUFFER.get()));
        rt.getEnergyStorage().setEnergy(40000);
        tickMachine(rt, 160);
        ItemStack out = rt.getRawInventory().getStackInSlot(3);
        helper.assertTrue(out.is(ModItems.DNA_SAMPLE_TUBE.get()), "RT should output cDNA, status=" + rt.getStatus() + " out=" + out);
        helper.assertTrue(GeneCatalog.CHICKEN_LAY_EGG.equals(GeneCoreStacks.geneOf(out)), "cDNA should carry chicken_lay_egg, got " + GeneCoreStacks.geneOf(out));
        helper.assertTrue(rt.getEnergyStorage().getEnergyStored() == 40000 - 8000, "RT energy mismatch: " + rt.getEnergyStorage().getEnergyStored());
        helper.succeed();
    }

    // 6. electrophoresis
    @GameTest(template = TEMPLATE)
    public static void electrophoresis_cycle(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, ModBlocks.ELECTROPHORESIS_UNIT.get());
        ElectrophoresisBlockEntity gel = helper.getBlockEntity(pos);
        gel.getRawInventory().setStackInSlot(0, com.genecore.items.DnaStacks.ofGene(GeneCatalog.HORSE_SPEED, "gametest", "", ""));
        gel.getRawInventory().setStackInSlot(1, new ItemStack(ModItems.BUFFER.get()));
        gel.getEnergyStorage().setEnergy(40000);
        tickMachine(gel, 200);
        ItemStack out = gel.getRawInventory().getStackInSlot(2);
        helper.assertTrue(out.isEmpty(), "gel is display-only and must not emit an item output, got " + out);
        helper.assertTrue(gel.getRawInventory().getStackInSlot(0).is(ModItems.DNA_SAMPLE_TUBE.get()),
                "gel keeps the DNA sample tube untouched");
        helper.assertTrue(GeneCatalog.HORSE_SPEED.equals(GeneCoreStacks.geneOf(gel.getRawInventory().getStackInSlot(0))),
                "gel sample keeps horse_speed");
        helper.assertTrue(gel.getRawInventory().getStackInSlot(1).isEmpty(), "gel consumes buffer");
        helper.assertTrue(gel.getStatus() == MachineStatus.COMPLETE, "gel status should be COMPLETE, got " + gel.getStatus());
        helper.assertTrue(gel.getEnergyStorage().getEnergyStored() == 32000, "gel energy mismatch: " + gel.getEnergyStorage().getEnergyStored());
        helper.succeed();
    }

    // 8. embryo culture: valid multi-gene, conflict, incompatible species
    @GameTest(template = TEMPLATE)
    public static void embryo_culture_cycle_and_validation(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, ModBlocks.EMBRYO_EDITOR.get());
        EmbryoEditorBlockEntity editor = helper.getBlockEntity(pos);
        editor.getRawInventory().setStackInSlot(0, GeneCoreStacks.baseEmbryo(GeneCatalog.SPECIES_SHEEP));
        editor.getRawInventory().setStackInSlot(1, com.genecore.items.DnaStacks.ofGene(GeneCatalog.CHICKEN_FEATHER, "gametest", "", ""));
        editor.getRawInventory().setStackInSlot(2, com.genecore.items.DnaStacks.ofGene(GeneCatalog.HORSE_SPEED, "gametest", "", ""));
        editor.getRawInventory().setStackInSlot(4, new ItemStack(ModItems.CULTURE_MEDIUM.get()));
        editor.getEnergyStorage().setEnergy(80000);
        tickMachine(editor, 300);
        ItemStack out = editor.getRawInventory().getStackInSlot(5);
        helper.assertTrue(out.is(ModItems.CULTURED_EMBRYO.get()), "embryo editor should output a cultured embryo, status=" + editor.getStatus() + " out=" + out);
        helper.assertTrue("minecraft:sheep".equals(out.get(ModDataComponents.SPECIES.get())), "cultured embryo species should be minecraft:sheep");
        List<String> genes = out.get(ModDataComponents.GENES.get());
        helper.assertTrue(genes != null && genes.contains(GeneCatalog.CHICKEN_FEATHER) && genes.contains(GeneCatalog.HORSE_SPEED), "cultured embryo genes: " + genes);

        // conflicting genes: chicken_feather conflicts with cow_hide
        clearMachine(editor);
        editor.getRawInventory().setStackInSlot(0, GeneCoreStacks.baseEmbryo(GeneCatalog.SPECIES_COW));
        editor.getRawInventory().setStackInSlot(1, com.genecore.items.DnaStacks.ofGene(GeneCatalog.CHICKEN_FEATHER, "gametest", "", ""));
        editor.getRawInventory().setStackInSlot(2, com.genecore.items.DnaStacks.ofGene(GeneCatalog.COW_HIDE, "gametest", "", ""));
        editor.getRawInventory().setStackInSlot(4, new ItemStack(ModItems.CULTURE_MEDIUM.get()));
        editor.getEnergyStorage().setEnergy(80000);
        tickMachine(editor, 60);
        helper.assertTrue(editor.getStatus() == MachineStatus.CONFLICT, "conflicting vectors must be rejected, status=" + editor.getStatus());
        helper.assertTrue(editor.getRawInventory().getStackInSlot(5).isEmpty(), "no embryo may be produced for conflicting genes");

        // incompatible: chicken embryo + sheep_wool vector
        clearMachine(editor);
        editor.getRawInventory().setStackInSlot(0, GeneCoreStacks.baseEmbryo(GeneCatalog.SPECIES_CHICKEN));
        editor.getRawInventory().setStackInSlot(1, com.genecore.items.DnaStacks.ofGene(GeneCatalog.SHEEP_WOOL, "gametest", "", ""));
        editor.getRawInventory().setStackInSlot(4, new ItemStack(ModItems.CULTURE_MEDIUM.get()));
        editor.getEnergyStorage().setEnergy(80000);
        tickMachine(editor, 60);
        helper.assertTrue(editor.getStatus() == MachineStatus.INCOMPATIBLE, "sheep_wool must be rejected for a chicken embryo, status=" + editor.getStatus());
        helper.assertTrue(editor.getRawInventory().getStackInSlot(5).isEmpty(), "no embryo may be produced for incompatible genes");
        helper.succeed();
    }

    // 9. embryo culture chamber hatch mode hatches a creature with attached genes
    @GameTest(template = TEMPLATE)
    public static void incubator_hatch_attaches_genes(GameTestHelper helper) {
        BlockPos pos = new BlockPos(4, 1, 4);
        helper.setBlock(pos, ModBlocks.EMBRYO_CULTURE_CHAMBER.get());
        EmbryoCultureBlockEntity culture = helper.getBlockEntity(pos);
        ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        culture.onMenuOpened(owner);
        culture.getRawInventory().setStackInSlot(0, GeneCoreStacks.culturedEmbryo(ModItems.CULTURED_EMBRYO.get(),
                "minecraft:sheep", List.of(GeneCatalog.CHICKEN_FEATHER, GeneCatalog.HORSE_SPEED)));
        culture.getRawInventory().setStackInSlot(1, new ItemStack(ModItems.CULTURE_MEDIUM.get()));
        culture.getEnergyStorage().setEnergy(40000);
        tickMachine(culture, 500);
        helper.assertTrue(culture.getRawInventory().getStackInSlot(0).isEmpty(), "cultured embryo should be consumed, status=" + culture.getStatus());
        helper.assertTrue(culture.getRawInventory().getStackInSlot(1).isEmpty(), "culture medium should be consumed when hatching");
        List<Sheep> sheep = helper.getEntities(EntityType.SHEEP, pos, 3.0);
        helper.assertTrue(!sheep.isEmpty(), "embryo culture chamber should spawn a sheep above itself in hatch mode");
        Sheep hatched = sheep.get(0);
        helper.assertTrue(hatched.hasData(ModAttachments.GENETIC_PROFILE.get()), "hatched sheep must carry a genetic profile attachment");
        GeneticProfile profile = hatched.getData(ModAttachments.GENETIC_PROFILE.get());
        helper.assertTrue(profile.hasGene(GeneCatalog.CHICKEN_FEATHER) && profile.hasGene(GeneCatalog.HORSE_SPEED), "hatched sheep genes: " + profile.allGeneIds());
        helper.assertTrue(profile.isActive(GeneCatalog.CHICKEN_FEATHER), "chicken_feather should be expressed on the hatched sheep");
        double baseSpeed = hatched.getAttribute(Attributes.MOVEMENT_SPEED).getBaseValue();
        helper.assertTrue(hatched.getAttributeValue(Attributes.MOVEMENT_SPEED) > baseSpeed, "horse_speed should raise the sheep's movement speed");
        helper.succeed();
    }

    // 10. cross-species expression, attributes, effects and conflict suppression
    @GameTest(template = TEMPLATE)
    public static void gene_expression_cross_species(GameTestHelper helper) {
        Sheep sheep = helper.spawnWithNoFreeWill(EntityType.SHEEP, 2, 1, 2);
        double baseSpeed = sheep.getAttribute(Attributes.MOVEMENT_SPEED).getBaseValue();
        double baseJump = sheep.getAttribute(Attributes.JUMP_STRENGTH).getBaseValue();
        GeneticProfile profile = ExpressionEngine.buildFromGenes("minecraft:sheep",
                List.of(GeneCatalog.HORSE_SPEED, GeneCatalog.HORSE_JUMP, GeneCatalog.CHICKEN_FEATHER));
        helper.assertTrue(profile.size() == 3, "sheep should accept 3 compatible genes, got " + profile.size());
        sheep.setData(ModAttachments.GENETIC_PROFILE.get(), profile);
        ExpressionEngine.refresh(sheep, profile, false);
        helper.assertTrue(profile.isActive(GeneCatalog.HORSE_SPEED), "horse_speed should be active on a sheep");
        helper.assertTrue(profile.isActive(GeneCatalog.HORSE_JUMP), "horse_jump should be active on a sheep");
        helper.assertTrue(profile.isActive(GeneCatalog.CHICKEN_FEATHER), "chicken_feather should be active on a sheep");
        helper.assertTrue(sheep.getAttributeValue(Attributes.MOVEMENT_SPEED) > baseSpeed, "movement speed attribute should be increased");
        helper.assertTrue(sheep.getAttributeValue(Attributes.JUMP_STRENGTH) > baseJump, "jump strength attribute should be increased");
        for (int i = 0; i < 30; i++) {
            ExpressionEngine.tick(sheep, profile);
        }
        helper.assertTrue(sheep.hasEffect(MobEffects.SLOW_FALLING), "feather coat should apply slow falling");

        // conflict: feather (first in genome order) suppresses cow_hide
        Sheep sheep2 = helper.spawnWithNoFreeWill(EntityType.SHEEP, 4, 1, 2);
        GeneticProfile p2 = ExpressionEngine.buildFromGenes("minecraft:sheep",
                List.of(GeneCatalog.CHICKEN_FEATHER, GeneCatalog.COW_HIDE));
        helper.assertTrue(p2.size() == 2, "genotype may hold conflicting genes; expression resolves them");
        ExpressionEngine.refresh(sheep2, p2, false);
        helper.assertTrue(p2.isActive(GeneCatalog.CHICKEN_FEATHER), "earlier feather gene should be expressed");
        helper.assertFalse(p2.isActive(GeneCatalog.COW_HIDE), "conflicting cow_hide must stay suppressed");

        // non-conflicting gene expresses deterministically and applies its attribute
        Sheep sheep3 = helper.spawnWithNoFreeWill(EntityType.SHEEP, 6, 1, 2);
        GeneticProfile p3 = ExpressionEngine.buildFromGenes("minecraft:sheep", List.of(GeneCatalog.COW_HIDE));
        double baseHealth = sheep3.getAttribute(Attributes.MAX_HEALTH).getBaseValue();
        ExpressionEngine.refresh(sheep3, p3, false);
        helper.assertTrue(p3.isActive(GeneCatalog.COW_HIDE), "cow_hide should express without a conflicting gene");
        helper.assertTrue(sheep3.getAttributeValue(Attributes.MAX_HEALTH) > baseHealth, "expressed cow_hide should raise max health");
        helper.succeed();
    }

    // 11. inheritance through BabyEntitySpawnEvent, compatibility filter and mutation rate
    @GameTest(template = TEMPLATE)
    public static void inheritance_event_and_mutation(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Sheep pa = helper.spawnWithNoFreeWill(EntityType.SHEEP, 2, 1, 5);
        Sheep pb = helper.spawnWithNoFreeWill(EntityType.SHEEP, 3, 1, 5);
        GeneticProfile profA = ExpressionEngine.buildFromGenes("minecraft:sheep", List.of(GeneCatalog.CHICKEN_FEATHER, GeneCatalog.HORSE_SPEED));
        GeneticProfile profB = ExpressionEngine.buildFromGenes("minecraft:sheep", List.of(GeneCatalog.COW_MILK));
        pa.setData(ModAttachments.GENETIC_PROFILE.get(), profA);
        pb.setData(ModAttachments.GENETIC_PROFILE.get(), profB);
        int children = 0;
        int withA = 0;
        int withB = 0;
        int iterations = 1000;
        for (int i = 0; i < iterations; i++) {
            Sheep child = EntityType.SHEEP.create(level);
            helper.assertTrue(child != null, "could not create sheep child entity");
            NeoForge.EVENT_BUS.post(new BabyEntitySpawnEvent(pa, pb, child));
            if (child.hasData(ModAttachments.GENETIC_PROFILE.get())) {
                GeneticProfile cp = child.getData(ModAttachments.GENETIC_PROFILE.get());
                if (!cp.isEmpty()) {
                    children++;
                    for (String geneId : cp.allGeneIds()) {
                        boolean fromParents = profA.hasGene(geneId) || profB.hasGene(geneId);
                        boolean mutation = GeneCatalog.isMutationCandidate(geneId);
                        helper.assertTrue(fromParents || mutation, "child gene must come from a parent or a mutation: " + geneId);
                    }
                    if (cp.hasGene(GeneCatalog.CHICKEN_FEATHER) || cp.hasGene(GeneCatalog.HORSE_SPEED)) {
                        withA++;
                    }
                    if (cp.hasGene(GeneCatalog.COW_MILK)) {
                        withB++;
                    }
                }
            }
        }
        helper.assertTrue(children > 780, "most children should inherit at least one gene, got " + children + "/" + iterations);
        helper.assertTrue(withA > 680 && withA < 830, "parent A genes should be transmitted around 75% (5 sigma band 680..830), got A=" + withA + ", B=" + withB + ", children=" + children + ", iterations=" + iterations);
        helper.assertTrue(withB > 420 && withB < 580, "parent B gene should be transmitted around 50% (5 sigma band 420..580), got A=" + withA + ", B=" + withB + ", children=" + children + ", iterations=" + iterations);

        // compatibility filter: sheep_wool is incompatible with chickens and must never be inherited by them
        GeneticProfile chickenCarrier = new GeneticProfile();
        chickenCarrier.addInherited(GeneCatalog.SHEEP_WOOL);
        GeneticProfile cowMilkCarrier = ExpressionEngine.buildFromGenes("minecraft:chicken", List.of(GeneCatalog.COW_MILK));
        boolean sawSheepWool = false;
        int chickenWithMilk = 0;
        for (int i = 0; i < 100; i++) {
            Chicken child = EntityType.CHICKEN.create(level);
            helper.assertTrue(child != null, "could not create chicken child entity");
            GeneticProfile cp = ExpressionEngine.inherit(chickenCarrier, cowMilkCarrier, child);
            if (cp.hasGene(GeneCatalog.SHEEP_WOOL)) {
                sawSheepWool = true;
            }
            if (cp.hasGene(GeneCatalog.COW_MILK)) {
                chickenWithMilk++;
            }
        }
        helper.assertFalse(sawSheepWool, "sheep_wool must not be inherited by chickens");
        helper.assertTrue(chickenWithMilk > 30, "cow_milk should be inherited by chickens, got " + chickenWithMilk + "/100");

        // mutation rate around 4%
        GeneticProfile cowA = ExpressionEngine.buildFromGenes("minecraft:sheep", List.of(GeneCatalog.COW_MILK));
        GeneticProfile cowB = ExpressionEngine.buildFromGenes("minecraft:sheep", List.of(GeneCatalog.COW_MILK));
        int mutations = 0;
        for (int i = 0; i < 3000; i++) {
            Sheep child = EntityType.SHEEP.create(level);
            GeneticProfile cp = ExpressionEngine.inherit(cowA, cowB, child);
            if (cp.mutationCount() > 0) {
                mutations++;
            }
        }
        helper.assertTrue(mutations > 30 && mutations < 400, "mutation rate should be close to 4% (got " + mutations + "/3000)");
        helper.succeed();
    }

    // 12. profile persistence and scanner report round trips (codex removed in v1.0 P2)
    @GameTest(template = TEMPLATE)
    public static void codex_scanner_and_nbt_roundtrip(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        GeneticProfile gp = ExpressionEngine.buildFromGenes("minecraft:sheep", List.of(GeneCatalog.HORSE_SPEED, GeneCatalog.CHICKEN_FEATHER));
        Tag gtag = GeneticProfile.CODEC.encodeStart(NbtOps.INSTANCE, gp).result().orElseThrow();
        GeneticProfile gdec = GeneticProfile.CODEC.parse(NbtOps.INSTANCE, gtag).result().orElseThrow();
        helper.assertTrue(gdec.allGeneIds().equals(gp.allGeneIds()), "profile NBT roundtrip: gene ids differ");

        BlockPos pos = new BlockPos(4, 1, 4);
        helper.setBlock(pos, ModBlocks.GENE_SCANNER.get());
        GeneScannerBlockEntity scanner = helper.getBlockEntity(pos);
        scanner.getRawInventory().setStackInSlot(0,
                com.genecore.items.ExtractStacks.ofGene(GeneCatalog.CHICKEN_LAY_EGG, "minecraft:chicken", "gene_extraction", ""));
        scanner.onMenuOpened(player);
        scanner.getEnergyStorage().setEnergy(20000);
        tickMachine(scanner, 120);
        ItemStack dna = scanner.getRawInventory().getStackInSlot(1);
        helper.assertTrue(com.genecore.items.DnaStacks.isDna(dna), "scanner should output DNA, status=" + scanner.getStatus() + " out=" + dna);
        helper.assertTrue(GeneCatalog.CHICKEN_LAY_EGG.equals(com.genecore.items.GeneCoreStacks.geneOf(dna)),
                "scanner DNA gene: " + dna);
        var dnaData = com.genecore.items.DnaStacks.dataOf(dna);
        helper.assertTrue(dnaData != null && "minecraft:chicken".equals(dnaData.sourceSpecies()),
                "scanner DNA source species should be minecraft:chicken");
        helper.succeed();
    }

    // 13. GUI path: the block entity provides the menu used by openMenu; slot rules and quick move work
    @GameTest(template = TEMPLATE)
    public static void menu_construction_and_slots_work(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, ModBlocks.GENE_EXTRACTOR.get());
        GeneExtractorBlockEntity be = helper.getBlockEntity(pos);
        helper.assertTrue(be instanceof net.minecraft.world.MenuProvider, "machine block entity must be a MenuProvider");
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        net.minecraft.world.inventory.AbstractContainerMenu created = be.createMenu(1, player.getInventory(), player);
        helper.assertTrue(created instanceof MachineMenu, "createMenu should return a MachineMenu, got " + created);
        MachineMenu menu = (MachineMenu) created;
        helper.assertTrue(menu.slots.size() == MachineLayout.GENE_EXTRACTOR.slotCount() + 36, "menu slot count mismatch: " + menu.slots.size());
        helper.assertTrue(menu.getSlot(0).mayPlace(GeneCoreStacks.sampleOf(GeneCatalog.SPECIES_LUMINOUS_CHICKEN)), "machine input slot must accept a sample");
        helper.assertFalse(menu.getSlot(1).mayPlace(new ItemStack(ModItems.DNA_SAMPLE_TUBE.get())), "machine output slot must reject insertion");
        menu.getSlot(0).set(GeneCoreStacks.sampleOf(GeneCatalog.SPECIES_LUMINOUS_CHICKEN));
        helper.assertTrue(be.getRawInventory().getStackInSlot(0).is(ModItems.LUMINOUS_CHICKEN_SAMPLE.get()), "setting the menu slot must write into the block entity inventory");
        be.getRawInventory().setStackInSlot(0, ItemStack.EMPTY);
        player.getInventory().setItem(9, new ItemStack(ModItems.DNA_SAMPLE_TUBE.get()));
        int playerInventoryMenuSlot = MachineLayout.GENE_EXTRACTOR.slotCount();
        menu.quickMoveStack(player, playerInventoryMenuSlot);
        helper.assertTrue(be.getRawInventory().getStackInSlot(0).is(ModItems.DNA_SAMPLE_TUBE.get()), "quickMoveStack must move the item into the machine input slot");
        helper.succeed();
    }

    // 14. gene driven interactions: milking with cow_milk and trading with villager_trade
    @GameTest(template = TEMPLATE)
    public static void trait_interactions_milking_and_trading(GameTestHelper helper) {
        Sheep cowSheep = helper.spawnWithNoFreeWill(EntityType.SHEEP, 2, 1, 2);
        GeneticProfile milk = ExpressionEngine.buildFromGenes("minecraft:sheep", List.of(GeneCatalog.COW_MILK));
        cowSheep.setData(ModAttachments.GENETIC_PROFILE.get(), milk);
        ExpressionEngine.refresh(cowSheep, milk, false);
        helper.assertTrue(milk.isActive(GeneCatalog.COW_MILK), "cow_milk should be active on the sheep");
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.getAbilities().instabuild = false;
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
        NeoForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, cowSheep));
        helper.assertTrue(player.getMainHandItem().is(Items.MILK_BUCKET), "milking a sheep with cow_milk should fill the bucket, got " + player.getMainHandItem());

        Sheep trader = helper.spawnWithNoFreeWill(EntityType.SHEEP, 4, 1, 2);
        GeneticProfile trade = ExpressionEngine.buildFromGenes("minecraft:sheep", List.of(GeneCatalog.VILLAGER_TRADE));
        trader.setData(ModAttachments.GENETIC_PROFILE.get(), trade);
        ExpressionEngine.refresh(trader, trade, false);
        helper.assertTrue(trade.isActive(GeneCatalog.VILLAGER_TRADE), "villager_trade should express deterministically");
        ServerPlayer buyer = helper.makeMockServerPlayerInLevel();
        buyer.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        NeoForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(buyer, InteractionHand.MAIN_HAND, trader));
        helper.assertTrue(buyer.containerMenu instanceof MerchantMenu, "empty-hand right click on a trader sheep should open the merchant menu, got " + buyer.containerMenu);
        helper.succeed();
    }

    // 15. bio generator produces FE
    @GameTest(template = TEMPLATE)
    public static void bio_generator_burns_fuel(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, ModBlocks.BIO_GENERATOR.get());
        BioGeneratorBlockEntity gen = helper.getBlockEntity(pos);
        gen.getRawInventory().setStackInSlot(0, com.genecore.items.ProteinStacks.of("crystal_nucleation_enzyme", 1));
        tickMachine(gen, 802);
        helper.assertTrue(gen.getEnergyStorage().getEnergyStored() == 7200, "protein (120 ticks x 60 FE) should produce 7200 FE, got " + gen.getEnergyStorage().getEnergyStored());
        helper.assertTrue(gen.getRawInventory().getStackInSlot(0).isEmpty(), "fuel should be consumed");
        helper.assertTrue(gen.getStatus() == MachineStatus.IDLE, "generator should be idle after burning out, got " + gen.getStatus());
        helper.succeed();
    }

    // 16. bio generator pushes FE into an adjacent machine and the machine completes its cycle with it
    @GameTest(template = TEMPLATE)
    public static void generator_powers_adjacent_machine(GameTestHelper helper) {
        BlockPos genPos = new BlockPos(2, 1, 2);
        BlockPos pcrPos = new BlockPos(3, 1, 2);
        helper.setBlock(genPos, ModBlocks.BIO_GENERATOR.get());
        helper.setBlock(pcrPos, ModBlocks.PCR_CYCLER.get());
        BioGeneratorBlockEntity gen = helper.getBlockEntity(genPos);
        PcrCyclerBlockEntity pcr = helper.getBlockEntity(pcrPos);
        pcr.getRawInventory().setStackInSlot(0, com.genecore.items.DnaStacks.ofGene(GeneCatalog.CHICKEN_FEATHER, "gametest", "", ""));
        pcr.getRawInventory().setStackInSlot(1, new ItemStack(ModItems.PCR_PRIMER.get()));
        pcr.getRawInventory().setStackInSlot(2, new ItemStack(ModItems.POLYMERASE.get()));
        pcr.getRawInventory().setStackInSlot(3, new ItemStack(ModItems.BUFFER.get()));
        gen.getRawInventory().setStackInSlot(0, com.genecore.items.ProteinStacks.of("crystal_nucleation_enzyme", 2));
        for (int i = 0; i < 300; i++) {
            gen.serverTick();
            pcr.serverTick();
        }
        // 300 generator ticks: 2 x (1 ignite tick + 120 burning ticks) = 2 x 7200 = 14400 FE produced;
        // PCR consumes 240 x 60 = 14400 FE and finishes with an empty buffer.
        helper.assertTrue(pcr.getEnergyStorage().getEnergyStored() == 0, "adjacent PCR should consume all generator energy (expect 0), got " + pcr.getEnergyStorage().getEnergyStored());
        ItemStack out = pcr.getRawInventory().getStackInSlot(4);
        helper.assertTrue(out.is(ModItems.DNA_SAMPLE_TUBE.get()), "PCR should finish using generator power, status=" + pcr.getStatus() + " out=" + out);
        helper.assertTrue(GeneCatalog.CHICKEN_FEATHER.equals(GeneCoreStacks.geneOf(out)), "PCR fragment should carry chicken_feather");
        helper.assertTrue(gen.getEnergyStorage().getEnergyStored() == 0, "generator should push all produced energy to its neighbour, got " + gen.getEnergyStorage().getEnergyStored());
        helper.succeed();
    }

    // 17. Stage 3: six core genes, conflict, attributes and inheritance (compile-checked;
    // executed only in the final unified GameTest run).
    @GameTest(template = TEMPLATE)
    public static void stage3_core_genes_expression_and_inheritance(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Chicken carrier = helper.spawnWithNoFreeWill(EntityType.CHICKEN, 2, 1, 2);
        GeneticProfile profile = ExpressionEngine.buildFromGenes("minecraft:chicken", List.of(
                GeneCatalog.CRYSTAL, GeneCatalog.GLOW, GeneCatalog.GIANT,
                GeneCatalog.ARMOR, GeneCatalog.SPIKE, GeneCatalog.SWIFT));
        helper.assertTrue(profile.size() == 6, "genotype should keep all six core genes, got " + profile.size());
        double baseHealth = carrier.getAttribute(Attributes.MAX_HEALTH).getBaseValue();
        double baseSpeed = carrier.getAttribute(Attributes.MOVEMENT_SPEED).getBaseValue();
        ExpressionEngine.refresh(carrier, profile, false);
        helper.assertTrue(profile.isActive(GeneCatalog.CRYSTAL), "crystal should express");
        helper.assertTrue(profile.isActive(GeneCatalog.GLOW), "glow should express alongside crystal");
        helper.assertTrue(profile.isActive(GeneCatalog.GIANT), "giant should express");
        helper.assertTrue(profile.isActive(GeneCatalog.ARMOR), "armor should express");
        helper.assertTrue(profile.isActive(GeneCatalog.SPIKE), "spike should express alongside armor");
        helper.assertFalse(profile.isActive(GeneCatalog.SWIFT), "swift must be suppressed while armor is active");
        helper.assertTrue(Math.abs(carrier.getAttributeValue(Attributes.MAX_HEALTH) - baseHealth * 1.5) < 1.0E-4,
                "giant should add 50% max health, base=" + baseHealth + " now=" + carrier.getAttributeValue(Attributes.MAX_HEALTH));
        helper.assertTrue(carrier.getAttributeValue(Attributes.ARMOR) >= 10.0,
                "armor + spike should add at least 10 armor, got " + carrier.getAttributeValue(Attributes.ARMOR));

        Chicken swiftOnly = helper.spawnWithNoFreeWill(EntityType.CHICKEN, 3, 1, 2);
        GeneticProfile swiftProfile = ExpressionEngine.buildFromGenes("minecraft:chicken",
                List.of(GeneCatalog.SWIFT));
        ExpressionEngine.refresh(swiftOnly, swiftProfile, false);
        helper.assertTrue(swiftProfile.isActive(GeneCatalog.SWIFT), "swift should express when no conflicting armor is active");
        helper.assertTrue(swiftOnly.getAttributeValue(Attributes.MOVEMENT_SPEED) > baseSpeed * 1.25,
                "swift should raise movement speed by 30%, base=" + baseSpeed + " now=" + swiftOnly.getAttributeValue(Attributes.MOVEMENT_SPEED));

        GeneticProfile parentA = ExpressionEngine.buildFromGenes("minecraft:chicken",
                List.of(GeneCatalog.ARMOR, GeneCatalog.CRYSTAL));
        GeneticProfile parentB = ExpressionEngine.buildFromGenes("minecraft:chicken",
                List.of(GeneCatalog.SWIFT, GeneCatalog.GLOW));
        boolean sawAnyChildGene = false;
        for (int i = 0; i < 120; i++) {
            Chicken child = EntityType.CHICKEN.create(level);
            helper.assertTrue(child != null, "could not create chicken child entity");
            GeneticProfile childProfile = ExpressionEngine.inherit(parentA, parentB, child);
            for (String geneId : childProfile.allGeneIds()) {
                Gene gene = GeneCatalog.get(geneId);
                helper.assertTrue(gene != null && gene.isCompatibleWith("minecraft:chicken"),
                        "child gene must be compatible with chicken: " + geneId);
            }
            if (childProfile.size() > 0) {
                sawAnyChildGene = true;
            }
            // Stage 30: deterministic conflict resolution still allows at most one suppressed
            // conflicting allele in the genotype, but it must never express both armor and swift.
            com.genecore.foundation.expression.ExpressionResult childExpr =
                    com.genecore.foundation.animal.AnimalData.deriveExpression("minecraft:chicken",
                            childProfile.genome(), "ADULT", 1.0f, "", 1);
            helper.assertFalse(childExpr.hasGene(GeneCatalog.ARMOR) && childExpr.hasGene(GeneCatalog.SWIFT),
                    "conflict rule must never express both armor and swift in one child");
        }
        helper.assertTrue(sawAnyChildGene, "advanced inheritance should transmit at least some parental genes");
        helper.succeed();
    }

}

