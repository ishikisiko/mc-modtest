package com.example.yuanxian.client.entity.beast;

import com.example.yuanxian.entity.beast.FoxPose;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** 七种毛流材质共享拓扑和 200 关节的双权重蒙皮。所有缓存只属于一次资源重载的 renderer。 */
final class FoxSkin {
    enum Form { REAL, MIRAGE, AVATAR }
    static final ResourceLocation TEXTURE = ResourceLocation.parse("yuanxian:textures/entity/nine_tailed_fox/nine_tailed_fox.png");
    private static final ResourceLocation SKIN = ResourceLocation.parse("yuanxian:beast/nine_tailed_fox/skin.bin");
    private static final RenderType LAYER = layer("yuanxian_fox_skin", TEXTURE);
    private static final RenderType MIRAGE = layer("yuanxian_fox_mirage",
            ResourceLocation.parse("yuanxian:textures/entity/nine_tailed_fox/mirage.png"));
    private static final int STRIDE = 11;
    private static final int SLICES = 512;
    private final float[] source;
    private final int[] indices;
    private final byte[] materials;
    private final float[] matrices;
    private final float[] xyz;
    private final int[] depthHeads = new int[SLICES];
    private final int[] depthNext;
    private final float[] visibility;
    private final FoxShadow shadow;

    private static RenderType layer(String name, ResourceLocation texture) {
        return RenderType.create(name, DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.TRIANGLES,
                2097152, false, false, RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                        .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setCullState(RenderStateShard.NO_CULL).createCompositeState(false));
    }

    FoxSkin(ResourceManager resources) {
        try (var in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(resources.open(SKIN))))) {
            if (in.readInt() != 0x59584631) throw new IOException("九尾曲面格式无效");
            int vertices = in.readInt(), triangles = in.readInt(), joints = in.readUnsignedShort();
            if (vertices <= 0 || vertices > 65535 || triangles <= 0 || triangles > 200000
                    || joints != FoxPose.joints()) throw new IOException("九尾曲面数量或骨架不匹配");
            source = new float[vertices * STRIDE];
            var vertexData = little(in, source.length * Float.BYTES);
            vertexData.asFloatBuffer().get(source);
            for (int i = 0; i < source.length; i += STRIDE) {
                for (int j = 0; j < STRIDE; j++) if (!Float.isFinite(source[i + j])) throw new IOException("网格非有限数");
                if (source[i + 8] < 0 || source[i + 8] >= joints || source[i + 9] < 0 || source[i + 9] >= joints
                        || source[i + 10] < 0 || source[i + 10] > 1) throw new IOException("蒙皮权重越界");
                source[i + 3] = Math.clamp(source[i + 3], .5F / 224, 1 - .5F / 224);
                source[i + 4] = (1 + source[i + 4]) / 3;
            }
            indices = new int[triangles * 3];
            var faces = little(in, indices.length * Short.BYTES);
            for (int i = 0; i < indices.length; i++) {
                indices[i] = Short.toUnsignedInt(faces.getShort());
                if (indices[i] >= vertices) throw new IOException("九尾曲面索引越界");
            }
            materials = in.readNBytes(triangles);
            if (materials.length != triangles || in.read() != -1) throw new IOException("九尾材质索引不完整");
            for (byte material : materials) if (material < 0 || material >= 7) throw new IOException("材质越界");
            matrices = new float[joints * 12];
            xyz = new float[vertices * 3];
            depthNext = new int[triangles];
            visibility = new float[vertices];
            shadow = new FoxShadow(vertices);
        } catch (IOException e) {
            throw new IllegalStateException("读取九尾妖狐原始曲面失败：" + SKIN, e);
        }
    }

    private static ByteBuffer little(DataInputStream in, int size) throws IOException {
        byte[] bytes = new byte[size];
        in.readFully(bytes);
        return ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
    }

    private void deform(FoxPose actor) {
        actor.writeTransforms(matrices);
        float[] m = matrices;
        for (int k = 0, out = 0; k < source.length; k += STRIDE) {
            float x = source[k], y = source[k + 1], z = source[k + 2], weight = source[k + 10];
            int a = (int) source[k + 8] * 12, b = (int) source[k + 9] * 12;
            for (int row = 0; row < 3; row++, a += 4, b += 4) {
                float first = m[a] * x + m[a + 1] * y + m[a + 2] * z + m[a + 3];
                float second = m[b] * x + m[b + 1] * y + m[b + 2] * z + m[b + 3];
                xyz[out++] = first + (second - first) * weight;
            }
        }
    }

    /** 幻身与法相按距镜头由近到远提交，深度测试遮住白毛内部的重叠层。 */
    private void order(Vec3 eye, double extent) {
        Arrays.fill(depthHeads, -1);
        Vec3 axis = eye.normalize().scale((SLICES - 1) / (6 * extent));
        for (int t = 0; t < materials.length; t++) {
            int i = 3 * indices[3 * t], j = 3 * indices[3 * t + 1], k = 3 * indices[3 * t + 2];
            double d = axis.x * (xyz[i] + xyz[j] + xyz[k]) + axis.y * (xyz[i + 1] + xyz[j + 1] + xyz[k + 1])
                    + axis.z * (xyz[i + 2] + xyz[j + 2] + xyz[k + 2]);
            int slice = Math.clamp((int) (SLICES * .5 + d), 0, SLICES - 1);
            depthNext[t] = depthHeads[slice];
            depthHeads[slice] = t;
        }
    }

    void draw(FoxPose actor, Form form, Vec3 origin, Vec3 eye, PoseStack poses, MultiBufferSource buffers,
              int light, float hurt) {
        if (actor == null || actor.alpha() < .012) return;
        deform(actor);
        boolean giant = form == Form.AVATAR;
        double extent = giant ? 49 : actor.clip().equals("snare") ? 26 : 8.5;
        Vec3 forward = actor.forward(), side = actor.side();
        Vec3 sun = forward.scale(.695).add(0, .745, 0).add(side.scale(.383)).normalize();
        Vec3 rim = forward.scale(-.56).add(0, .47, 0).add(side.scale(-.73)).normalize();
        shadow.project(xyz, indices, sun, giant ? 8 : 1, visibility);
        var transform = poses.last().pose();
        var out = buffers.getBuffer(form == Form.MIRAGE ? MIRAGE : LAYER);
        var pass = new Pass(transform, out, actor.feet().subtract(origin), eye.subtract(actor.feet()),
                sun, rim, form, actor.alpha(), light, hurt);
        if (form == Form.REAL) {
            for (int t = 0; t < materials.length; t++) pass.face(t);
        } else {
            order(pass.eye, extent);
            for (int bucket = SLICES - 1; bucket >= 0; bucket--)
                for (int t = depthHeads[bucket]; t != -1; t = depthNext[t]) pass.face(t);
        }
    }

    private final class Pass {
        private final Matrix4f transform;
        private final VertexConsumer out;
        private final Vec3 eye, sun, rim;
        private final Form form;
        private final float dx, dy, dz, brightness;
        private final float alpha, hurt;
        private float red, green, blue, edge;
        private int layer;

        Pass(Matrix4f transform, VertexConsumer out, Vec3 offset, Vec3 eye, Vec3 sun, Vec3 rim,
             Form form, double alpha, int light, float hurt) {
            this.transform = transform;
            this.out = out;
            this.eye = eye;
            this.sun = sun;
            this.rim = rim;
            this.form = form;
            this.alpha = (float) alpha;
            this.hurt = hurt;
            dx = (float) offset.x; dy = (float) offset.y; dz = (float) offset.z;
            int sky = (light >> 20) & 15, block = (light >> 4) & 15;
            brightness = form == Form.REAL ? .79F + .014F * Math.max(block, sky) : 1;
        }

        void face(int t) {
            int a = indices[3 * t], b = indices[3 * t + 1], c = indices[3 * t + 2];
            int i = 3 * a, j = 3 * b, k = 3 * c;
            float ax = xyz[j] - xyz[i], ay = xyz[j + 1] - xyz[i + 1], az = xyz[j + 2] - xyz[i + 2];
            float bx = xyz[k] - xyz[i], by = xyz[k + 1] - xyz[i + 1], bz = xyz[k + 2] - xyz[i + 2];
            float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
            float norm = nx * nx + ny * ny + nz * nz;
            if (norm < 1.e-18F) return;
            double vx = eye.x - xyz[i], vy = eye.y - xyz[i + 1], vz = eye.z - xyz[i + 2];
            double facing = nx * vx + ny * vy + nz * vz;
            float inv = (float) (Math.copySign(1, facing) / Math.sqrt(norm));
            nx *= inv; ny *= inv; nz *= inv;
            double ndv = Math.clamp(facing * inv / Math.sqrt(vx * vx + vy * vy + vz * vz + .00001), 0, 1);
            edge = (float) ((1 - ndv) * (1 - ndv));
            float direct = (float) Math.clamp(.11 + .898 * (nx * sun.x + ny * sun.y + nz * sun.z), 0, 1);
            float back = (float) ((.18 + .16 * edge) * Math.max(0, nx * rim.x + ny * rim.y + nz * rim.z));
            float ambient = .677F + .099F * ny;
            red = ambient + .86F * back + .023F * edge;
            green = ambient + .008F + back;
            blue = ambient + .041F + 1.45F * back;
            layer = materials[t];
            vertex(a, direct);
            vertex(b, direct);
            vertex(c, direct);
        }

        void vertex(int index, float direct) {
            int v = index * STRIDE, i = index * 3;
            float lit = visibility[index];
            float key = direct * (.079F + .338F * lit);
            float shade = brightness * (.802F + .198F * lit);
            float r = source[v + 5] * (layer == 6 ? 1.09F : (red + 1.105F * key) * shade);
            float g = source[v + 6] * (layer == 6 ? 1.11F : (green + key) * shade);
            float b = source[v + 7] * (layer == 6 ? 1.16F : (blue + .786F * key) * shade);
            float opacity = alpha;
            if (form == Form.AVATAR) {
                boolean scarlet = r - g > 37;
                float mean = (r + g + b) / 3;
                r = .93F * r + mean * .18F + (scarlet ? 28 : 20) + 55 * edge;
                g = 1.02F * g + (scarlet ? 3 : 30) + 55 * edge;
                b = .94F * b + (scarlet ? 10 : 55) + 55 * edge;
                opacity *= (scarlet ? .75F : .65F) + .16F * edge;
            } else if (form == Form.MIRAGE) {
                boolean scarlet = r - g > 37;
                float mean = (r + g + b) / 3;
                r = .73F * r + mean * .25F + 34;
                g = .56F * g + mean * .316F + (scarlet ? 92 : 29);
                b = .62F * b + mean * .315F + (scarlet ? 93 : 42);
                opacity *= .752F;
            } else if (hurt > 0) {
                r += 54 * hurt; g *= 1 - .49F * hurt; b *= 1 - .39F * hurt;
            }
            int tint = channel(opacity * 255) << 24 | channel(r) << 16 | channel(g) << 8 | channel(b);
            out.addVertex(transform, dx + xyz[i], dy + xyz[i + 1], dz + xyz[i + 2])
                    .setUv((layer + source[v + 3]) / 7, source[v + 4]).setColor(tint);
        }
    }

    private static int channel(float value) { return Math.clamp((int) (value + .5F), 0, 255); }
}
