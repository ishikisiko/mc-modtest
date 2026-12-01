package com.example.yuanxian.mixin;

import com.example.yuanxian.equipment.immortal.ArmorSetRules;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(value = Attributes.class, remap = false)
public abstract class ArmorAttributeLimitsMixin {
    @ModifyArgs(method = "<clinit>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/attributes/RangedAttribute;<init>(Ljava/lang/String;DDD)V",
            remap = false), require = 2)
    private static void yuanxian$equipmentArmorLimits(Args args) {
        String description = args.get(0);
        switch (description) {
            case "attribute.name.generic.armor" -> args.set(3, (double) ArmorSetRules.curve().armorLimit());
            case "attribute.name.generic.armor_toughness" -> args.set(3, (double) ArmorSetRules.curve().toughnessLimit());
            default -> { }
        }
    }
}
