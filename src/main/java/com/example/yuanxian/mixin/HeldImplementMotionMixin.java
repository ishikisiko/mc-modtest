package com.example.yuanxian.mixin;

import com.example.yuanxian.client.combat.ClientImplementMotion;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemRenderer.class)
public abstract class HeldImplementMotionMixin {
    @Unique private LivingEntity yuanxian$holder;

    @WrapOperation(method = "renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;"
            + "Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;III)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/ItemRenderer;render("
                    + "Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Z"
                    + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;"
                    + "IILnet/minecraft/client/resources/model/BakedModel;)V"))
    private void yuanxian$withHolder(ItemRenderer renderer, ItemStack stack, ItemDisplayContext context,
                                     boolean left, PoseStack poses, MultiBufferSource buffers, int light, int overlay,
                                     BakedModel model, Operation<Void> original, @Local(argsOnly = true) LivingEntity holder) {
        LivingEntity previous = yuanxian$holder;
        yuanxian$holder = holder;
        try {
            original.call(renderer, stack, context, left, poses, buffers, light, overlay, model);
        } finally {
            yuanxian$holder = previous;
        }
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"))
    private void yuanxian$drawOnItem(ItemStack stack, ItemDisplayContext context, boolean left, PoseStack poses,
                                     MultiBufferSource buffers, int light, int overlay, BakedModel model, CallbackInfo ci) {
        if (yuanxian$holder == null || !(context.firstPerson() || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND)) return;
        HumanoidArm side = left ? HumanoidArm.LEFT : HumanoidArm.RIGHT;
        InteractionHand hand = side == yuanxian$holder.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        ClientImplementMotion.renderHeld(stack, yuanxian$holder, hand, context.firstPerson(), poses, buffers);
    }
}
