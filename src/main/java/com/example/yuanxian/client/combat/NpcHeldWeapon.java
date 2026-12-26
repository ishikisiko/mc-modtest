package com.example.yuanxian.client.combat;

import com.example.yuanxian.client.entity.npc.NpcModel;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The generated NPC grip supplies orientation; the weapon contract supplies grip and scale. */
public final class NpcHeldWeapon {
    private NpcHeldWeapon() {}
    public static String readyClip(LivingEntity npc) {
        var family = FirstPersonSwingResources.forStack(npc.getMainHandItem()).flatMap(rig -> rig.weapon().family());
        return switch (family.orElse("")) {
            case "spear" -> "spear_ready";
            case "fist" -> "fist_ready";
            default -> "sword_ready";
        };
    }

    public static void render(NpcEntity npc, NpcModel<?> body, PoseStack poses, MultiBufferSource buffers, int light) {
        var stack = npc.getMainHandItem();
        var rig = FirstPersonSwingResources.forStack(stack).orElse(null);
        if (rig == null || stack.isEmpty() || CombatWorldTrails.swordAway(npc,
                Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false))) return;
        var context = ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        if (rig.weapon().paired() && rig.weapon().family().filter("fist"::equals).isPresent()) {
            var model = PairedWeapons.model(stack, npc, context);
            for (var hand : HumanoidArm.values()) {
                boolean left = hand == HumanoidArm.LEFT;
                if (left && !npc.getOffhandItem().isEmpty()) continue;
                poses.pushPose();
                body.applyGrip(poses, left ? "grip_left" : "grip_right");
                poses.mulPose(WornGauntletPose.itemOnGrip(hand, body.modelScale(), rig.swing().weapon().gripCenter()));
                PairedWeapons.renderModel(stack, model, left, poses, buffers, light, OverlayTexture.NO_OVERLAY);
                poses.popPose();
            }
            return;
        }
        var renderer = Minecraft.getInstance().getItemRenderer();
        var model = renderer.getModel(stack, npc.level(), npc, npc.getId());
        PoseStack scratch = new PoseStack();
        model.applyTransform(context, scratch, false);
        Matrix4f display = new Matrix4f(scratch.last().pose());
        float scale = display.getScale(new Vector3f()).y / body.modelScale();
        boolean drawn = npc.combatEngaged() || npc.combatState().contains("move");
        var weapon = rig.swing().weapon();
        Vector3f leftGrip = null;
        if (drawn && weapon.offHandGripCenter().isPresent() && scale > 0) {
            poses.pushPose();
            body.applyGrip(poses, "grip_left");
            leftGrip = poses.last().pose().getTranslation(new Vector3f());
            poses.popPose();
        }
        poses.pushPose();
        body.applyGrip(poses, drawn ? "grip_right" : "sword_stowed");
        if (leftGrip != null) {
            // 短柄枪的箍口更靠近右手。两手拉开时沿枪杆让出握位，右手也不能越过柄尾。
            new Matrix4f(poses.last().pose()).invert().transformPosition(leftGrip);
            float grip = weapon.gripCenter().y;
            float spread = leftGrip.y * 16 / scale;
            float slide = Math.clamp(grip + spread - weapon.handleTop(), 0, grip - weapon.handleBottom());
            poses.translate(0, slide * scale / 16, 0);
        }
        poses.mulPose(FirstPersonWeaponTransform.itemToGrip(weapon, scale, display));
        renderer.render(stack, context, false, poses, buffers, light, OverlayTexture.NO_OVERLAY, model);
        poses.popPose();
    }
}
