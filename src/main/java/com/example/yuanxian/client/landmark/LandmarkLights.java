package com.example.yuanxian.client.landmark;

import com.example.yuanxian.resources.AppearanceResources;
import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.worldplan.landmark.LandmarkAnchor;
import com.example.yuanxian.alchemy.array.AlchemyArrayRules;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.util.Mth;
import com.example.yuanxian.worldplan.landmark.DonghuangStones;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class LandmarkLights implements BlockEntityRenderer<LandmarkAnchor> {
    private static final ResourceLocation MOTE = resource("textures/block/sword_qi_mote.png");
    private static final double TAU = Math.PI*2;
    private static final float LIFT = .007f;
    private static final double TRANSFER_SECONDS = 3.6;
    private static final ResourceLocation SKIN = resource("textures/block/capital_landmark/atlas.png");
    private final List<Lighting> lights = List.of(Lighting.read("donghuang"), Lighting.read("lingyue"));
    private final LandmarkMesh mesh = LandmarkMesh.INSTANCE;
    private final Map<LandmarkAnchor, Handoff> handoffs = new WeakHashMap<>();

    // 分块编网和上传跨越多个渲染帧。待队列连续空闲再撤下动画的最后一帧。
    private static final class Handoff {
        private long lastAnimated;
        private int idleFrames;

        boolean pending(long now) {
            // 其他区域持续加载时也要结束交接，避免让整件留在逐帧绘制路径。
            long elapsed = now - lastAnimated;
            if (elapsed > AlchemyArrayRules.get().assemblyTicks()) return false;
            if (Minecraft.getInstance().levelRenderer.hasRenderedAllSections()) idleFrames++;
            else idleFrames = 0;
            return elapsed <= 4 || idleFrames <= 2;
        }
    }

    LandmarkLights(BlockEntityRendererProvider.Context context) {}

    @Override public AABB getRenderBoundingBox(LandmarkAnchor anchor) {
        var pattern = anchor.pattern();
        var p = anchor.getBlockPos();
        int r = pattern.radius()+2;
        return new AABB(p.getX()-r,p.getY(),p.getZ()-r, p.getX()+r+1,p.getY()+pattern.height()+3,p.getZ()+r+1);
    }

    @Override public boolean shouldRenderOffScreen(LandmarkAnchor anchor) {
        return true;
    }

    @Override public int getViewDistance() {
        return 128;
    }

    @Override public void render(LandmarkAnchor anchor, float partial, PoseStack pose, MultiBufferSource buffers,
                                 int light, int overlay) {
        if (anchor.getLevel()==null || anchor.isRemoved()) return;
        int kind = anchor.landmark();
        if (anchor.form() == LandmarkAnchor.Form.ROUGH) {
            handoffs.remove(anchor);
            return;
        }
        if (anchor.form() == LandmarkAnchor.Form.ASSEMBLING) {
            var handoff = handoffs.computeIfAbsent(anchor, ignored -> new Handoff());
            handoff.lastAnimated = anchor.getLevel().getGameTime();
            handoff.idleFrames = 0;
            assemble(anchor,partial,pose,buffers,overlay,false);
            return;
        }
        var handoff = handoffs.get(anchor);
        if (handoff != null) {
            if (handoff.pending(anchor.getLevel().getGameTime())) {
                assemble(anchor,partial,pose,buffers,overlay,true);
            } else {
                handoffs.remove(anchor);
            }
        }
        if (kind >= lights.size()) return;
        var settings = lights.get(kind);
        int ticks = Math.round(settings.seconds()*20);
        double seconds = (Math.floorMod(anchor.getLevel().getGameTime(),ticks)+partial)/20.0;
        boolean jade = kind==1;
        for (int layer = 0; layer < settings.texture().size(); layer++) {
            var out = buffers.getBuffer(settings.texture().get(layer));
            int color = settings.colors().get(layer);
            for (var part : mesh.glowing(kind)) {
                if ((mesh.glow(part.index()) & (1<<layer)) == 0) continue;
                for (int at = mesh.start(part.index()); at < mesh.end(part.index()); at += LandmarkMesh.FACE_BYTES) {
                    var face = mesh.face(at);
                    if (face.direction().getStepZ() == 0) continue;
                    var normal = face.direction();
                    for (int i = 0; i < 4; i++) {
                        var vertex = face.vertex(i);
                        float x = part.x()+vertex.x(), y = part.y()+vertex.y(), z = part.z()+vertex.z();
                        int alpha = (int)(255*intensity(jade,layer,x,y,seconds,settings.flow()));
                        put(pose,out,x+normal.getStepX()*LIFT,y+normal.getStepY()*LIFT,z+normal.getStepZ()*LIFT,
                                (x+31.5f)/64f,y/64f,color,alpha,overlay,normal.getStepX(),normal.getStepY(),normal.getStepZ());
                    }
                }
            }
        }
        var motes = buffers.getBuffer(RenderType.entityTranslucentEmissive(MOTE,false));
        motes(jade,pose,motes,overlay,seconds,settings);
        if (anchor.transferTick() >= 0) {
            double elapsed = (anchor.getLevel().getGameTime() - anchor.transferTick() + partial) / 20.0;
            if (elapsed >= 0 && elapsed < TRANSFER_SECONDS) {
                if (jade) exchange(pose,motes,overlay,elapsed);
                else transfer(pose,motes,overlay,elapsed);
            }
        }
    }

    /** 只在修复后短暂绘制整件；稳定时地标随区块编网。 */
    private void assemble(LandmarkAnchor anchor, float partial, PoseStack pose, MultiBufferSource buffers,
                          int overlay, boolean backdrop) {
        var level = anchor.getLevel();
        if (level == null) return;
        int light = LevelRenderer.getLightColor(level, anchor.getBlockPos().above(anchor.pattern().height()));
        pose.pushPose();
        if (backdrop) {
            // 绕相机等比放大，投影不动，深度略后移。已上传的区块会自然盖住对应的雕面。
            var camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            var origin = Vec3.atLowerCornerOf(anchor.getBlockPos()).subtract(camera);
            float extra = .001f;
            pose.translate(origin.x*extra,origin.y*extra,origin.z*extra);
            pose.scale(1+extra,1+extra,1+extra);
        } else {
            float t = Mth.clamp((level.getGameTime()-anchor.assemblyStart()+partial)
                    / AlchemyArrayRules.get().assemblyTicks(), 0, 1);
            float scale = Mth.lerp(t*t*(3-2*t), .90f, 1f);
            pose.translate(.5,0,.5);
            pose.scale(scale,1,scale);
            pose.translate(-.5,0,-.5);
        }
        var out = buffers.getBuffer(RenderType.entityCutout(SKIN));
        for (var part : anchor.pattern().cells()) {
            for (int at = mesh.start(part.index()); at < mesh.end(part.index()); at += LandmarkMesh.FACE_BYTES) {
                var face = mesh.face(at);
                var normal = face.direction();
                for (int i = 0; i < 4; i++) {
                    var vertex = face.vertex(i);
                    out.addVertex(pose.last(),part.x()+vertex.x(),part.y()+vertex.y(),part.z()+vertex.z())
                            .setColor(-1).setUv(vertex.u(),vertex.v()).setOverlay(overlay).setLight(light)
                            .setNormal(pose.last(),normal.getStepX(),normal.getStepY(),normal.getStepZ());
                }
            }
        }
        pose.popPose();
    }

    private static void exchange(PoseStack pose, VertexConsumer out, int overlay, double seconds) {
        for (int side = -1; side <= 1; side += 2) {
            Vec3 tray = new Vec3(.5+side*9.81,4.74,7.57);
            Vec3 rim = new Vec3(.5,15.92,3.72);
            pad(pose,out,overlay,tray,0xffe0a0,pulse(seconds-.24,.27));
            for (int i = 0; i < 6; i++) {
                double t = smooth(.24,2.9,seconds-i*.08);
                double bend = Math.sin(t*Math.PI);
                Vec3 point = tray.lerp(rim,t).add(side*2.1*bend,3.3*bend,1.12*bend);
                int alpha = (int)((228-i*30)*smooth(.14,.39,seconds)*(1-smooth(3,TRANSFER_SECONDS,seconds)));
                drawMote(pose,out,overlay,point.x,point.y,point.z,1.36f-i*.16f,0xffe6a4,alpha);
            }
        }
    }

    private static void transfer(PoseStack pose, VertexConsumer out, int overlay, double elapsed) {
        Vec3 left = DonghuangStones.center(0);
        Vec3 right = DonghuangStones.center(1);
        pad(pose, out, overlay, left, 0xffcc79, pulse(elapsed - .28, .26));
        pad(pose, out, overlay, right, 0xffe4ab, pulse(elapsed - 3.19, .29));
        for (int i = 5; i >= 0; i--) {
            double t = elapsed - i * .066;
            if (t < .21 || t > 3.4) continue;
            Vec3 p = transferPoint(left, right, t);
            double fade = smooth(.21, .45, t) * (1 - smooth(2.99, 3.4, t));
            float size = .53f - .055f * i;
            int color = i == 0 ? 0xfff1cc : 0xffc875;
            int alpha = (int) (fade * (240 - i * 34));
            drawMote(pose, out, overlay, p.x, p.y, p.z, size, color, alpha);
        }
    }

    private static Vec3 transferPoint(Vec3 left, Vec3 right, double t) {
        Vec3 rise = new Vec3(-.5, 23, 3.71);
        Vec3 spine = new Vec3(1.0, 32, 3.74);
        Vec3 fall = new Vec3(.25, 17, 3.68);
        if (t < 1.1) return left.add(0, .16, 0).lerp(rise, smooth(.21, 1.1, t));
        if (t < 1.75) return rise.lerp(spine, smooth(1.1, 1.75, t));
        if (t < 2.5) return spine.lerp(fall, smooth(1.75, 2.5, t));
        return fall.lerp(right.add(0, .16, 0), smooth(2.5, 3.28, t));
    }

    private static void pad(PoseStack pose, VertexConsumer out, int overlay, Vec3 center, int color, double glow) {
        if (glow < .02) return;
        float x = (float) center.x, y = (float) center.y + .015f, z = (float) center.z;
        float extent = 1.9f;
        int alpha = (int) (188 * glow);
        put(pose, out, x - extent, y, z - extent, 0, 0, color, alpha, overlay, 0, 1, 0);
        put(pose, out, x - extent, y, z + extent, 0, 1, color, alpha, overlay, 0, 1, 0);
        put(pose, out, x + extent, y, z + extent, 1, 1, color, alpha, overlay, 0, 1, 0);
        put(pose, out, x + extent, y, z - extent, 1, 0, color, alpha, overlay, 0, 1, 0);
    }

    private static double intensity(boolean jade, int layer, double x, double y, double t, Flow flow) {
        if (!jade) {
            if (layer==1) return .46*smooth(0,1.15,t)*(1-smooth(1.8,4.9,t));
            double head = 41-21*clamp((t-flow.start())/flow.duration());
            double on = smooth(.28,1.7,t)*(1-smooth(flow.fadeStart(),flow.fadeEnd(),t));
            return clamp(on*(.91*pulse(y-head,1.9)+.42*pulse(y-head-3.4,3.65)));
        }
        if (layer==1) return .57*smooth(6,11.9,t)*(1-smooth(13.8,18.3,t));
        double dx = x-.5, dy = y-23.5;
        double theta = Math.acos(Math.clamp(-dy/Math.max(.001,Math.hypot(dx,dy)),-1,1))/Math.PI;
        double along = clamp((t-flow.start()-(dx>=0?.85:0))/flow.duration());
        double on = smooth(.14,1.4,t)*(1-smooth(flow.fadeStart(),flow.fadeEnd(),t));
        double front = pulse(theta-along,.089);
        double tail = pulse(theta-along+.105,.149);
        return layer==0 ? on*(.15+.66*front+.17*tail) : on*(.36*front+.12*tail);
    }

    private static void motes(boolean jade, PoseStack pose, VertexConsumer out, int overlay,
                              double seconds, Lighting settings) {
        double t = seconds/settings.seconds();
        int color = settings.colors().getFirst();
        for (int i = 0; i < settings.motes(); i++) {
            double p = (t+.159*i)%1;
            double fade = Math.pow(Math.sin(Math.PI*p),2.6);
            double phase = TAU*t+1.73*i;
            int side = i%2==0 ? 1 : -1;
            double x,y,z;
            if (jade) {
                double angle = 1.75*i+p*1.05;
                double r = 6.47+.70*(i%3)+.31*Math.sin(phase);
                x = .5+r*Math.cos(angle);
                y = 23.5+r*Math.sin(angle);
                z = .5+side*(2.85+(i%3)*.38+.32*Math.sin(phase));
            } else {
                y = 8+p*(8+(i*3%8)*2.85);
                x = -3.5+(y-5.5)*.155+side*(4.85+(i%3)*.56+.80*Math.sin(phase));
                z = .5+(i%3-1)*2.75+.9*Math.cos(phase);
            }
            int alpha = (int)(88*fade);
            if (alpha<2) continue;
            float size = .18f+.095f*(i*3%7)/6;
            drawMote(pose, out, overlay, x, y, z, size, color, alpha);
        }
    }

    private static void drawMote(PoseStack pose, VertexConsumer out, int overlay, double x, double y, double z,
                                 float size, int color, int alpha) {
        pose.pushPose();
        pose.translate(x, y, z);
        for (int plane = 0; plane < 2; plane++) {
            if (plane == 1) pose.mulPose(Axis.YP.rotationDegrees(90));
            put(pose, out, -size, -size, 0, 0, 1, color, alpha, overlay, 0, 0, 1);
            put(pose, out, size, -size, 0, 1, 1, color, alpha, overlay, 0, 0, 1);
            put(pose, out, size, size, 0, 1, 0, color, alpha, overlay, 0, 0, 1);
            put(pose, out, -size, size, 0, 0, 0, color, alpha, overlay, 0, 0, 1);
        }
        pose.popPose();
    }

    private static void put(PoseStack pose, VertexConsumer out, float x, float y, float z, float u, float v,
                            int color, int alpha, int overlay, int nx, int ny, int nz) {
        out.addVertex(pose.last(),x,y,z).setColor(alpha<<24|color).setUv(u,v).setOverlay(overlay)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(pose.last(),nx,ny,nz);
    }

    private static double pulse(double offset, double width) {
        double distance = offset/width;
        return Math.exp(-distance*distance);
    }

    private static double smooth(double start, double end, double time) {
        double t = clamp((time-start)/(end-start));
        return t*t*(3-2*t);
    }

    private static double clamp(double value) {
        return Math.clamp(value,0,1);
    }

    private static ResourceLocation resource(String name) {
        return ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID,name);
    }

    private record Flow(double start, double duration, double fadeStart, double fadeEnd) {}

    private record Lighting(float seconds, int motes, List<Integer> colors, List<RenderType> texture, Flow flow) {
        private static Lighting read(String region) {
            String path = "assets/yuanxian/capital_landmark/"+region+".json";
            try (var source = Objects.requireNonNull(AppearanceResources.open(path),path);
                 var reader = new InputStreamReader(source, StandardCharsets.UTF_8)) {
                var data = JsonParser.parseReader(reader).getAsJsonObject();
                var curve = data.getAsJsonObject("flow");
                var flow = new Flow(curve.get("start").getAsDouble(),curve.get("duration").getAsDouble(),
                        curve.get("fade_start").getAsDouble(),curve.get("fade_end").getAsDouble());
                List<Integer> colors = data.getAsJsonArray("colors").asList().stream()
                        .map(color -> Integer.parseInt(color.getAsString(),16)).toList();
                List<RenderType> textures = java.util.stream.IntStream.range(0,colors.size())
                        .mapToObj(i -> RenderType.entityTranslucentEmissive(
                                resource("textures/effect/capital_landmark/"+region+"_"+i+".png"),false)).toList();
                return new Lighting(data.get("period_seconds").getAsFloat(),data.get("motes").getAsInt(),colors,textures,flow);
            } catch (IOException error) {
                throw new UncheckedIOException("无法读取地标流光配置 "+region,error);
            }
        }
    }
}
