package com.example.yuanxian.client.combat;

import com.example.yuanxian.forging.ImplementMotion;
import com.example.yuanxian.network.ImplementMotionPayload;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Vector3f;

/** Plays bounded, authored motion frames after a confirmed game action. */
final class ClientImplementMotion {
    private static final int MAX_ACTIVE = 24;
    private static final int MAX_VERTICES = 34_000;
    private static final Map<ResourceLocation, List<RealmArtMeshes.Frame>> GEOMETRY = new HashMap<>();
    private static final List<Motion> ACTIVE = new ArrayList<>();

    private record Motion(ImplementMotionPayload cue, List<RealmArtMeshes.Frame> frames, double started, int ticks) {
        double progress(double now) { return (now - started) / ticks; }
    }

    private ClientImplementMotion() {}

    static void clear() { ACTIVE.clear(); }

    static void tick() {
        double now = ClientCombatClock.ticks();
        ACTIVE.removeIf(motion -> motion.progress(now) >= 1);
    }

    static void receive(ImplementMotionPayload cue) {
        var profile = ImplementMotion.get(cue.item());
        if (profile == null || Minecraft.getInstance().level == null) return;
        var frames = GEOMETRY.computeIfAbsent(cue.item(), item -> {
            try {
                return RealmArtMeshes.implement(item);
            } catch (IOException e) {
                LogUtils.getLogger().error("无法读取器物动效 {}", item, e);
                return List.of();
            }
        });
        if (frames.isEmpty()) return;
        if (ACTIVE.size() >= MAX_ACTIVE) ACTIVE.removeFirst();
        ACTIVE.add(new Motion(cue, frames, ClientCombatClock.ticks(), profile.ticks()));
    }

    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || ACTIVE.isEmpty()) return;
        double now = ClientCombatClock.now(event.getPartialTick().getGameTimeDeltaPartialTick(false));
        var camera = event.getCamera().getPosition();
        var angle = event.getCamera().rotation();
        var h = new Vector3f(1, 0, 0).rotate(angle);
        var v = new Vector3f(0, 1, 0).rotate(angle);
        var horizontal = new Vec3(h.x, h.y, h.z);
        var vertical = new Vec3(v.x, v.y, v.z);
        var ordered = ACTIVE.stream().filter(m -> m.cue().origin().distanceToSqr(camera) < 48 * 48)
                .sorted(Comparator.comparingDouble((Motion m) -> m.cue().origin().distanceToSqr(camera)).reversed())
                .toList();
        if (ordered.isEmpty()) return;
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        var out = buffers.getBuffer(CombatRenderTypes.REALM_ART_GLOW);
        int remaining = MAX_VERTICES;
        for (var motion : ordered) {
            double progress = motion.progress(now);
            if (progress < 0 || progress >= 1 || remaining < 48) continue;
            var cue = motion.cue();
            remaining -= ClientRealmArtFx.renderMotion(out, motion.frames(), progress, cue.origin(),
                    cue.yaw(), camera, horizontal, vertical, remaining);
        }
        buffers.endBatch(CombatRenderTypes.REALM_ART_GLOW);
    }
}
