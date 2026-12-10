package com.example.yuanxian.client.landmark;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.resources.BuiltinResources;
import com.example.yuanxian.worldplan.landmark.CapitalLandmarkContent.LightAnchor;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;

final class LandmarkLights implements BlockEntityRenderer<LightAnchor> {
    private static final ResourceLocation MOTE = resource("textures/block/sword_qi_mote.png");
    private static final double TAU = Math.PI*2;
    private static final float LIFT = .007f;
    private final List<Lighting> lights = LandmarkMesh.LANDMARKS.stream().map(art -> Lighting.read(art.id())).toList();

    LandmarkLights(BlockEntityRendererProvider.Context context) {}

    @Override public AABB getRenderBoundingBox(LightAnchor anchor) {
        var art = LandmarkMesh.LANDMARKS.get(anchor.landmark());
        var p = anchor.getBlockPos();
        return new AABB(p.getX()+art.minX()-2,p.getY(),p.getZ()-9,
                p.getX()+art.maxX()+2,p.getY()+art.maxY()+3,p.getZ()+10);
    }

    @Override public int getViewDistance() {
        return 128;
    }

    @Override public void render(LightAnchor anchor, float partial, PoseStack pose, MultiBufferSource buffers,
                                 int light, int overlay) {
        if (anchor.getLevel()==null || anchor.isRemoved()) return;
        int kind = anchor.landmark();
        var art = LandmarkMesh.LANDMARKS.get(kind);
        var settings = lights.get(kind);
        int ticks = Math.round(settings.seconds()*20);
        double seconds = (Math.floorMod(anchor.getLevel().getGameTime(),ticks)+partial)/20.0;
        boolean jade = kind==1;
        for (int layer = 0; layer < settings.texture().size(); layer++) {
            var out = buffers.getBuffer(settings.texture().get(layer));
            int color = settings.colors().get(layer);
            for (var part : art.glowing()) {
                if ((part.glowLayers() & (1<<layer)) == 0) continue;
                for (var face : part.faces()) {
                    var normal = face.direction();
                    for (var vertex : face.vertices()) {
                        float x = part.x()+vertex.x(), y = part.y()+vertex.y(), z = part.z()+vertex.z();
                        int alpha = (int)(255*intensity(jade,layer,x,y,seconds,settings.flow()));
                        put(pose,out,x+normal.getStepX()*LIFT,y+normal.getStepY()*LIFT,z+normal.getStepZ()*LIFT,
                                vertex.u(),vertex.v(),color,alpha,overlay,normal.getStepX(),normal.getStepY(),normal.getStepZ());
                    }
                }
            }
        }
        motes(jade,pose,buffers.getBuffer(RenderType.entityTranslucentEmissive(MOTE,false)),overlay,seconds,settings);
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
            pose.pushPose();
            pose.translate(x,y,z);
            for (int plane = 0; plane < 2; plane++) {
                if (plane==1) pose.mulPose(Axis.YP.rotationDegrees(90));
                put(pose,out,-size,-size,0,0,1,color,alpha,overlay,0,0,1);
                put(pose,out,size,-size,0,1,1,color,alpha,overlay,0,0,1);
                put(pose,out,size,size,0,1,0,color,alpha,overlay,0,0,1);
                put(pose,out,-size,size,0,0,0,color,alpha,overlay,0,0,1);
            }
            pose.popPose();
        }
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
            try (var source = Objects.requireNonNull(BuiltinResources.open(path),path);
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
