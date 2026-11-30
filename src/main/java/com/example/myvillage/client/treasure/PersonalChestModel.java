package com.example.myvillage.client.treasure;

import com.example.myvillage.MyVillageMod;
import com.example.myvillage.block.TreasureChestBlock;
import com.example.myvillage.exploration.treasure.PersonalTreasureChest;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.CompositeModel;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;

@EventBusSubscriber(modid = MyVillageMod.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class PersonalChestModel extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<Boolean> VIEWED = new ModelProperty<>();
    private final BakedModel viewed;

    private PersonalChestModel(CompositeModel.Baked model) {
        super(model.getPart("unopened"));
        viewed = model.getPart("viewed");
    }

    @SubscribeEvent public static void bake(ModelEvent.ModifyBakingResult event) {
        Set<ResourceLocation> ids = Stream.of(TreasureChestBlock.Tier.values()).map(tier ->
                ResourceLocation.fromNamespaceAndPath(MyVillageMod.MOD_ID, tier.getSerializedName() + "_treasure_chest"))
                .collect(Collectors.toSet());
        event.getModels().replaceAll((key, model) -> ids.contains(key.id()) && model instanceof CompositeModel.Baked chest
                ? new PersonalChestModel(chest) : model);
    }

    @Override public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        boolean opened = level.getBlockEntity(pos) instanceof PersonalTreasureChest chest && chest.viewedByLocalPlayer();
        return data.derive().with(VIEWED, opened).build();
    }

    @Override public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
                                              ModelData data, @Nullable RenderType layer) {
        var model = Boolean.TRUE.equals(data.get(VIEWED)) ? viewed : originalModel;
        return model.getQuads(state, side, random, data, layer);
    }
}
