package com.example.yuanxian.client.golem;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.client.entity.beast.BeastSurfaceMesh.Part;
import com.example.yuanxian.client.entity.beast.BeastSurfaceMesh.Quad;
import com.example.yuanxian.client.entity.beast.BeastSurfaceMesh.Triangle;
import com.example.yuanxian.client.entity.beast.BeastSurfaceMesh.Vertex;
import com.example.yuanxian.golem.WorkshopGolem;
import com.example.yuanxian.resources.AppearanceResources;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class GolemModel extends EntityModel<WorkshopGolem> {
    private static final String ROOT = "/assets/yuanxian/workshop_golem/";
    private final Rig[][] rigs = new Rig[WorkshopGolem.APPEARANCES.size()][4];
    private final Animations animations;
    private Rig current;

    // 资源重载会重建渲染器，模型、图集和动作一起更新。
    GolemModel() {
        try (var geometry = reader("body.json"); var motion = reader("motion.json")) {
            var gson = new Gson();
            var type = new TypeToken<Map<String, List<Bone>>>() {};
            Map<String, List<Bone>> models = gson.fromJson(geometry, type.getType());
            animations = gson.fromJson(motion, Animations.class);
            for (int style = 0; style < rigs.length; style++) {
                for (int grade = 1; grade <= rigs[style].length; grade++) {
                    String key = WorkshopGolem.APPEARANCES.get(style).key() + "_" + grade;
                    rigs[style][grade - 1] = new Rig(key, Objects.requireNonNull(models.get(key), key));
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("读取机关傀儡模型或动作失败", e);
        }
    }

    private static InputStreamReader reader(String name) throws IOException {
        return new InputStreamReader(AppearanceResources.open(ROOT + name), StandardCharsets.UTF_8);
    }

    private Rig rig(WorkshopGolem golem) {
        return rigs[golem.appearance()][golem.grade() - 1];
    }

    ResourceLocation texture(WorkshopGolem golem) {
        return rig(golem).texture;
    }

    @Override
    public void setupAnim(WorkshopGolem golem, float walk, float strength, float age, float yaw, float pitch) {
        current = rig(golem);
        long now = golem.level().getGameTime();
        float partial = age - golem.tickCount;
        float work = elapsed(golem.workStart(), now, partial);
        float greet = elapsed(golem.greetStart(), now, partial);
        current.animate(animations, age / 20F, walk / 20F, strength, work, greet, yaw, pitch);
    }

    private static float elapsed(long start, long now, float partial) {
        return start < 0 ? -1 : Math.max(0, now - start + partial) / 20F;
    }

    @Override
    public void renderToBuffer(PoseStack poses, VertexConsumer out, int light, int overlay, int color) {
        current.body.render(poses, out, light, overlay, color);
    }

    private record Bone(String name, float[] pivot, float[][] quads, int[] glow) {}
    private record Animations(Clip idle, Clip walk, Clip work, Clip greet) {}

    // 每条曲线按等间距存放 XYZ 位移和 XYZ 弧度。不同外观按关节共享相同的曲线。
    private record Clip(float duration, float[][] tracks, Map<String, Map<String, Integer>> joints) {
        void apply(Rig rig, float time, float weight) {
            int frames = tracks[0].length / Joint.CHANNELS - 1;
            float position = (Math.max(0, time) % duration) / duration * frames;
            int frame = Math.min((int) position, frames - 1);
            float fraction = position - frame;
            int base = frame * Joint.CHANNELS;
            var indices = joints.get(rig.key);
            for (Joint joint : rig.parts) {
                float[] track = tracks[indices.get(joint.name)];
                for (int i = 0; i < Joint.CHANNELS; i++) {
                    float value = Mth.lerp(fraction, track[base + i], track[base + i + Joint.CHANNELS]);
                    joint.pose[i] = weight == 1 ? value : Mth.lerp(weight, joint.pose[i], value);
                }
            }
        }
    }

    private static final class Rig {
        final String key;
        final ResourceLocation texture;
        final Joint body, head;
        final Joint[] parts;

        Rig(String key, List<Bone> bones) {
            this.key = key;
            texture = ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "textures/entity/workshop_golem/" + key + ".png");
            var byName = bones.stream().collect(Collectors.toMap(Bone::name, Joint::new));
            body = byName.get("body");
            head = byName.get("head");
            body.children = new Joint[] {head, byName.get("left_arm"), byName.get("right_arm"),
                    byName.get("left_leg"), byName.get("right_leg")};
            if (byName.containsKey("extra")) head.children = new Joint[] {byName.get("extra")};
            parts = byName.values().toArray(Joint[]::new);
        }

        void animate(Animations clips, float age, float walk, float strength, float work, float greet, float yaw, float pitch) {
            // 渲染器会依次画多只同款傀儡，每次先完整覆盖上一个实体的姿态。
            clips.idle.apply(this, age, 1);
            if (strength > 0) clips.walk.apply(this, walk, Math.min(1, strength * 2.5F));
            head.pose[4] += Mth.clamp(yaw, -22F, 22F) * Mth.DEG_TO_RAD;
            head.pose[3] += Mth.clamp(pitch * .55F, -10F, 10F) * Mth.DEG_TO_RAD;
            if (work >= 0) {
                clips.work.apply(this, work, Math.min(1, work / .15F));
            } else if (greet >= 0 && greet < clips.greet.duration) {
                float edge = Math.min(greet, clips.greet.duration - greet);
                clips.greet.apply(this, greet, Math.min(1, edge / .15F));
            }
        }
    }

    private static final class Joint {
        static final int CHANNELS = 6;
        final String name;
        final float[] pivot;
        final float[] pose = new float[CHANNELS];
        final Part shaded, lit;
        final Quaternionf rotation = new Quaternionf();
        Joint[] children = {};

        Joint(Bone bone) {
            name = bone.name;
            pivot = bone.pivot;
            boolean[] glow = new boolean[bone.quads.length];
            for (int index : bone.glow) glow[index] = true;
            var normal = new ArrayList<Quad>();
            var bright = new ArrayList<Quad>();
            for (int i = 0; i < bone.quads.length; i++) {
                (glow[i] ? bright : normal).add(bake(bone.quads[i]));
            }
            shaded = new Part(name, List.of(), normal);
            lit = new Part(name, List.of(), bright);
        }

        private static Quad bake(float[] face) {
            if (face.length != 20) throw new IllegalArgumentException("机关傀儡的每个面需要四个 XYZUV 顶点");
            Vertex a = vertex(face, 0), b = vertex(face, 5), c = vertex(face, 10);
            var normal = new Vector3f(b.x() - a.x(), b.y() - a.y(), b.z() - a.z())
                    .cross(c.x() - a.x(), c.y() - a.y(), c.z() - a.z()).normalize();
            if (!normal.isFinite()) throw new IllegalArgumentException("机关傀儡模型存在无效法线");
            return new Quad(new Triangle(a, b, c, normal.x, normal.y, normal.z), vertex(face, 15));
        }

        private static Vertex vertex(float[] face, int i) {
            return new Vertex(face[i], face[i + 1], face[i + 2], face[i + 3], face[i + 4]);
        }

        void render(PoseStack poses, VertexConsumer out, int light, int overlay, int color) {
            poses.pushPose();
            poses.translate((pivot[0] + pose[0]) / 16F, (pivot[1] + pose[1]) / 16F, (pivot[2] + pose[2]) / 16F);
            poses.mulPose(rotation.rotationYXZ(pose[4], pose[3], pose[5]));
            shaded.render(poses, out, light, overlay, color);
            lit.render(poses, out, LightTexture.FULL_BRIGHT, overlay, color);
            for (Joint child : children) child.render(poses, out, light, overlay, color);
            poses.popPose();
        }
    }
}
