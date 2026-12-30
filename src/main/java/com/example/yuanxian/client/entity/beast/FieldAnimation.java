package com.example.yuanxian.client.entity.beast;

import com.example.yuanxian.entity.beast.BeastEntity;
import com.example.yuanxian.entity.beast.FieldAmbientBeast;
import com.example.yuanxian.entity.beast.FieldEncounterBoss;
import com.example.yuanxian.entity.beast.ProvincialAnimal;
import com.example.yuanxian.entity.beast.ProvincialEnemy;
import com.example.yuanxian.entity.tactics.MotionCue;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/** Field surfaces share a renderer, but each animal has its own stride and take-off transition. */
final class FieldAnimation {
    private final Map<String, AnimationDefinition> clips;
    private final BeastGait.Rates gait;
    private final Map<BeastEntity, Cycle> cycles = new WeakHashMap<>();
    private final Vector3f scratch = new Vector3f();

    FieldAnimation(Map<String, AnimationDefinition> clips, BeastGait.Rates gait) {
        this.clips = clips;
        this.gait = gait;
    }

    static boolean supports(BeastEntity beast) {
        return beast instanceof FieldAmbientBeast || beast instanceof FieldEncounterBoss
                || beast instanceof ProvincialAnimal || beast instanceof ProvincialEnemy;
    }

    static final class Cycle {
        float lastTime = Float.NaN;
        float lastSwing;
        float step;
        float running;
        @Nullable String special;
        float blend;
    }

    @Nullable
    String movement(boolean grounded, boolean inWater, boolean climbing) {
        if (inWater && clips.containsKey("paddle")) return "paddle";
        if (climbing && clips.containsKey("clamber")) return "clamber";
        if (grounded) return null;
        if (clips.containsKey("flight")) return "flight";
        return clips.containsKey("leap") ? "leap" : null;
    }

    void animate(BeastModel<?> model, BeastEntity beast, float time, float swing, float amount, MotionCue cue) {
        boolean climbing = cue == MotionCue.CLIMB || clips.containsKey("clamber") && beast.onClimbable();
        String movement = movement(beast.onGround(), beast.isInWater() || cue == MotionCue.SWIM, climbing);
        Cycle cycle = cycles.computeIfAbsent(beast, ignored -> new Cycle());
        float run = beast.isAggressive() ? 1 : Mth.clamp((amount - .48F) * 3, 0, 1);
        // Desynchronise neighbours without using wall time: hit-stop and /tick freeze still hold.
        float clock = time + (beast.getId() * 37 & 127);
        sample(model, cycle, clock, swing, amount, run, movement, (float) (beast.getY() - beast.yo));
        if (!(beast instanceof FieldEncounterBoss) && beast.hurtTime > 0) {
            play(model, "hurt", (beast.hurtDuration - beast.hurtTime) * 50L, 1);
        }
    }

    void sample(BeastModel<?> model, Cycle cycle, float clock, float swing, float amount, float run,
            @Nullable String movement, float vertical) {
        AnimationDefinition walk = clips.get(BeastEntity.WALK_CLIP);
        AnimationDefinition sprint = clips.get(BeastEntity.RUN_CLIP);
        float elapsed = clock - cycle.lastTime;
        if (!Float.isFinite(elapsed) || elapsed < 0 || elapsed > 5) {
            cycle.running = run;
            cycle.special = movement;
            cycle.blend = movement == null ? 0 : 1;
        } else if (elapsed > 0) {
            cycle.running = Mth.approach(cycle.running, run, elapsed / 4);
            // A single phase keeps the planted leg planted when chase speed changes.
            float rate = Mth.lerp(cycle.running, gait.walk() / walk.lengthInSeconds(), gait.run() / sprint.lengthInSeconds());
            cycle.step = (cycle.step + Math.max(0, swing - cycle.lastSwing) * rate / 20) % 1;
            if (movement != null) cycle.special = movement;
            cycle.blend = Mth.approach(cycle.blend, movement == null ? 0 : 1, elapsed / 3);
        }
        cycle.lastTime = clock;
        cycle.lastSwing = swing;
        long millis = (long) (clock * 50);
        if (cycle.special != null) {
            // Wings and fins must keep moving even with zero horizontal displacement.
            long sample = cycle.special.equals("leap") ? (long) (Mth.clamp(.5F - vertical * 1.5F, 0, 1) * 1000) : millis;
            play(model, cycle.special, sample, cycle.blend);
        }
        float ground = 1 - cycle.blend;
        float weight = Mth.clamp(amount * BeastModel.WALK_SCALE, 0, 1);
        play(model, BeastEntity.IDLE_CLIP, millis, ground * (1 - weight));
        play(model, BeastEntity.WALK_CLIP, (long) (cycle.step * walk.lengthInSeconds() * 1000),
                ground * weight * (1 - cycle.running));
        play(model, BeastEntity.RUN_CLIP, (long) (cycle.step * sprint.lengthInSeconds() * 1000),
                ground * weight * cycle.running);
    }

    private void play(BeastModel<?> model, String name, long millis, float weight) {
        if (weight <= 0) return;
        AnimationDefinition clip = clips.get(name);
        if (clip != null) KeyframeAnimations.animate(model, clip, millis, weight, scratch);
    }
}
