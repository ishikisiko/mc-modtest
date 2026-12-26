package com.example.yuanxian.client.manor;

import com.example.yuanxian.manor.ArchitecturalComponent;
import com.example.yuanxian.manor.ArchitectureCatalog;
import com.example.yuanxian.manor.ManorCatalog;
import com.example.yuanxian.manor.ManorComponentBlock;
import com.example.yuanxian.manor.ManorPresentation;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.IDynamicBakedModel;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import net.neoforged.neoforge.common.util.TriState;
import org.jetbrains.annotations.Nullable;

/** 同材质的造型共用入口。方块按实际状态取模型，物品按组件选择北向造型。 */
final class ComponentModel extends BakedModelWrapper<BakedModel> {
    private static final BlockModelRotation[] ROTATIONS = {
            BlockModelRotation.X0_Y0, BlockModelRotation.X0_Y90, BlockModelRotation.X0_Y180, BlockModelRotation.X0_Y270
    };
    private final BakedModel[][] choices;
    private final ItemOverrides items = new ItemOverrides() {
        @Override public BakedModel resolve(BakedModel model, ItemStack stack, @Nullable ClientLevel level,
                                            @Nullable LivingEntity holder, int seed) {
            var data = stack.get(DataComponents.CUSTOM_MODEL_DATA);
            int shape = data == null ? ManorPresentation.shape(stack) : data.value() - 1;
            return choices[shape >= 0 && shape < choices.length ? shape : 0][0];
        }
    };

    private ComponentModel(BakedModel[][] choices) {
        super(choices[0][0]);
        this.choices = choices;
    }

    @Override public ItemOverrides getOverrides() { return items; }

    BakedModel forState(BlockState state) {
        int shape = ArchitecturalComponent.shape(state);
        if (choices[shape].length == 1) return choices[shape][0];
        int turn = switch (state.getValue(ManorComponentBlock.FACING)) {
            case NORTH -> 0;
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> throw new IllegalArgumentException("建筑构件只接受水平朝向");
        };
        return choices[shape][turn];
    }

    static final class Loader implements IGeometryLoader<Geometry> {
        private static final Pattern SHAPE = Pattern.compile("models/block/([a-z0-9_]+)/shape_([0-9]{1,2})\\.json");
        private final Map<String, Map<Integer, ResourceLocation>> replacements = new HashMap<>();
        private ComponentBaker baker;

        Loader(ResourceManager resources) {
            // 只加载玩家实际提供的单形状覆盖。默认资源不枚举或还原逐形状 JSON。
            var files = resources.listResources("models/block", id -> id.getNamespace().equals("yuanxian")
                    && (id.getPath().contains("/shape_") || id.getPath().startsWith("models/block/sect_courts/")
                    || id.getPath().startsWith("models/block/sect_furniture/")));
            for (var file : files.keySet()) {
                var match = SHAPE.matcher(file.getPath());
                if (!match.matches()) continue;
                var id = match.group(1);
                int shape = Integer.parseInt(match.group(2));
                if (ArchitectureCatalog.get().ids().contains(id) && shape < ArchitectureCatalog.get().profiles(id).size()) {
                    var model = file.withPath("block/" + id + "/shape_" + shape);
                    replacements.computeIfAbsent(id, key -> new HashMap<>()).put(shape, model);
                }
            }
            for (var entry : ArchitectureCatalog.get().family("sect").getAsJsonArray("banks")) {
                var bank = entry.getAsJsonObject();
                if (bank.has("mesh")) continue;
                String id = bank.get("id").getAsString();
                var slots = bank.getAsJsonArray("profiles");
                for (int i = 0; i < slots.size(); i++) {
                    String path = bank.has("model_root") ? bank.get("model_root").getAsString() + "/" + i
                            : slots.get(i).getAsJsonObject().get("model_path").getAsString();
                    var file = ResourceLocation.fromNamespaceAndPath("yuanxian", "models/" + path + ".json");
                    if (files.containsKey(file))
                        replacements.computeIfAbsent(id, key -> new HashMap<>()).put(i, file.withPath(path));
                }
            }
        }

        @Override public Geometry read(JsonObject json, JsonDeserializationContext context) {
            String id = json.get("bank").getAsString();
            var catalog = ArchitectureCatalog.get();
            if (catalog.mesh(id) != null) throw new IllegalArgumentException("陈设需要专用网格：" + id);
            return new Geometry(this, catalog.profiles(id), replacements.getOrDefault(id, Map.of()), catalog.fixed(id));
        }

        synchronized ComponentBaker baker(Function<Material, TextureAtlasSprite> getter) {
            if (baker == null) baker = new ComponentBaker(getter);
            return baker;
        }
    }

    static final class Geometry implements IUnbakedGeometry<Geometry> {
        private final Loader loader;
        private final List<ManorCatalog.Profile> profiles;
        private final Map<Integer, ResourceLocation> replacements;
        private ComponentModel baked;
        private boolean resolved;
        private final boolean fixed;

        Geometry(Loader loader, List<ManorCatalog.Profile> profiles, Map<Integer, ResourceLocation> replacements, boolean fixed) {
            this.fixed = fixed;
            this.loader = loader;
            this.profiles = profiles;
            this.replacements = replacements;
        }

        @Override public void resolveParents(Function<ResourceLocation, UnbakedModel> resolver, IGeometryBakingContext context) {
            if (resolved) return;
            resolved = true;
            for (var id : replacements.values()) resolver.apply(id).resolveParents(resolver);
        }

        @Override public BakedModel bake(IGeometryBakingContext context, ModelBaker baker,
                Function<Material, TextureAtlasSprite> getter, ModelState state, ItemOverrides overrides) {
            if (baked != null) return baked;
            var renderer = loader.baker(getter);
            var transforms = context.getTransforms();
            BakedModel[][] choices = new BakedModel[profiles.size()][fixed ? 1 : ROTATIONS.length];
            for (int i = 0; i < choices.length; i++) {
                var replacement = replacements.get(i);
                for (int turn = 0; turn < choices[i].length; turn++) {
                    var rotation = ROTATIONS[turn];
                    choices[i][turn] = replacement == null
                            ? new Deferred(renderer, profiles.get(i), rotation, transforms)
                            : baker.bake(replacement, rotation);
                }
            }
            return baked = new ComponentModel(choices);
        }
    }

    /** 区块工作线程可能同时请求同一造型。发布后只读；重载后旧模型随旧图集一起释放。 */
    private static final class Deferred implements IDynamicBakedModel {
        private final ComponentBaker renderer;
        private final ManorCatalog.Profile profile;
        private final BlockModelRotation rotation;
        private final ItemTransforms transforms;
        private volatile BakedModel baked;

        Deferred(ComponentBaker renderer, ManorCatalog.Profile profile, BlockModelRotation rotation, ItemTransforms transforms) {
            this.renderer = renderer;
            this.profile = profile;
            this.rotation = rotation;
            this.transforms = transforms;
        }

        private BakedModel model() {
            var result = baked;
            if (result != null) return result;
            synchronized (this) {
                if (baked == null) baked = renderer.bake(profile, rotation, transforms);
                return baked;
            }
        }

        @Override public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side,
                RandomSource random, ModelData data, @Nullable RenderType layer) {
            return model().getQuads(state, side, random, data, layer);
        }
        @Override public ModelData getModelData(BlockAndTintGetter view, BlockPos pos, BlockState state, ModelData data) {
            return model().getModelData(view, pos, state, data);
        }
        @Override public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
            return model().getRenderTypes(state, random, data);
        }
        @Override public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
            return model().getRenderPasses(stack, fabulous);
        }
        @Override public List<RenderType> getRenderTypes(ItemStack stack, boolean fabulous) {
            return model().getRenderTypes(stack, fabulous);
        }
        @Override public TriState useAmbientOcclusion(BlockState state, ModelData data, RenderType layer) {
            return model().useAmbientOcclusion(state, data, layer);
        }
        @Override public boolean useAmbientOcclusion() {
            return !profile.books().isEmpty() || profile.model().parts().stream()
                    .anyMatch(p -> p.finish().layer() != ArchitectureCatalog.Layer.TRANSLUCENT);
        }
        @Override public boolean isGui3d() { return true; }
        @Override public boolean usesBlockLight() { return true; }
        @Override public boolean isCustomRenderer() { return false; }
        @Override public TextureAtlasSprite getParticleIcon() { return renderer.particle(profile); }
        @Override public ItemTransforms getTransforms() { return transforms; }
        @Override public ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }
    }
}
