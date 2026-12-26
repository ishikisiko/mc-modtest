package com.example.yuanxian.client.entity.npc;

import com.example.yuanxian.client.entity.beast.BeastModelFile;
import com.example.yuanxian.client.entity.beast.BeastSurfaceMesh;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.jetbrains.annotations.Nullable;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.entity.tactics.MotionCue;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** Generated humanoid rig. An attack owns its bones; guard locomotion retains planted-foot walking. */
public class NpcModel<T extends NpcEntity> extends HierarchicalModel<T> {
    /** Limb swing amount times this is the walk clip's weight (capped at 1). */
    static final float WALK_SCALE = 2.5F;

    private final ModelPart root;
    @Nullable private final BeastSurfaceMesh surface;
    private final Map<String, ModelPart> bones;
    private final ModelPart lookBone;
    private final float maxYawDegrees;
    private final float maxPitchDegrees;
    private final AnimationDefinition idle;
    private final AnimationDefinition walk;
    private final float walkRate;
    private final float modelScale;
    private final BeastModelFile modelFile;
    private final Map<String, AnimationDefinition> combatClips;
    private final Map<String, String> parents = new java.util.HashMap<>();
    private final org.joml.Vector3f animationScratch = new org.joml.Vector3f();

    /** {@code walkRate}: the {@code animateWalk} rate that keeps the walk clip's planted foot still. */
    public NpcModel(ModelPart root, BeastModelFile modelFile, AnimationDefinition idle, AnimationDefinition walk,
            float walkRate, Map<String, AnimationDefinition> combatClips, @Nullable BeastSurfaceMesh surface) {
        this.root = root;
        this.modelFile = modelFile;
        this.surface = surface;
        this.bones = modelFile.bonesOf(root);
        this.lookBone = bones.get(modelFile.look().bone());
        this.maxYawDegrees = modelFile.look().maxYaw();
        this.maxPitchDegrees = modelFile.look().maxPitch();
        this.idle = idle;
        this.walk = walk;
        this.walkRate = walkRate;
        this.modelScale = modelFile.scale();
        this.combatClips = combatClips;
        modelFile.bones().forEach(bone -> parents.put(bone.name(), bone.parent()));
    }

    public float modelScale() { return modelScale; }
    public BeastModelFile modelFile() { return modelFile; }

    /** Walk the authored bone hierarchy; hand offsets are generated from the hand cube centre. */
    public void applyGrip(com.mojang.blaze3d.vertex.PoseStack poses, String name) {
        String parent = parents.get(name);
        if (parent != null && !parent.isEmpty()) applyGrip(poses, parent);
        ModelPart part = bones.get(name);
        if (part != null) part.translateAndRotate(poses);
    }

    @Override
    public void renderToBuffer(PoseStack poses, VertexConsumer out, int light, int overlay, int color) {
        super.renderToBuffer(poses, out, light, overlay, color);
        if (surface == null || !root.visible) return;
        for (var part : surface.parts()) {
            poses.pushPose();
            root.translateAndRotate(poses);
            applyGrip(poses, part.bone());
            part.render(poses, out, light, overlay, color);
            poses.popPose();
        }
    }

    @Override
    public ModelPart root() {
        return root;
    }

    /**
     * Bones by their model-file name. Vanilla's lookup short-cuts {@code "root"} to the mesh root,
     * which would send a bone named {@code root} to the wrong pivot.
     */
    @Override
    public Optional<ModelPart> getAnyDescendantWithName(String name) {
        return Optional.ofNullable(bones.get(name));
    }

    @Override
    public void setupAnim(T npc, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        var combat = com.example.yuanxian.client.combat.NpcCombatPresentation.pose(npc, ageInTicks - npc.tickCount);
        var defense = com.example.yuanxian.client.combat.ClientDefense.pose(npc, ageInTicks - npc.tickCount, combat != null);
        if (defense != null) {
            animateWalk(walk, limbSwing, limbSwingAmount, walkRate, WALK_SCALE);
            float k = defense.weight() * Mth.RAD_TO_DEG;
            rotate("root", defense.lean() * k, defense.twist() * k, defense.roll() * k);
            rotate("arm_right", defense.right() * k, -.3F * k, defense.spread() * k);
            rotate("arm_left", defense.left() * k, .3F * k, -defense.spread() * k);
            return;
        }
        if (combat != null) {
            var pose = com.example.yuanxian.client.combat.RealmArtPoses.at(combat.clip(), combat.ticks());
            if (pose != null) {
                rotate("root", pose.lean() * .25F, -pose.twist(), 0);
                rotate("head", -pose.lean() * .3F, 0, 0);
                rotate("arm_right", pose.right(), -pose.rightRoll() * .14F, -pose.rightRoll());
                rotate("arm_left", pose.left(), -pose.leftRoll() * .14F, -pose.leftRoll());
                rotate("forearm_right", -.13F * Math.abs(pose.right()), 0, 0);
                rotate("forearm_left", -.13F * Math.abs(pose.left()), 0, 0);
                rotate("leg_right", pose.rightLeg(), 0, 0);
                rotate("leg_left", pose.leftLeg(), 0, 0);
                return;
            }
        }
        if (combat != null && combatClips.containsKey(combat.clip())) {
            net.minecraft.client.animation.KeyframeAnimations.animate(this, combatClips.get(combat.clip()),
                    (long) (combat.ticks() * 50), 1, animationScratch);
            return;
        }
        if (npc.combatEngaged()) {
            String ready = com.example.yuanxian.client.combat.NpcHeldWeapon.readyClip(npc);
            long cue = npc.motionCue();
            float progress = MotionCue.progress(cue, npc.level().getGameTime(), ageInTicks - npc.tickCount);
            AnimationDefinition posture = cue == 0 || progress >= 1 ? null : combatClips.get(MotionCue.kind(cue).clip());
            Map<String, net.minecraft.client.model.geom.PartPose> locomotion = new java.util.HashMap<>();
            if (limbSwingAmount > 0 && posture == null) {
                animateWalk(walk, limbSwing, limbSwingAmount, walkRate, WALK_SCALE);
                bones.forEach((name, bone) -> {
                    if (name.equals("root") || name.startsWith("leg_") || name.startsWith("skirt_")
                            || name.startsWith("vest_front") || name.equals("vest_back")
                            || name.equals("sash") || name.equals("pendant")) locomotion.put(name, bone.storePose());
                });
                root.getAllParts().forEach(ModelPart::resetPose);
            }
            net.minecraft.client.animation.KeyframeAnimations.animate(this, combatClips.getOrDefault(ready, idle),
                    (long) (ageInTicks * 50), 1, animationScratch);
            locomotion.forEach((name, pose) -> bones.get(name).loadPose(pose));
            if (posture != null) {
                net.minecraft.client.animation.KeyframeAnimations.animate(this, posture,
                        (long) (progress * 1000), 1, animationScratch);
            }
            if (npc instanceof com.example.yuanxian.entity.npc.RidgeReaverEntity reaver && reaver.guarding()) {
                bones.get("arm_right").xRot=-1.1F; bones.get("forearm_right").xRot=-.9F;
            }
            return;
        }
        lookBone.yRot += Mth.clamp(netHeadYaw, -maxYawDegrees, maxYawDegrees) * Mth.DEG_TO_RAD;
        lookBone.xRot += Mth.clamp(headPitch, -maxPitchDegrees, maxPitchDegrees) * Mth.DEG_TO_RAD;
        animate(npc.idleAnimationState(), idle, ageInTicks);
        animateWalk(walk, limbSwing, limbSwingAmount, walkRate, WALK_SCALE);
    }
    private void rotate(String bone, float pitch, float yaw, float roll) {
        var part = bones.get(bone);
        if (part == null) return;
        part.xRot += pitch * Mth.DEG_TO_RAD;
        part.yRot += yaw * Mth.DEG_TO_RAD;
        part.zRot += roll * Mth.DEG_TO_RAD;
    }
}
