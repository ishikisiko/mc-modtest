package com.example.yuanxian.client.combat;

import com.example.yuanxian.client.cultivation.motion.ClientMeditationMotion;
import com.example.yuanxian.client.cultivation.motion.MeditationPose;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.item.ModItems;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** 独立骨架只借用本地皮肤，不改玩家实体、手持物、PAL 控制器或摄像机。 */
final class TechniqueActor {
    private static final int LIGHT = 0xf000f0;
    private final PlayerModel<AbstractClientPlayer> body;
    private final boolean slim;
    private final ItemStack weapon;
    private final FirstPersonSwing swing;
    private final boolean paired;
    private NpcEntity instructor;
    NpcCombatPresentation.Pose attack;
    ClientDefense.Pose defense;

    void instructor(NpcEntity npc) {
        instructor = npc;
        npc.setItemSlot(EquipmentSlot.MAINHAND, weapon);
        npc.setCombatEngaged(true);
    }

    TechniqueActor(String family) {
        slim = Minecraft.getInstance().player.getSkin().model() == PlayerSkin.Model.SLIM;
        var mesh = PlayerModel.createMesh(CubeDeformation.NONE, slim);
        body = new PlayerModel<>(LayerDefinition.create(mesh, 64, 64).bakeRoot(), slim);
        body.young = false;
        weapon = switch (family) {
            case "sword" -> new ItemStack(ModItems.QINGFENG_SWORD.get());
            case "spear" -> new ItemStack(ModItems.LINGXIAO_SPEAR.get());
            case "fist" -> new ItemStack(ModItems.XUANTIE_GAUNTLET.get());
            default -> ItemStack.EMPTY;
        };
        swing = FirstPersonSwingResources.forStack(weapon).map(rig -> rig.swing()).orElse(null);
        paired = family.equals("fist") && swing != null;
    }

    void reset() {
        attack = null;
        defense = null;
        body.body.resetPose();
        body.head.resetPose();
        body.leftArm.resetPose();
        body.rightArm.resetPose();
        body.leftLeg.resetPose();
        body.rightLeg.resetPose();
    }

    void meditate(double tick) {
        var motion = ClientMeditationMotion.definition();
        MeditationPose.sample(motion, 1, tick, slim).apply(body, motion);
    }

    void defend(ClientDefense.Pose pose) {
        defense = pose;
        ClientDefense.apply(body, pose);
        body.rightLeg.xRot = -.36f * pose.weight();
        body.leftLeg.xRot = .36f * pose.weight();
        body.head.xRot = -pose.lean() * pose.weight() * .5f;
    }

    void perform(RealmArtPoses.Pose pose) {
        if (pose == null) return;
        body.body.xRot = pose.lean() * .25f * Mth.DEG_TO_RAD;
        body.body.yRot = -pose.twist() * Mth.DEG_TO_RAD;
        body.head.xRot = -pose.lean() * .3f * Mth.DEG_TO_RAD;
        body.rightArm.xRot = pose.right() * Mth.DEG_TO_RAD;
        body.leftArm.xRot = pose.left() * Mth.DEG_TO_RAD;
        body.rightArm.zRot = -pose.rightRoll() * Mth.DEG_TO_RAD;
        body.leftArm.zRot = -pose.leftRoll() * Mth.DEG_TO_RAD;
        body.rightLeg.xRot = pose.rightLeg() * Mth.DEG_TO_RAD;
        body.leftLeg.xRot = pose.leftLeg() * Mth.DEG_TO_RAD;
    }

    void strike(ResourceLocation move, double tick, double contact) {
        if (instructor != null) attack = new NpcCombatPresentation.Pose(move.getPath(), (float) tick, 0);
        float lift = (float) Math.clamp(tick / Math.max(1, contact), 0, 1);
        float reach = (float) Math.clamp(1 - Math.abs(tick - contact) / 6, 0, 1);
        float hold = (float) Math.clamp(1 - (tick - contact) / 9, 0, 1);
        body.rightArm.xRot = -1.5f * lift * hold;
        body.leftArm.xRot = -.95f * lift * hold;
        body.rightArm.zRot = .54f * hold * (1 - reach);
        body.leftArm.zRot = -.41f * hold;
        body.body.xRot = .23f * reach;
        body.rightLeg.xRot = .28f * reach;
        body.leftLeg.xRot = -.33f * reach;
        if (swing == null) return;
        for (var clip : swing.moves()) {
            if (!clip.id().equals(move)) continue;
            var pose = clip.sample((float) tick);
            body.rightArm.xRot = (-59 - pose.lift() * .7f) * Mth.DEG_TO_RAD;
            body.rightArm.yRot = pose.sweep() * Mth.DEG_TO_RAD;
            body.rightArm.zRot = pose.plane() * .48f * Mth.DEG_TO_RAD;
            body.body.yRot = pose.twist() * .5f * Mth.DEG_TO_RAD;
            body.leftArm.xRot -= pose.offHandHold() * .54f;
            return;
        }
    }

    void draw(GuiGraphics g, float scale, int tint, boolean armed) {
        var mc = Minecraft.getInstance();
        var poses = g.pose();
        var buffers = g.bufferSource();
        if (instructor != null) {
            // 身法残影由同一条位移轨迹绘制，不重复提交不透明的人物模型。
            if (tint == -1) {
                mc.getEntityRenderDispatcher().getRenderer(instructor).render(instructor, 0, 0, poses, buffers, LIGHT);
            }
            return;
        }
        body.hat.copyFrom(body.head);
        body.jacket.copyFrom(body.body);
        body.leftSleeve.copyFrom(body.leftArm);
        body.rightSleeve.copyFrom(body.rightArm);
        body.leftPants.copyFrom(body.leftLeg);
        body.rightPants.copyFrom(body.rightLeg);
        poses.pushPose();
        try {
            poses.scale(scale, -scale, -scale);
            poses.translate(0, -1.5, 0);
            body.renderToBuffer(poses, buffers.getBuffer(RenderType.entityTranslucent(mc.player.getSkin().texture())),
                    LIGHT, OverlayTexture.NO_OVERLAY, tint);
            if (!armed || weapon.isEmpty()) return;
            if (paired) {
                var model = PairedWeapons.model(weapon, mc.player, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND);
                for (var side : HumanoidArm.values()) {
                    poses.pushPose();
                    (side == HumanoidArm.RIGHT ? body.rightArm : body.leftArm).translateAndRotate(poses);
                    poses.mulPose(WornGauntletPose.itemOnArm(side, slim, swing.weapon().gripCenter()));
                    PairedWeapons.renderModel(weapon, model, side == HumanoidArm.LEFT, poses, buffers, LIGHT, OverlayTexture.NO_OVERLAY);
                    poses.popPose();
                }
            } else {
                body.translateToHand(HumanoidArm.RIGHT, poses);
                poses.mulPose(Axis.XP.rotationDegrees(-90));
                poses.mulPose(Axis.YP.rotationDegrees(180));
                poses.translate(1 / 16.0, .125, -.625);
                mc.getItemRenderer().renderStatic(weapon, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, LIGHT,
                        OverlayTexture.NO_OVERLAY, poses, buffers, mc.level, 0);
            }
        } finally {
            poses.popPose();
        }
    }
}
