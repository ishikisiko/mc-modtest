package com.example.yuanxian.mixin;

import com.example.yuanxian.combat.runtime.CombatGuardService;
import com.example.yuanxian.equipment.immortal.ArmorSetCombat;
import com.example.yuanxian.equipment.immortal.ArmorSetAbilities;
import com.example.yuanxian.equipment.traits.InnateGearCombat;
import com.example.yuanxian.stats.runtime.RealmArmorRuntime;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Slice;

/** The first damage read after vanilla absorption feeds the tracker, health and Post event. */
@Mixin(value = {LivingEntity.class, Player.class}, remap = false)
public abstract class ArmorSetFinalDamageMixin {
    @ModifyArg(method = "actuallyHurt(Lnet/minecraft/world/damagesource/DamageSource;F)V",
            at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/common/damagesource/DamageContainer;setReduction(Lnet/neoforged/neoforge/common/damagesource/DamageContainer$Reduction;F)V",
                    ordinal = 1, remap = false), index = 1, require = 1)
    private float yuanxian$settlementAlreadyAbsorbed(float absorbed) {
        if (absorbed <= 0) return absorbed;
        var frame = RealmArmorRuntime.currentContainer((LivingEntity) (Object) this);
        return frame != null && (ArmorSetAbilities.settlement(frame.getSource()) || InnateGearCombat.settlement(frame.getSource())) ? 0 : absorbed;
    }

    @Redirect(method = "actuallyHurt(Lnet/minecraft/world/damagesource/DamageSource;F)V",
            slice = @Slice(from = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/common/damagesource/DamageContainer;getReduction(Lnet/neoforged/neoforge/common/damagesource/DamageContainer$Reduction;)F", remap = false)),
            at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/common/damagesource/DamageContainer;getNewDamage()F",
                    ordinal = 0, remap = false),
            require = 1)
    private float yuanxian$finalArmorSetDamage(DamageContainer container) {
        float damage = container.getNewDamage();
        var target = (LivingEntity) (Object) this;
        float finalDamage = InnateGearCombat.settlement(container.getSource()) ? damage
                : InnateGearCombat.finalDamage(target, container.getSource(), ArmorSetCombat.finalDamage(target, container.getSource(), damage));
        finalDamage = CombatGuardService.limitHealthLoss(target, container, finalDamage);
        if (finalDamage != damage) container.setNewDamage(finalDamage);
        return finalDamage;
    }
}
