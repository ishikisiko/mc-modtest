package com.example.yuanxian.client.market;

import com.example.yuanxian.resources.AppearanceResources;
import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.client.entity.beast.BeastModelFile;
import com.example.yuanxian.client.townmap.ClientTownMap;
import com.example.yuanxian.market.StreetBlock;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** 街市近景中的摊主、脚夫与行人。只画已加载的街区，不参与命簿、碰撞或交易。 */
@EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
public final class StreetCrowd {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "street_crowd");
    private static final RenderType LAYER = RenderType.entityCutoutNoCull(ID.withPath("textures/entity/street_crowd.png"));
    private static final Map<String, List<Figure>> SCENES = new HashMap<>();
    private static List<Rig> models = List.of();
    /** 行人、脚夫和守卫的外观编号，次序见 tools/npcgen/street_roles.py。其余的人守着摊位或坐着。 */
    private static final java.util.Set<Integer> WALKERS = java.util.Set.of(0, 1, 2, 3, 15, 16, 17);
    private static final int STREET_REACH = 9, MEASURES_PER_FRAME = 4;

    private static final class Figure {
        final float x, y, z, size;
        final int turn, span;
        final boolean walker;
        final Rig rig;
        /** 沿朝向前后各能走多远，按现场方块量一次。 */
        float ahead, behind;
        boolean measured;

        Figure(float x, float y, float z, int turn, float size, int span, boolean walker, Rig rig) {
            this.x = x; this.y = y; this.z = z; this.turn = turn; this.size = size;
            this.span = span; this.walker = walker; this.rig = rig;
            ahead = behind = span;
        }

        float amplitude() { return (ahead + behind) / 2; }

        void measure(net.minecraft.world.level.Level level, double wx, double wy, double wz) {
            int dx = turn == 1 ? 1 : turn == 3 ? -1 : 0, dz = turn == 0 ? 1 : turn == 2 ? -1 : 0;
            if (!level.hasChunkAt(BlockPos.containing(wx + STREET_REACH, wy, wz + STREET_REACH))
                    || !level.hasChunkAt(BlockPos.containing(wx - STREET_REACH, wy, wz - STREET_REACH))) return;
            ahead = Math.max(span, free(level, wx, wy, wz, dx, dz));
            behind = Math.max(span, free(level, wx, wy, wz, -dx, -dz));
            // 只有一两步余地时，原地站着比来回挪动自然。
            if (span == 0 && ahead + behind < 4) ahead = behind = 0;
            measured = true;
        }

        private static float free(net.minecraft.world.level.Level level, double x, double y, double z, int dx, int dz) {
            for (int i = 1; i <= STREET_REACH; i++) {
                if (!street(level, x + dx * i, y, z + dz * i)) return Math.max(0, i - 1.5f);
            }
            return STREET_REACH;
        }

        private static boolean street(net.minecraft.world.level.Level level, double x, double y, double z) {
            var body = new AABB(x - .35, y + .1, z - .35, x + .35, y + 1.8, z + .35);
            var sole = new AABB(x - .1, y - .15, z - .1, x + .1, y + .05, z + .1);
            return level.noCollision(body) && !level.noCollision(sole)
                    && level.getFluidState(BlockPos.containing(x, y + .1, z)).isEmpty();
        }
    }

    /** 每套外观只烘焙一次。手肘和坐姿由模型给出，只有会动的关节需要在换人时还原。 */
    private record Rig(ModelPart root, ModelPart head, ModelPart leftArm, ModelPart rightArm,
                       ModelPart leftLeg, ModelPart rightLeg, float scale) {
        static Rig bake(BeastModelFile model) {
            var root = model.toLayerDefinition().bakeRoot();
            var bones = model.bonesOf(root);
            return new Rig(root, bones.get("head"), bones.get("arm_left"), bones.get("arm_right"),
                    bones.get("leg_left"), bones.get("leg_right"), model.scale());
        }

        void draw(PoseStack poses, VertexConsumer out, int light, double time, float walk, float size) {
            head.yRot = .22f * (float) Math.sin(time * .044);
            head.xRot = .07f * (float) Math.cos(time * .063);
            leftLeg.xRot = .32f * walk;
            rightLeg.xRot = -.32f * walk;
            leftArm.resetPose();
            rightArm.resetPose();
            leftArm.xRot -= .28f * walk;
            rightArm.xRot += .28f * walk;
            float factor = scale * size;
            // npcgen 的头朝 -Z，脚底在模型 Y=24；摊位的零转角朝 +Z。
            poses.scale(factor, -factor, -factor);
            poses.translate(0, -1.5, 0);
            root.render(poses, out, light, OverlayTexture.NO_OVERLAY);
        }
    }

    public static void reload(ResourceManager resources) {
        var path = ID.withPath("capital_street/people.json");
        try (var reader = resources.getResourceOrThrow(path).openAsReader()) {
            List<Rig> loaded = new ArrayList<>();
            for (var entry : JsonParser.parseReader(reader).getAsJsonArray()) {
                loaded.add(Rig.bake(BeastModelFile.parseNpc(path.toString(), ID, entry.getAsJsonObject())));
            }
            models = List.copyOf(loaded);
            SCENES.clear();
        } catch (IOException e) {
            throw new UncheckedIOException("无法读取街市人物模型", e);
        }
    }

    private static List<Figure> load(String region) {
        String path = "assets/yuanxian/capital_street/" + region + "_people.bin.gz";
        try (var in = new DataInputStream(new GZIPInputStream(AppearanceResources.open(path)))) {
            if (in.readInt() != 0x59585032) throw new IOException("街市人物表头无效");
            int count = in.readUnsignedShort();
            List<Figure> people = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                float x = in.readUnsignedShort()/64f, y = in.readUnsignedShort()/64f, z = in.readUnsignedShort()/64f;
                int turn = in.readUnsignedByte(), look = in.readUnsignedByte();
                float size = in.readUnsignedByte()/64f;
                int span = in.readUnsignedByte();
                if (turn > 3 || look >= models.size() || size <= 0 || size > 1 || span > 4) {
                    throw new IOException("街市人物参数无效：" + i);
                }
                people.add(new Figure(x, y, z, turn, size, span, WALKERS.contains(look), models.get(look)));
            }
            if (in.read() != -1) throw new IOException("街市人物表末尾有冗余数据");
            return List.copyOf(people);
        } catch (IOException e) {
            throw new UncheckedIOException("无法读取街市人物 " + region, e);
        }
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || !ClientTownMap.nearby()) return;
        var view = ClientTownMap.view();
        var minecraft = Minecraft.getInstance();
        var level = minecraft.level;
        if (view == null || level == null) return;
        String region = view.location().city().substring("capital_".length());
        if (!StreetBlock.regions().contains(region)) return;
        var origin = view.location().origin();
        var camera = event.getCamera().getPosition();
        var poses = event.getPoseStack();
        var buffers = minecraft.renderBuffers().bufferSource();
        double clock = level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        VertexConsumer out = null;
        int measures = MEASURES_PER_FRAME;
        for (Figure person : SCENES.computeIfAbsent(region, StreetCrowd::load)) {
            double x = origin.getX()+person.x, y = origin.getY()+person.y, z = origin.getZ()+person.z;
            if (camera.distanceToSqr(x,y,z) > 56*56) continue;
            double time = clock + person.x*17 + person.z*11;
            if (person.walker && !person.measured && measures > 0) {
                measures--;
                person.measure(level, x, y, z);
            }
            float span = person.amplitude();
            double cycle = time*.047 / Math.max(1, span);
            double shift = Math.sin(cycle)*span + (person.ahead - person.behind)/2;
            if (person.turn%2 == 0) z += person.turn == 0 ? shift : -shift;
            else x += person.turn == 1 ? shift : -shift;
            if (camera.distanceToSqr(x,y+1,z) < 1.1 || !event.getFrustum().isVisible(new AABB(x-.7,y-.2,z-.7,x+.7,y+2.6,z+.7))) continue;
            var head = BlockPos.containing(x,y+1.2,z);
            if (!level.hasChunkAt(head)) continue;
            if (out == null) out = buffers.getBuffer(LAYER);
            int light = LevelRenderer.getLightColor(level,head);
            float walk = span == 0 ? 0 : (float)(Math.sin(time*.29)*Math.abs(Math.cos(cycle)));
            poses.pushPose();
            poses.translate(x-camera.x, y-camera.y+Math.abs(walk)*.03, z-camera.z);
            float turn = span == 0 ? 0 : (float)(90 - 90*Math.tanh(8*Math.cos(cycle)));
            poses.mulPose(Axis.YP.rotationDegrees(person.turn*90 + turn));
            person.rig.draw(poses, out, light, time, walk, person.size);
            poses.popPose();
        }
        if (out != null) buffers.endBatch(LAYER);
    }

    private StreetCrowd() {}
}
