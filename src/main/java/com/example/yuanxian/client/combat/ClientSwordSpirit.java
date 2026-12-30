package com.example.yuanxian.client.combat;

import com.example.yuanxian.cultivation.fate.SwordSpiritNetwork;
import com.example.yuanxian.cultivation.fate.SwordSpiritNetwork.Blade;
import com.example.yuanxian.item.CompanionSwordItem;
import com.example.yuanxian.item.ModDataComponents;
import com.example.yuanxian.item.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 只在渲染时插值剑位。剑形借用物品模型，不向客户端世界添加实体或物品。 */
public final class ClientSwordSpirit {
    private static ClientLevel level;
    private static SwordSpiritNetwork.Status local;
    private static final Map<UUID, Map<Integer, Track>> FLIGHTS = new HashMap<>();
    private static final Map<Integer, ItemStack> MODELS = new HashMap<>();
    private ClientSwordSpirit() {}

    static void install() {
        SwordSpiritNetwork.install(state -> {
            if (inWorld(state.dimension()) && state.owner().equals(Minecraft.getInstance().player.getUUID())) local = state;
        }, ClientSwordSpirit::receive, spell -> {
            if (!inWorld(spell.dimension())) return;
            var actor = level.getEntity(spell.cue().entityId());
            if (actor != null && actor.getUUID().equals(spell.owner())) ClientAdvancedArts.receive(spell.cue(), true);
        });
        NeoForge.EVENT_BUS.addListener(ClientSwordSpirit::render);
    }

    public static SwordSpiritNetwork.Status local() {
        ensureLevel();
        return local != null && inWorld(local.dimension()) && local.owner().equals(Minecraft.getInstance().player.getUUID())
                ? local : null;
    }

    private static void ensureLevel() {
        if (level == Minecraft.getInstance().level) return;
        level = Minecraft.getInstance().level;
        local = null;
        FLIGHTS.clear();
    }

    private static boolean inWorld(ResourceLocation dimension) {
        ensureLevel();
        return level != null && Minecraft.getInstance().player != null && level.dimension().location().equals(dimension);
    }

    private record Track(Blade previous, Blade current, long updated) {
        Vec3 position(float fraction) { return previous.center().lerp(current.center(), fraction); }
        Vec3 direction(float fraction) {
            Vec3 before = Vec3.directionFromRotation(previous.pitch(), previous.yaw());
            Vec3 after = Vec3.directionFromRotation(current.pitch(), current.yaw());
            return before.lerp(after, fraction).normalize();
        }
    }

    private static void receive(SwordSpiritNetwork.Flight frame) {
        if (!inWorld(frame.dimension())) return;
        if (frame.blades().isEmpty()) {
            FLIGHTS.remove(frame.owner());
            return;
        }
        var tracks = FLIGHTS.computeIfAbsent(frame.owner(), ignored -> new HashMap<>());
        long now = ClientCombatClock.ticks();
        tracks.keySet().removeIf(form -> frame.blades().stream().noneMatch(blade -> blade.form() == form));
        for (var blade : frame.blades()) {
            var old = tracks.get(blade.form());
            boolean continuous = old != null && now - old.updated() <= 3 && old.current().center().distanceToSqr(blade.center()) <= 16;
            tracks.put(blade.form(), new Track(continuous ? old.current() : blade, blade, now));
        }
    }

    static void tick() {
        ensureLevel();
        if (level == null) return;
        FLIGHTS.entrySet().removeIf(entry -> {
            var owner = level.getPlayerByUUID(entry.getKey());
            return owner == null || !owner.isAlive() || owner.isRemoved()
                    || entry.getValue().values().stream().allMatch(track -> ClientCombatClock.ticks() - track.updated() > 8);
        });
    }

    static ItemStack model(int form) {
        return MODELS.computeIfAbsent(form, index -> {
            var stack = new ItemStack(ModItems.PRIMORDIAL_COMPANION_SWORD.get());
            var empty = new UUID(0, 0);
            stack.set(ModDataComponents.COMPANION_SWORD.get(), new CompanionSwordItem.Mark(empty, empty, index, List.of()));
            return stack;
        });
    }

    private static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || FLIGHTS.isEmpty()) return;
        var mc = Minecraft.getInstance();
        if (level != mc.level || level == null || mc.player == null) return;
        var camera = event.getCamera().getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var buffers = mc.renderBuffers().bufferSource();
        for (var entry : FLIGHTS.entrySet()) {
            var owner = level.getPlayerByUUID(entry.getKey());
            if (owner == null || !owner.isAlive() || owner.isInvisibleTo(mc.player)) continue;
            for (var track : entry.getValue().values()) {
                Vec3 relative = track.position(partial).subtract(camera);
                if (relative.lengthSqr() < .12 || relative.lengthSqr() > 96 * 96) continue;
                draw(mc, buffers, relative, track.direction(partial), track.current().form());
            }
        }
        buffers.endBatch();
        var vertices = buffers.getBuffer(CombatRenderTypes.WEAPON_TRAIL_TRANSLUCENT);
        for (var entry : FLIGHTS.entrySet()) {
            var owner = level.getPlayerByUUID(entry.getKey());
            if (owner == null || !owner.isAlive() || owner.isInvisibleTo(mc.player)) continue;
            for (var track : entry.getValue().values()) {
                if (!track.current().cutting() && !track.previous().cutting()) continue;
                Vec3 relative = track.position(partial).subtract(camera);
                Vec3 velocity = track.current().center().subtract(track.previous().center());
                if (relative.lengthSqr() < .12 || velocity.lengthSqr() < .01) continue;
                CombatRenderTypes.streak(vertices, relative.subtract(velocity.scale(1.5)).toVector3f(),
                        relative.toVector3f(), .085f, .74f);
            }
        }
        buffers.endBatch(CombatRenderTypes.WEAPON_TRAIL_TRANSLUCENT);
    }

    private static void draw(Minecraft mc, MultiBufferSource buffers, Vec3 relative, Vec3 facing, int form) {
        if (facing.lengthSqr() < .5) return;
        var pose = new PoseStack();
        pose.translate(relative.x, relative.y, relative.z);
        var rotation = new Quaternionf().rotationTo(new Vector3f(0, 1, 0), facing.toVector3f());
        // 宽刃位于模型的 YZ 面，沿剑脊滚转，让刃面和侧棱在斜视时都能读出来。
        var view = relative.reverse().normalize().toVector3f();
        float x = view.dot(new Vector3f(1, 0, 0).rotate(rotation));
        float z = view.dot(new Vector3f(0, 0, 1).rotate(rotation));
        pose.mulPose(rotation.rotateY((float) Math.atan2(-z, x) + .38f));
        mc.getItemRenderer().renderStatic(model(form), ItemDisplayContext.NONE, LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY, pose, buffers, level, form);
    }
}
