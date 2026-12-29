package com.example.yuanxian.client.immortal;

import com.example.yuanxian.client.cultivation.motion.MeditationPart;
import com.example.yuanxian.client.cultivation.motion.MeditationWarp;
import com.example.yuanxian.equipment.immortal.ImmortalMeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import javax.annotation.Nullable;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;

/** 玩家、盔甲架和其他人形模型的当前姿势。{@code only} 不为空时只画那一根骨骼。 */
final class ImmortalHumanoidRig implements ImmortalMeshRenderer.Rig {
    private final HumanoidModel<?> model;
    @Nullable private final String only;
    private ImmortalSkirt skirt;

    ImmortalHumanoidRig(HumanoidModel<?> model, @Nullable String only) { this.model = model; this.only = only; }

    @Override public boolean includes(String bone) { return only == null || only.equals(bone); }

    @Override public void bind(PoseStack poses, String bone) {
        // 幼体的整体缩放不在 ModelPart 里，按 AgeableListModel 的做法补上。
        if (model.young) {
            if (bone.equals("head")) { poses.scale(.75f, .75f, .75f); poses.translate(0, 1, 0); }
            else { poses.scale(.5f, .5f, .5f); poses.translate(0, 1.5f, 0); }
        }
        if (!ImmortalMeshData.SKIRTS.contains(bone)) { part(bone).translateAndRotate(poses); return; }
        if (skirt == null) skirt = ImmortalSkirt.of(model.body, ImmortalSkirt.WAIST, model.rightLeg, model.leftLeg, 1, 1);
        skirt.apply(poses, bone);
    }

    @Override public MeditationWarp warp(String bone) {
        return !ImmortalMeshData.SKIRTS.contains(bone) && (Object) part(bone) instanceof MeditationPart posed
                ? posed.yuanxian$meditationWarp() : null;
    }

    private ModelPart part(String bone) {
        return switch (bone) {
            case "head" -> model.head;
            case "body" -> model.body;
            case "right_arm" -> model.rightArm;
            case "left_arm" -> model.leftArm;
            case "right_leg" -> model.rightLeg;
            case "left_leg" -> model.leftLeg;
            default -> throw new IllegalArgumentException("未知骨骼 " + bone);
        };
    }
}
