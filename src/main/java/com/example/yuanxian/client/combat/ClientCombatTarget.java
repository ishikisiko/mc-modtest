package com.example.yuanxian.client.combat;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.client.story.StoryMarkerProjection;
import com.example.yuanxian.combat.CombatMode;
import com.example.yuanxian.combat.network.CombatTargetIntent;
import com.example.yuanxian.combat.network.CombatTargetIntent.TargetSelection;
import com.example.yuanxian.combat.network.CombatTargetState;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector4f;

@EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
final class ClientCombatTarget {
    private static int targetId = -1;
    private static ClientLevel level;
    private static Vector4f marker;
    private static boolean follow;
    private static float yawOffset, pitchOffset, previousYaw, previousPitch;
    private static boolean hadView;
    private static long resumeAt, lastFrame;

    private ClientCombatTarget() {}

    static void install() {
        CombatTargetState.install(state -> {
            targetId = state.entityId();
            level = Minecraft.getInstance().level;
            marker = null;
        });
    }

    private static Entity target(Minecraft mc) {
        if (level == null || level != mc.level || mc.player == null || !mc.player.isAlive()
                || mc.options.hideGui || mc.screen != null || ClientCombatState.mode() != CombatMode.CULTIVATION) return null;
        Entity entity = level.getEntity(targetId);
        return entity != null && entity.isAlive() ? entity : null;
    }

    static void keys(Minecraft mc) {
        boolean enabled = mc.player != null && mc.level != null && mc.player.isAlive() && mc.screen == null
                && ClientCombatState.mode() == CombatMode.CULTIVATION;
        if (mc.level != level || !enabled && mc.player != null && !mc.player.isAlive()) {
            targetId = -1;
            marker = null;
            level = mc.level;
        }
        if (ClientCombatKeyMappings.TARGET_LOCK.consumeClick() && enabled) send(TargetSelection.TOGGLE);
        if (ClientCombatKeyMappings.TARGET_LEFT.consumeClick() && enabled) send(TargetSelection.LEFT);
        if (ClientCombatKeyMappings.TARGET_RIGHT.consumeClick() && enabled) send(TargetSelection.RIGHT);
        if (ClientCombatKeyMappings.TARGET_CAMERA.consumeClick() && enabled) {
            follow = !follow;
            mc.player.displayClientMessage(Component.translatable(follow
                    ? "combat.yuanxian.target.camera_on" : "combat.yuanxian.target.camera_off"), true);
        }
    }

    private static void send(TargetSelection direction) {
        PacketDistributor.sendToServer(new CombatTargetIntent(direction));
    }

    @SubscribeEvent
    static void camera(ViewportEvent.ComputeCameraAngles event) {
        var mc = Minecraft.getInstance();
        var entity = target(mc);
        if (ClientQuickUse.open()) {
            event.setYaw(event.getYaw() + yawOffset);
            event.setPitch(Math.clamp(event.getPitch() + pitchOffset, -89, 89));
            return;
        }
        if (mc.player == null || mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK
                || event.getCamera().getEntity() != mc.player) {
            yawOffset = pitchOffset = 0;
            hadView = false;
            lastFrame = 0;
            return;
        }
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? .017F : Math.clamp((now - lastFrame) * 1.0e-9F, 0, .05F);
        lastFrame = now;
        float viewYaw = mc.player.getYRot();
        float viewPitch = mc.player.getXRot();
        boolean pollingAim = mc.options.keyUse.isDown();
        if (hadView && (Math.abs(Mth.wrapDegrees(viewYaw - previousYaw)) > .3F || Math.abs(viewPitch - previousPitch) > .3F)
                || pollingAim) resumeAt = now + 650_000_000L;
        previousYaw = viewYaw;
        previousPitch = viewPitch;
        hadView = true;
        float desiredYaw = 0;
        float desiredPitch = 0;
        if (follow && entity != null && now >= resumeAt && !pollingAim) {
            var delta = entity.getPosition((float) event.getPartialTick()).add(0, entity.getBbHeight() * .55, 0)
                    .subtract(event.getCamera().getPosition());
            float yaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
            float pitch = (float) Math.toDegrees(-Math.atan2(delta.y, delta.horizontalDistance()));
            desiredYaw = Math.clamp(Mth.wrapDegrees(yaw - viewYaw), -36, 36);
            desiredPitch = Math.clamp(pitch - viewPitch, -28, 28);
        }
        float blend = (float) (1 - Math.exp(-12 * dt));
        yawOffset = Mth.lerp(blend, yawOffset, desiredYaw);
        pitchOffset = Mth.lerp(blend, pitchOffset, desiredPitch);
        event.setYaw(event.getYaw() + yawOffset);
        event.setPitch(Math.clamp(event.getPitch() + pitchOffset, -89, 89));
    }

    @SubscribeEvent
    static void capture(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        var entity = target(Minecraft.getInstance());
        marker = null;
        if (entity == null) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var point = entity.getPosition(partial).add(0, entity.getBbHeight() * .79, 0)
                .subtract(event.getCamera().getPosition());
        var clip = new Vector4f((float) point.x, (float) point.y, (float) point.z, 1);
        event.getModelViewMatrix().transform(clip);
        event.getProjectionMatrix().transform(clip);
        marker = clip;
    }

    @SubscribeEvent
    static void render(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (marker == null || target(mc) == null) return;
        var g = event.getGuiGraphics();
        var p = StoryMarkerProjection.project(marker.x, marker.y, marker.w, g.guiWidth(), g.guiHeight());
        if (p == null) return;
        int x = (int) Math.round(p.x()), y = (int) Math.round(p.y());
        final int gold = 0xfff2d487, dark = 0xc8232119;
        if (p.edge()) {
            g.fill(x - 4, y - 4, x + 5, y + 5, dark);
            g.fill(x - 2, y - 2, x + 3, y + 3, gold);
        } else {
            g.fill(x - 8, y - 5, x - 6, y + 6, dark);
            g.fill(x + 6, y - 5, x + 8, y + 6, dark);
            g.fill(x - 7, y - 4, x - 6, y + 5, gold);
            g.fill(x + 6, y - 4, x + 7, y + 5, gold);
        }
    }
}
