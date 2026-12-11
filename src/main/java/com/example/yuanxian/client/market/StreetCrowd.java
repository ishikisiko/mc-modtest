package com.example.yuanxian.client.market;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.client.townmap.ClientTownMap;
import com.example.yuanxian.market.StreetBlock;
import com.example.yuanxian.resources.BuiltinResources;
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
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** 街市近景中的摊主、脚夫与行人。只画已加载的街区，不参与命簿、碰撞或交易。 */
@EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
public final class StreetCrowd {
    private record Figure(float x, float y, float z, int turn, int role, float size, float span, List<Part> parts) {}
    private record Part(int x, int y, int z, int width, int height, int depth, int tile, int joint) {}
    private record Scene(RenderType layer, List<Figure> people) {}
    private static final Map<String,Scene> SCENES = new HashMap<>();

    private static Scene load(String region) {
        var texture = ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "textures/block/capital_street/" + region + ".png");
        String path = "assets/yuanxian/capital_street/" + region + "_people.bin.gz";
        try (var in = new DataInputStream(new GZIPInputStream(BuiltinResources.open(path)))) {
            int count = in.readUnsignedShort();
            List<Figure> people = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                float x = in.readUnsignedShort()/64f, y = in.readUnsignedShort()/64f, z = in.readUnsignedShort()/64f;
                int turn = in.readUnsignedByte(), role = in.readUnsignedByte();
                float size = in.readUnsignedByte()/64f, span = in.readUnsignedByte();
                int length = in.readUnsignedByte();
                List<Part> parts = new ArrayList<>(length);
                for (int j = 0; j < length; j++) {
                    parts.add(new Part(in.readShort(), in.readShort(), in.readShort(), in.readUnsignedByte(),
                            in.readUnsignedByte(), in.readUnsignedByte(), in.readUnsignedByte(), in.readUnsignedByte()));
                }
                people.add(new Figure(x, y, z, turn, role, size, span, List.copyOf(parts)));
            }
            return new Scene(RenderType.entitySolid(texture), List.copyOf(people));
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
        Scene scene = SCENES.computeIfAbsent(region, StreetCrowd::load);
        var origin = view.location().origin();
        var camera = event.getCamera().getPosition();
        var poses = event.getPoseStack();
        var buffers = minecraft.renderBuffers().bufferSource();
        double clock = level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        VertexConsumer out = null;
        for (Figure person : scene.people) {
            double x = origin.getX()+person.x, y = origin.getY()+person.y, z = origin.getZ()+person.z;
            if (camera.distanceToSqr(x,y,z) > 56*56) continue;
            double time = clock + person.x*17 + person.z*11;
            double cycle = time*.047 / Math.max(1, person.span);
            double shift = Math.sin(cycle)*person.span;
            if (person.turn%2 == 0) z += person.turn == 0 ? shift : -shift;
            else x += person.turn == 1 ? shift : -shift;
            if (camera.distanceToSqr(x,y+1,z) < 1.1 || !event.getFrustum().isVisible(new AABB(x-.7,y-.2,z-.7,x+.7,y+2.6,z+.7))) continue;
            var head = BlockPos.containing(x,y+1.2,z);
            if (!level.hasChunkAt(head)) continue;
            if (out == null) out = buffers.getBuffer(scene.layer);
            int light = LevelRenderer.getLightColor(level,head);
            float walk = person.span == 0 ? 0 : (float)(Math.sin(time*.39)*Math.abs(Math.cos(cycle)));
            poses.pushPose();
            poses.translate(x-camera.x, y-camera.y+Math.abs(walk)*.045, z-camera.z);
            float turn = person.span == 0 ? 0 : (float)(90 - 90*Math.tanh(8*Math.cos(cycle)));
            poses.mulPose(Axis.YP.rotationDegrees(person.turn*90 + turn));
            poses.scale(1/64f,1/64f,1/64f);
            int joint = -1;
            for (Part part : person.parts) {
                if (joint != part.joint) {
                    if (joint >= 0) poses.popPose();
                    poses.pushPose();
                    joint = part.joint;
                    animate(poses, person, joint, time, walk);
                }
                draw(poses.last(),out,part,light);
            }
            if (joint >= 0) poses.popPose();
            poses.popPose();
        }
        if (out != null) buffers.endBatch(scene.layer);
    }

    private static void animate(PoseStack pose, Figure figure, int joint, double time, float walk) {
        if (joint == 0) return;
        float pivot = switch (joint) {
            case 1 -> figure.role == 4 ? 70 : 81;
            case 2, 3 -> 39;
            default -> 80;
        };
        pivot *= figure.size;
        pose.translate(0,pivot,0);
        if (joint == 1) {
            pose.mulPose(Axis.YP.rotationDegrees(14*(float)Math.sin(time*.044)));
            pose.mulPose(Axis.XP.rotationDegrees(4*(float)Math.cos(time*.063)));
        } else {
            float swing = joint < 4 ? walk*25 : -walk*21 + 6*(float)Math.sin(time*.092);
            pose.mulPose(Axis.XP.rotationDegrees(joint%2 == 0 ? swing : -swing));
        }
        pose.translate(0,-pivot,0);
    }

    private static void draw(PoseStack.Pose pose, VertexConsumer out, Part part, int light) {
        float u = ((part.tile%16)*40+4)/640f, v = ((part.tile/16)*40+4)/640f;
        for (int i = 0; i < 6; i++) {
            var n = StreetModel.NORMALS[i];
            for (int j = 0; j < 4; j++) {
                int corner = StreetModel.CORNERS[i][j];
                out.addVertex(pose, part.x + (corner & 1)*part.width, part.y + (corner >> 1 & 1)*part.height,
                                part.z + (corner >> 2)*part.depth)
                        .setColor(-1).setUv(u + (j == 1 || j == 2 ? .05f : 0), v + (j < 2 ? .05f : 0))
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,n.getStepX(),n.getStepY(),n.getStepZ());
            }
        }
    }

    private StreetCrowd() {}
}
