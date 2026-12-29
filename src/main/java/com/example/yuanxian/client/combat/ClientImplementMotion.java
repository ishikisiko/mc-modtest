package com.example.yuanxian.client.combat;

import com.example.yuanxian.forging.ImplementMotion;
import com.example.yuanxian.network.ImplementMotionPayload;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Draws material motion in the same model space and render pass as the held item. */
public final class ClientImplementMotion {
    private static final int MAX_ACTIVE = 64;
    private static final int MAX_VERTICES = 6_000;
    private static final int VIEW_DISTANCE = 32;
    private static final Map<ResourceLocation, List<RealmArtMeshes.Frame>> GEOMETRY = new HashMap<>();
    private static final LinkedHashMap<Hand, Pulse> ACTIVE = new LinkedHashMap<>();
    // Material traces extend along +X. Held meshes run along +Y, with their edge in the YZ plane.
    private static final Quaternionf MODEL_AXES = new Quaternionf(.5F, .5F, .5F, .5F);

    private record Hand(int actorId, InteractionHand hand) {}
    private record Pulse(Player actor, ResourceLocation item, double started, int ticks) {
        double progress(double now) { return (now - started) / ticks; }
    }

    private ClientImplementMotion() {}

    static void clear() { ACTIVE.clear(); }
    static void clearGeometry() { GEOMETRY.clear(); }

    static void tick() {
        double now = ClientCombatClock.ticks();
        ACTIVE.values().removeIf(pulse -> pulse.actor().isRemoved() || pulse.progress(now) >= 1);
    }

    static void receive(ImplementMotionPayload cue) {
        var level = Minecraft.getInstance().level;
        var profile = ImplementMotion.get(cue.item());
        if (level == null || profile == null || !(level.getEntity(cue.actorId()) instanceof Player actor)) return;
        var key = new Hand(cue.actorId(), cue.hand());
        ACTIVE.remove(key);
        if (ACTIVE.size() >= MAX_ACTIVE) ACTIVE.pollFirstEntry();
        ACTIVE.put(key, new Pulse(actor, cue.item(), ClientCombatClock.ticks(), profile.ticks()));
    }

    public static void renderHeld(ItemStack stack, LivingEntity holder, InteractionHand hand, boolean firstPerson,
                                  PoseStack poses, MultiBufferSource buffers) {
        MartialAdornment.banner(stack, holder, firstPerson, poses, buffers);
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        var profile = ImplementMotion.get(id);
        if (profile == null) return;
        var minecraft = Minecraft.getInstance();
        var camera = minecraft.gameRenderer.getMainCamera();
        if (!firstPerson && holder.distanceToSqr(camera.getPosition()) > VIEW_DISTANCE * VIEW_DISTANCE) return;
        var frames = GEOMETRY.computeIfAbsent(id, ClientImplementMotion::load);
        if (frames.isEmpty()) return;

        double now = ClientCombatClock.now(minecraft.getTimer().getGameTimeDeltaPartialTick(false));
        Pulse pulse = ACTIVE.get(new Hand(holder.getId(), hand));
        double action = pulse != null && pulse.actor() == holder && pulse.item().equals(id) ? pulse.progress(now) : -1;
        boolean accent = action >= 0 && action < 1;
        double idle = .36 + .08 * Math.sin((now + holder.getId() * 7L) * (Math.TAU / 36.0));
        var anchor = profile.anchor();
        var placement = new Matrix4f(poses.last().pose()).translate((float) anchor.x, (float) anchor.y, (float) anchor.z)
                .rotate(MODEL_AXES).scale(profile.scale());
        if (Math.abs(placement.determinant3x3()) < 1.0E-8F) return;

        var right = new Vector3f(1, 0, 0);
        var up = new Vector3f(0, 1, 0);
        if (!firstPerson) {
            right.rotate(camera.rotation());
            up.rotate(camera.rotation());
        }
        var out = buffers.getBuffer(CombatRenderTypes.REALM_ART_GLOW);
        int used = draw(out, frames, idle, new Matrix4f(placement).scale(.58F), right, up,
                accent ? .34 : .62, MAX_VERTICES);
        if (accent) draw(out, frames, action, placement, right, up, 1, MAX_VERTICES - used);
    }

    private static List<RealmArtMeshes.Frame> load(ResourceLocation id) {
        try {
            return RealmArtMeshes.implement(id);
        } catch (IOException e) {
            LogUtils.getLogger().error("无法读取器物动效 {}", id, e);
            return List.of();
        }
    }

    private static int draw(VertexConsumer out, List<RealmArtMeshes.Frame> frames, double progress, Matrix4f placement,
                            Vector3f right, Vector3f up, double opacity, int budget) {
        var inverse = new Matrix4f(placement).invert();
        var eye = inverse.getTranslation(new Vector3f());
        Vec3 horizontal = vec(inverse.transformDirection(right, new Vector3f()).normalize());
        Vec3 vertical = vec(inverse.transformDirection(up, new Vector3f()).normalize());
        // The shared mesh keeps its billboards relative to the local eye. Compose that origin back into the item pose.
        var vertices = placement.translate(eye);
        var transformed = new VertexConsumerWrapper(out) {
            @Override public VertexConsumer addVertex(float x, float y, float z) {
                parent.addVertex(vertices, x, y, z);
                return this;
            }
        };
        return ClientRealmArtFx.renderLocalMotion(transformed, frames, progress, vec(eye), horizontal, vertical,
                opacity, budget);
    }

    private static Vec3 vec(Vector3f value) {
        return new Vec3(value.x, value.y, value.z);
    }
}
