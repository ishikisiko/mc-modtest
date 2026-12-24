package com.example.yuanxian.client.immortal;

import com.example.yuanxian.client.combat.ImmortalArmPoseBridge.ArmPose;
import com.example.yuanxian.client.entity.beast.BeastModelFile;
import com.example.yuanxian.client.entity.beast.BeastModelFile.Bone;
import com.example.yuanxian.client.entity.npc.NpcModel;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 仙衣使用人物自己的腰、肩、肘和握点。半尺寸骨架的原点和身长随外观变化。 */
public final class NpcArmorLayer<T extends NpcEntity> extends RenderLayer<T, NpcModel<T>> {
    public NpcArmorLayer(RenderLayerParent<T, NpcModel<T>> parent) { super(parent); }

    public static boolean complete(NpcEntity npc) {
        return ImmortalArmorLayer.wearing(npc).size() == 4;
    }

    /** 留下原头脸、头发及手掌，移除外袍、裙摆、鞋和原袖。所有动画骨骼仍然存在。 */
    public static BeastModelFile underArmor(BeastModelFile source) {
        var result = new ArrayList<Bone>();
        var keep = new HashSet<>(List.of("head", "hair_back"));
        for (var bone : source.bones()) {
            if (keep.contains(bone.parent())) keep.add(bone.name());
            var cubes = bone.cubes();
            if (bone.name().startsWith("forearm_") && !cubes.isEmpty()) cubes = List.of(cubes.getLast());
            else if (!keep.contains(bone.name())) cubes = List.of();
            result.add(new Bone(bone.name(), bone.parent(), bone.pivot(), bone.rotation(), cubes));
        }
        return new BeastModelFile(source.id(), source.textureWidth(), source.textureHeight(), source.look(),
                source.shadowRadius(), source.scale(), null, result);
    }

    @Override public void render(PoseStack poses, MultiBufferSource buffers, int light, T npc, float limbSwing,
            float limbAmount, float partialTick, float age, float headYaw, float headPitch) {
        if (npc.isInvisible()) return;
        var pieces = ImmortalArmorLayer.wearing(npc);
        if (pieces.isEmpty()) return;
        var model = getParentModel();
        float pixel = 1 / model.modelScale();
        var head = bone(model, "head");
        float crownHeight = -head.cubes().getFirst().origin().y() / 8;
        float torso = -head.pivot().y();
        float leg = -bone(model, "body").pivot().y();
        for (String name : List.of("head", "body", "right_leg", "left_leg")) {
            poses.pushPose();
            if (name.equals("head")) {
                model.applyGrip(poses, "head");
                poses.scale(pixel, crownHeight, pixel);
            } else if (name.equals("body")) {
                model.applyGrip(poses, "body");
                poses.translate(0, -torso / 16, 0);
                poses.scale(pixel, torso / 12, pixel);
            } else {
                model.applyGrip(poses, name.equals("right_leg") ? "leg_right" : "leg_left");
                poses.scale(pixel, leg / 12, pixel);
            }
            ImmortalMeshRenderer.draw(pieces, null, poses, buffers, light, 0, false, 0, name);
            poses.popPose();
        }
        var arms = new ImmortalArmDraw(Map.of(
                "right_arm", sleeve(model, "right", pixel), "left_arm", sleeve(model, "left", pixel)));
        ImmortalMeshRenderer.draw(pieces, null, poses, buffers, light, 0, false, 0, null, arms);
    }

    private static Bone bone(NpcModel<?> model, String name) {
        return model.modelFile().bones().stream().filter(part -> part.name().equals(name)).findFirst().orElseThrow();
    }

    private static ImmortalArmDeformation sleeve(NpcModel<?> model, String side, float pixel) {
        PoseStack poses = new PoseStack();
        model.applyGrip(poses, "arm_" + side);
        var upper = new Quaternionf().setFromNormalized(poses.last().normal());
        var shoulder = poses.last().pose().transformPosition(new Vector3f(0, -2 * pixel / 16, 0));
        var forearm = "forearm_" + side;
        model.getAnyDescendantWithName(forearm).orElseThrow().translateAndRotate(poses);
        var lower = new Quaternionf().setFromNormalized(poses.last().normal());
        var elbow = poses.last().pose().getTranslation(new Vector3f());
        var hand = bone(model, forearm).cubes().getLast();
        var wrist = poses.last().pose().transformPosition(new Vector3f(0, hand.origin().y() / 16, 0));
        return new ImmortalArmDeformation(new ArmPose(shoulder, elbow, wrist, upper, lower, lower, pixel),
                false, side.equals("right"));
    }
}
