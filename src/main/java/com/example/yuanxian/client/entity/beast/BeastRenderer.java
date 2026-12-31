package com.example.yuanxian.client.entity.beast;

import com.example.yuanxian.entity.beast.BeastDefinition;
import com.example.yuanxian.entity.beast.BeastDefinitions;
import com.example.yuanxian.entity.beast.BeastDataException;
import com.example.yuanxian.entity.beast.BeastEntity;
import com.example.yuanxian.entity.beast.EliteGuard;
import com.example.yuanxian.entity.beast.ThunderTigerEntity;
import com.example.yuanxian.entity.beast.TombCorpseKingEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.IOException;
import java.io.Reader;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Renderer for any {@link BeastEntity}, built from its client assets (derived from the entity id
 * {@code ns:name}): {@code assets/ns/beast/name_model.json}, {@code name_animations.json},
 * {@code textures/entity/name/name.png} and the emissive {@code name_eyes.png}.
 *
 * <p>The layer definition is a supplier that reads the model file through the client resource
 * manager, and renderers are rebuilt on every resource reload (after the model set), so F3+T picks
 * up changed model, animation and texture files. A missing or invalid file is a startup or reload
 * error naming the file and field.
 */
public class BeastRenderer<T extends BeastEntity> extends MobRenderer<T, BeastModel<T>> {
    private static final Logger LOGGER = LoggerFactory.getLogger(BeastRenderer.class);
    private final ResourceLocation texture;
    private final ResourceLocation eliteTexture;
    protected final float modelScale;

    public BeastRenderer(EntityRendererProvider.Context context, ResourceLocation beastId) {
        this(context, beastId, BeastRenderer.<T>load(context, beastId));
    }

    private BeastRenderer(EntityRendererProvider.Context context, ResourceLocation beastId, Loaded<T> loaded) {
        super(context, loaded.model(), loaded.shadowRadius());
        this.texture = texture(beastId);
        this.eliteTexture = beastId.withPath("textures/entity/" + beastId.getPath() + "/" + beastId.getPath() + "_elite.png");
        this.modelScale = loaded.scale();
        RenderType eyes = RenderType.eyes(eyesTexture(beastId));
        if (model.hasDistanceLevels()) {
            addLayer(new RenderLayer<T, BeastModel<T>>(this) {
                @Override
                public void render(PoseStack poses, MultiBufferSource buffers, int light, T beast,
                        float limbSwing, float limbSwingAmount, float partialTick, float age,
                        float headYaw, float headPitch) {
                    if (!beast.isInvisible()) {
                        getParentModel().renderGlow(poses, buffers.getBuffer(eyes), 15728640, OverlayTexture.NO_OVERLAY);
                    }
                }
            });
        } else {
            addLayer(new EyesLayer<>(this) {
                @Override
                public RenderType renderType() {
                    return eyes;
                }
            });
        }
        if ("thunder_tiger".equals(beastId.getPath())) {
            RenderType phaseTwo = RenderType.eyes(beastId.withPath(
                    "textures/entity/thunder_tiger/thunder_tiger_phase2.png"));
            addLayer(new RenderLayer<T, BeastModel<T>>(this) {
                @Override
                public void render(PoseStack poses, MultiBufferSource buffers, int light, T beast,
                        float limbSwing, float limbSwingAmount, float partialTick, float age,
                        float headYaw, float headPitch) {
                    if (beast instanceof ThunderTigerEntity tiger && tiger.isEnraged() && !beast.isInvisible()) {
                        getParentModel().renderToBuffer(poses, buffers.getBuffer(phaseTwo),
                                15728640, OverlayTexture.NO_OVERLAY, -1);
                    }
                }
            });
        }
    }

    @Override
    public ResourceLocation getTextureLocation(T beast) {
        return EliteGuard.isElite(beast) ? eliteTexture : texture;
    }

    @Override
    protected boolean shouldShowName(T beast) {
        // 准星对准守兽时顶部已有名字；仍尊重显式开启的名字显示。
        return super.shouldShowName(beast) && (beast.shouldShowName() || !EliteGuard.isElite(beast));
    }

    /** The model file's {@code scale}: applied before vanilla seats the model on the ground. */
    @Override
    protected void scale(T beast, PoseStack poseStack, float partialTick) {
        if (model.hasDistanceLevels()) {
            var camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            model.selectDetail(beast.position().distanceToSqr(camera));
        }
        poseStack.scale(modelScale, modelScale, modelScale);
    }

    /** The authored boss death clips already carry the fall. */
    @Override
    protected float getFlipDegrees(T beast) {
        return beast instanceof ThunderTigerEntity || beast instanceof com.example.yuanxian.entity.beast.LotusGuardEntity
                || beast instanceof com.example.yuanxian.entity.beast.FieldEncounterBoss
                || beast instanceof TombCorpseKingEntity
                ? 0.0F : super.getFlipDegrees(beast);
    }

    /** Registers a beast entity type's renderer. */
    public static <T extends BeastEntity> void register(
            EntityRenderersEvent.RegisterRenderers event, DeferredHolder<EntityType<?>, EntityType<T>> type) {
        ResourceLocation id = type.getId();
        event.registerEntityRenderer(type.get(), context -> new BeastRenderer<>(context, id));
    }

    /** Registers a beast's layer definition, read from its model file on every resource reload. */
    public static void registerLayer(EntityRenderersEvent.RegisterLayerDefinitions event, ResourceLocation beastId) {
        event.registerLayerDefinition(layer(beastId),
                () -> readModel(Minecraft.getInstance().getResourceManager(), beastId).toLayerDefinition());
    }

    public static ModelLayerLocation layer(ResourceLocation beastId) {
        return new ModelLayerLocation(beastId, "main");
    }

    public static ResourceLocation modelFile(ResourceLocation beastId) {
        return beastId.withPath("beast/" + beastId.getPath() + "_model.json");
    }

    public static ResourceLocation animationFile(ResourceLocation beastId) {
        return beastId.withPath("beast/" + beastId.getPath() + "_animations.json");
    }

    public static ResourceLocation texture(ResourceLocation beastId) {
        return beastId.withPath("textures/entity/" + beastId.getPath() + "/" + beastId.getPath() + ".png");
    }

    public static ResourceLocation eyesTexture(ResourceLocation beastId) {
        return beastId.withPath("textures/entity/" + beastId.getPath() + "/" + beastId.getPath() + "_eyes.png");
    }

    private record Loaded<T extends BeastEntity>(BeastModel<T> model, float shadowRadius, float scale) {
    }

    private static <T extends BeastEntity> Loaded<T> load(EntityRendererProvider.Context context, ResourceLocation beastId) {
        ResourceManager resources = context.getResourceManager();
        BeastModelFile modelFile = readModel(resources, beastId);
        ResourceLocation animationLocation = animationFile(beastId);
        String animationPath = assetPath(animationLocation);
        BeastAnimationFile animations = read(resources, animationLocation,
                reader -> BeastAnimationFile.parse(animationPath, beastId, reader));
        BeastDefinition definition = BeastDefinitions.bundled().require(beastId);
        animations.check(animationPath, modelFile, definition);
        Map<String, AnimationDefinition> clips = animations.toAnimationDefinitions();
        BeastGait.Rates gait = BeastGait.rates(modelFile, animations, definition, BeastEntity.WALK_CLIP, BeastEntity.RUN_CLIP);
        LOGGER.info("Beast {}: walk rate {} (planted feet {} blocks/s, stroll {} blocks/tick), run rate {} ({} blocks/s, "
                        + "chase {} blocks/tick)", beastId, gait.walk(), round(gait.walkFootSpeed()), round(gait.walkBlocksPerTick()),
                gait.run(), round(gait.runFootSpeed()), round(gait.runBlocksPerTick()));
        BeastSurfaceMesh surface = modelFile.surfaceMesh() == null ? null : read(resources, modelFile.surfaceMesh(),
                reader -> BeastSurfaceMesh.parse(assetPath(modelFile.surfaceMesh()), modelFile, reader));
        BeastModel<T> model = new BeastModel<>(context.bakeLayer(layer(beastId)), modelFile, clips, gait, surface);
        return new Loaded<>(model, modelFile.shadowRadius(), modelFile.scale());
    }

    static BeastModelFile readModel(ResourceManager resources, ResourceLocation beastId) {
        ResourceLocation location = modelFile(beastId);
        String path = assetPath(location);
        return read(resources, location, reader -> BeastModelFile.parse(path, beastId, reader));
    }

    private interface Parser<R> {
        R parse(Reader reader);
    }

    private static <R> R read(ResourceManager resources, ResourceLocation location, Parser<R> parser) {
        String path = assetPath(location);
        Resource resource = resources.getResource(location)
                .orElseThrow(() -> new BeastDataException(path, "<file>", "is missing"));
        try (Reader reader = resource.openAsReader()) {
            return parser.parse(reader);
        } catch (IOException exception) {
            throw new BeastDataException(path, "<file>", "cannot read: " + exception.getMessage(), exception);
        }
    }

    private static double round(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }

    static String assetPath(ResourceLocation location) {
        return "assets/" + location.getNamespace() + "/" + location.getPath();
    }
}
