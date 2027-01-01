package com.genecore.entities;

import com.genecore.registry.ModEntities;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.Level;

/**
 * Emberback boar: inherits vanilla pig AI (rooting, follow parent, breed with carrots/potatoes/
 * beetroot) with a custom boar model, tusks and ember back ridge.
 *
 * <p>In addition to the inherited pig goals it is a neutral wild boar: it does not start fights,
 * but when attacked it stops fleeing, targets its attacker (and alerts nearby boars) and gores
 * back with a melee attack. Damage is 4.0 per hit, referencing modded wild boars (Hunt OG wild
 * boar: 4 damage per hit; More Creatures and Weapons wild boar: 2.5/3/4.5 by difficulty).</p>
 */
public class EmberbackBoarEntity extends Pig {
    /** Base melee damage per gore hit (Normal difficulty reference value from modded wild boars). */
    public static final double ATTACK_DAMAGE = 4.0D;

    public EmberbackBoarEntity(EntityType<? extends EmberbackBoarEntity> entityType, Level level) {
        super(entityType, level);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        // Remove the pig panic-flee reaction so a hurt boar fights back instead of running away.
        this.goalSelector.removeAllGoals(goal -> goal instanceof PanicGoal);
        // Priority 2 sits below FloatGoal and above BreedGoal/TemptGoal: combat interrupts chores.
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.25D, true));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this).setAlertOthers());
    }

    @Override
    public EmberbackBoarEntity getBreedOffspring(ServerLevel level, AgeableMob otherParent) {
        EmberbackBoarEntity baby = ModEntities.EMBERBACK_BOAR.get().create(level);
        if (baby != null) {
            baby.setBaby(true);
        }
        return baby;
    }
}
