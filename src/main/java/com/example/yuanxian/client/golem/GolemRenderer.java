package com.example.yuanxian.client.golem;

import com.example.yuanxian.resources.AppearanceResources;
import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.golem.GolemContent;
import com.example.yuanxian.golem.WorkshopGolem;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
public final class GolemRenderer extends MobRenderer<WorkshopGolem, GolemRenderer.Model> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "textures/entity/workshop_golem.png");
    private static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "workshop_golem"), "body");

    public GolemRenderer(EntityRendererProvider.Context context) {
        super(context, new Model(context.bakeLayer(LAYER)), .42F);
    }

    @Override public ResourceLocation getTextureLocation(WorkshopGolem entity) { return TEXTURE; }

    @SubscribeEvent public static void layer(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(LAYER, Model::definition);
    }

    @SubscribeEvent public static void renderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(GolemContent.GOLEM.get(), GolemRenderer::new);
    }

    static final class Model extends EntityModel<WorkshopGolem> {
        private record Piece(String bone, float[] box, String color, boolean load) {
            int tint() { return 0xff000000 | Integer.parseInt(color, 16); }
        }

        private static final List<Piece> GEOMETRY = geometry();
        private static final Map<String, PartPose> JOINTS = Map.of(
                "body", PartPose.ZERO, "head", PartPose.offset(0, 1, 0),
                "left_arm", PartPose.offset(5.5F, 3.5F, 0), "right_arm", PartPose.offset(-5.5F, 3.5F, 0),
                "left_leg", PartPose.offset(2, 12.5F, 0), "right_leg", PartPose.offset(-2, 12.5F, 0));
        private final ModelPart root;
        private boolean working;
        private int grade;

        Model(ModelPart root) { this.root = root; }

        private static List<Piece> geometry() {
            try (var reader = new InputStreamReader(Objects.requireNonNull(
                    AppearanceResources.open("/assets/yuanxian/workshop_golem/body.json")), StandardCharsets.UTF_8)) {
                return new Gson().fromJson(reader, new TypeToken<List<Piece>>() {}.getType());
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
        }

        static LayerDefinition definition() {
            var mesh = new MeshDefinition();
            JOINTS.forEach((name, pose) -> mesh.getRoot().addOrReplaceChild(name, CubeListBuilder.create(), pose));
            for (int i = 0; i < GEOMETRY.size(); i++) {
                var part = GEOMETRY.get(i);
                var box = part.box();
                var joint = JOINTS.get(part.bone());
                var bone = mesh.getRoot().getChild(part.bone());
                bone.addOrReplaceChild("piece" + i, CubeListBuilder.create().texOffs(i % 4 * 4, i % 3 * 6)
                        .addBox(box[0] - joint.x, 24 - box[1] - box[4] - joint.y, -box[2] - box[5] - joint.z,
                                box[3], box[4], box[5]), PartPose.ZERO);
            }
            return LayerDefinition.create(mesh, 64, 64);
        }

        @Override public void setupAnim(WorkshopGolem golem, float walk, float strength, float age, float yaw, float pitch) {
            working = golem.working();
            grade = golem.grade();
            var head = root.getChild("head");
            head.yRot = yaw * Mth.DEG_TO_RAD;
            head.xRot = pitch * Mth.DEG_TO_RAD * .55F;
            float step = Mth.cos(walk * .75F) * .65F * strength;
            root.getChild("left_leg").xRot = step;
            root.getChild("right_leg").xRot = -step;
            root.getChild("left_arm").xRot = working ? -.65F + Mth.cos(age * .34F) * .14F : -step * .75F;
            root.getChild("right_arm").xRot = working ? -.95F + Mth.cos(age * .44F) * .3F : step * .75F;
        }

        @Override public void renderToBuffer(PoseStack poses, VertexConsumer out, int light, int overlay, int color) {
            for (var name : JOINTS.keySet()) {
                var bone = root.getChild(name);
                poses.pushPose();
                bone.translateAndRotate(poses);
                for (int i = 0; i < GEOMETRY.size(); i++) {
                    var part = GEOMETRY.get(i);
                    if (name.equals(part.bone()) && (!part.load() || working)) {
                        int tint = part.tint();
                        if (name.equals("body") && part.color().equals("559e83")) tint = switch (grade) {
                            case 2 -> 0xff73b790;
                            case 3 -> 0xff68b6c4;
                            case 4 -> 0xffb1e1b2;
                            default -> tint;
                        };
                        bone.getChild("piece" + i).render(poses, out, light, overlay, tint);
                    }
                }
                poses.popPose();
            }
        }
    }
}
