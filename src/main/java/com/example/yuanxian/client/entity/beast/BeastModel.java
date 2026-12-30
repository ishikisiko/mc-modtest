package com.example.yuanxian.client.entity.beast;

import com.example.yuanxian.entity.beast.BeastEntity;
import com.example.yuanxian.entity.beast.LotusGuardEntity;
import com.example.yuanxian.entity.beast.HumanBossEntity;
import com.example.yuanxian.entity.beast.FinalBossEntity;
import com.example.yuanxian.entity.beast.NascentBossEntity;
import com.example.yuanxian.entity.beast.ThunderTigerEntity;
import com.example.yuanxian.entity.beast.TombCorpseKingEntity;
import com.example.yuanxian.entity.tactics.MotionCue;
import java.util.Map;
import java.util.Optional;
import java.util.List;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import javax.annotation.Nullable;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.AnimationState;

/**
 * Generic model for any {@link BeastEntity}: the bones of its model file and its keyframe clips.
 * Each frame it resets the pose, turns the model file's {@code look.bone} by the clamped head yaw
 * and pitch, plays every started state of {@link BeastEntity#clipAnimationStates()} with the clip
 * of the same name, and drives {@code animateWalk} with {@link BeastEntity#locomotionClip()}.
 * Clip time is {@link BeastEntity#clipTime}: a hit-stop pauses the clips, and a frozen still shows
 * the server's move tick.
 */
public class BeastModel<T extends BeastEntity> extends HierarchicalModel<T> {
    /** Limb swing amount times this is the clip weight (capped at 1). */
    static final float WALK_SCALE = 2.5F;

    private final ModelPart root;
    private final Map<String, ModelPart> bones;
    private final ModelPart lookBone;
    private final float maxYawDegrees;
    private final float maxPitchDegrees;
    private final Map<String, AnimationDefinition> clips;
    private final org.joml.Vector3f motionScratch = new org.joml.Vector3f();
    private final BeastGait.Rates gait;
    @Nullable private FieldAnimation fieldAnimation;
    @Nullable private final BeastSurfaceMesh surfaceMesh;
    private final Map<String, List<ModelPart>> surfaceChains;
    private BeastSurfaceMesh.Detail detail;

    /** {@code gait}: the {@code animateWalk} rates that keep the walk and run clips' feet planted. */
    public BeastModel(ModelPart root, BeastModelFile modelFile, Map<String, AnimationDefinition> clips, BeastGait.Rates gait) {
        this(root, modelFile, clips, gait, null);
    }

    public BeastModel(ModelPart root, BeastModelFile modelFile, Map<String, AnimationDefinition> clips,
            BeastGait.Rates gait, @Nullable BeastSurfaceMesh surfaceMesh) {
        this.root = root;
        this.bones = modelFile.bonesOf(root);
        this.lookBone = bones.get(modelFile.look().bone());
        this.maxYawDegrees = modelFile.look().maxYaw();
        this.maxPitchDegrees = modelFile.look().maxPitch();
        this.clips = Map.copyOf(clips);
        this.gait = gait;
        this.surfaceMesh = surfaceMesh;
        this.detail = surfaceMesh == null ? null : surfaceMesh.near();
        Map<String, List<ModelPart>> chains = new LinkedHashMap<>();
        if (surfaceMesh != null) for (var bone : modelFile.bones()) {
            List<ModelPart> chain = new ArrayList<>();
            if (bone.parent() != null) chain.addAll(chains.get(bone.parent()));
            chain.add(bones.get(bone.name()));
            chains.put(bone.name(), List.copyOf(chain));
        }
        this.surfaceChains = Map.copyOf(chains);
    }

    @Override
    public void renderToBuffer(PoseStack poses, VertexConsumer out, int light, int overlay, int color) {
        if (surfaceMesh == null) {
            super.renderToBuffer(poses, out, light, overlay, color);
            return;
        }
        renderSurface(detail.parts(), poses, out, light, overlay, color);
    }

    boolean hasDistanceLevels() {
        return surfaceMesh != null && surfaceMesh.near() != surfaceMesh.far();
    }

    BeastSurfaceMesh.Detail detail() { return detail; }

    void selectDetail(double distanceSquared) {
        detail = surfaceMesh.atDistanceSquared(distanceSquared);
    }

    void renderGlow(PoseStack poses, VertexConsumer out, int light, int overlay) {
        renderSurface(detail.glow(), poses, out, light, overlay, -1);
    }

    private void renderSurface(List<BeastSurfaceMesh.Part> parts, PoseStack poses, VertexConsumer out,
            int light, int overlay, int color) {
        if (!root.visible) return;
        for (var part : parts) {
            List<ModelPart> chain = surfaceChains.get(part.bone());
            if (!visible(chain)) continue;
            poses.pushPose();
            root.translateAndRotate(poses);
            for (ModelPart bone : chain) bone.translateAndRotate(poses);
            part.render(poses, out, light, overlay, color);
            poses.popPose();
        }
    }

    private static boolean visible(List<ModelPart> chain) {
        for (ModelPart bone : chain) if (!bone.visible) return false;
        return true;
    }

    @Override
    public ModelPart root() {
        return root;
    }

    /** Attachment point of an animated surface joint, in the model's unscaled block coordinates. */
    org.joml.Vector3f socket(String name) {
        PoseStack poses = new PoseStack();
        root.translateAndRotate(poses);
        for (var bone : surfaceChains.get(name)) bone.translateAndRotate(poses);
        return poses.last().pose().getTranslation(new org.joml.Vector3f());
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
    public void setupAnim(T beast, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        boolean field = FieldAnimation.supports(beast);
        if (field && beast.isDeadOrDying() && !(beast instanceof com.example.yuanxian.entity.beast.FieldEncounterBoss)) {
            // Vanilla supplies the fall; this clip folds the limbs against the body.
            var death = clips.get("death");
            if (death != null) net.minecraft.client.animation.KeyframeAnimations.animate(this, death,
                    (long) ((beast.deathTime + ageInTicks - beast.tickCount) * 50), 1, motionScratch);
            return;
        }
        ThunderTigerEntity tiger = beast instanceof ThunderTigerEntity value ? value : null;
        boolean presentation = tiger != null && (tiger.isPresentationShown() || tiger.isHurtShown())
                || beast instanceof LotusGuardEntity lotus && lotus.isPresentationShown()
                || beast instanceof TombCorpseKingEntity king && king.isPresentationShown()
                || beast instanceof FinalBossEntity && (beast.isMoveShown() || beast.isDeadOrDying() || beast.isStaggerShown());
        if (beast instanceof NascentBossEntity boss)
            presentation |= boss.isMoveShown() || boss.down() || boss.isDeadOrDying() || boss.isStaggerShown();
        if (beast instanceof HumanBossEntity boss) {
            presentation |= boss.isPresentationShown() || boss.isMoveShown() || boss.resident();
            if (bones.containsKey("carried_sword")) bones.get("carried_sword").visible = !boss.resident();
            if (boss.resident()) {
                var residence = clips.get("residence");
                if (residence != null) net.minecraft.client.animation.KeyframeAnimations.animate(this, residence,
                        (long) ((boss.residenceTicks() + ageInTicks - beast.tickCount) * 50), 1, motionScratch);
            }
            if (bones.containsKey("dose_0")) {
                bones.get("dose_0").visible = boss.dosesUsed() < 2;
                bones.get("dose_1").visible = boss.dosesUsed() < 1;
            }
        }
        if (beast instanceof com.example.yuanxian.entity.beast.FieldEncounterBoss boss) {
            ModelPart stele = bones.get("stele");
            if (stele != null) stele.visible = !boss.steleSet();
            presentation |= boss.isDeadOrDying() || boss.exposed();
        }
        if (tiger != null) {
            ModelPart hornTip = bones.get("horn_tip");
            if (hornTip != null) {
                hornTip.visible = !tiger.isHornBroken();
            }
        }
        if (!beast.isMoveShown() && !beast.isStaggerShown() && !presentation) {
            lookBone.yRot += Mth.clamp(netHeadYaw, -maxYawDegrees, maxYawDegrees) * Mth.DEG_TO_RAD;
            lookBone.xRot += Mth.clamp(headPitch, -maxPitchDegrees, maxPitchDegrees) * Mth.DEG_TO_RAD;
        }
        float time = beast.clipTime(ageInTicks - beast.tickCount);
        long cue = beast.motionCue();
        float phase = MotionCue.progress(cue, beast.level().getGameTime(), ageInTicks - beast.tickCount);
        MotionCue kind = phase < 1 && !beast.isStaggerShown() && beast.isAlive() ? MotionCue.kind(cue) : MotionCue.NONE;
        AnimationDefinition posture = null;
        if (kind != MotionCue.NONE) {
            posture = clips.get(kind.clip());
            if (posture == null) posture = clips.get(kind.clip() + (MotionCue.side(cue) > 0 ? "_left" : "_right"));
        }
        boolean returning = posture != null && (kind == MotionCue.GLIDE || kind == MotionCue.BANK || kind == MotionCue.RISE);
        for (Map.Entry<String, AnimationState> entry : beast.clipAnimationStates().entrySet()) {
            if (returning) continue;
            if (tiger != null && "hurt".equals(entry.getKey()) && !tiger.isHurtShown()) continue;
            if ((presentation || field) && BeastEntity.IDLE_CLIP.equals(entry.getKey())) {
                continue;
            }
            AnimationDefinition clip = clips.get(BeastEntity.IDLE_CLIP.equals(entry.getKey()) ? beast.idleClip() : entry.getKey());
            if (clip != null) {
                animate(entry.getValue(), clip, time);
            }
        }
        if(beast instanceof com.example.yuanxian.legacy.LegacyBeastEntity legacy&&legacy.toad()&&legacy.heat()>0) {
            var belly=bones.get("belly");var rules=com.example.yuanxian.legacy.LegacyRules.get();
            if(belly!=null) {
                float heat=legacy.heat()/(float)rules.ticks("toad_max_heat");
                float scale=(float)(1+heat*(rules.visual("toad_breath_scale")+rules.visual("toad_breath_pulse")*(.5+.5*Math.sin(ageInTicks*rules.visual("toad_breath_frequency")))));
                belly.xScale*=scale;belly.yScale*=scale;belly.zScale*=scale;
            }
        }
        if (beast instanceof NascentBossEntity boss)
            NascentBossRenderer.pose(boss, bones, ageInTicks - beast.tickCount);
        if (beast instanceof FinalBossEntity boss) {
            FinalBossRenderer.pose(boss, bones, ageInTicks - beast.tickCount, headPitch);
        }
        // A move or flinch owns the legs; the run cycle must not play over a pounce in flight.
        if (!beast.isMoveShown() && !beast.isStaggerShown() && !presentation) {
            boolean stepping = posture == null || kind == MotionCue.STEP || kind == MotionCue.RETREAT;
            if (field && (stepping || kind == MotionCue.CLIMB || kind == MotionCue.SWIM)) {
                if (fieldAnimation == null) fieldAnimation = new FieldAnimation(clips, gait);
                fieldAnimation.animate(this, beast, time, limbSwing, limbSwingAmount, kind);
            } else if (stepping) {
                AnimationDefinition locomotion = clips.get(beast.locomotionClip());
                if (locomotion != null) {
                    float speed = BeastEntity.RUN_CLIP.equals(beast.locomotionClip()) ? gait.run() : gait.walk();
                    animateWalk(locomotion, limbSwing, limbSwingAmount, speed, WALK_SCALE);
                }
            }
        }
        if (posture != null) {
            net.minecraft.client.animation.KeyframeAnimations.animate(this, posture,
                    (long) (phase * 1000), 1, motionScratch);
        }
    }
}
