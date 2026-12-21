package com.example.yuanxian.mixin;

import com.example.yuanxian.quickuse.QuickUseRuntime;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Inventory.class)
public abstract class QuickSlotPickupMixin {
    @ModifyExpressionValue(method = {
            "addResource(Lnet/minecraft/world/item/ItemStack;)I",
            "add(ILnet/minecraft/world/item/ItemStack;)Z",
            "placeItemBackInInventory(Lnet/minecraft/world/item/ItemStack;Z)V"
    }, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;getFreeSlot()I"),
            require = 3, allow = 3)
    private int yuanxian$skipReservedSlots(int vanilla, @Local(argsOnly = true) ItemStack incoming) {
        return QuickUseRuntime.pickupSlot((Inventory) (Object) this, incoming, vanilla);
    }
}
