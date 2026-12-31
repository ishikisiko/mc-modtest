package com.example.yuanxian.orchard;

import com.example.yuanxian.YuanxianMod;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent;
import net.neoforged.neoforge.registries.*;

public final class OrchardContent {
    private static final DeferredRegister.Blocks BLOCKS=DeferredRegister.createBlocks(YuanxianMod.MOD_ID);
    private static final DeferredRegister.Items ITEMS=DeferredRegister.createItems(YuanxianMod.MOD_ID);
    private static final DeferredRegister<Feature<?>> FEATURES=DeferredRegister.create(Registries.FEATURE,YuanxianMod.MOD_ID);
    private static final DeferredRegister<PlacementModifierType<?>> PLACEMENTS =
            DeferredRegister.create(Registries.PLACEMENT_MODIFIER_TYPE, YuanxianMod.MOD_ID);
    static final Supplier<PlacementModifierType<WildTreeSites.Placement>> TREE_SITES =
            PLACEMENTS.register("ningyuan_tree_sites", () -> () -> WildTreeSites.Placement.CODEC);
    private static final DeferredRegister<StructureType<?>> STRUCTURES =
            DeferredRegister.create(Registries.STRUCTURE_TYPE, YuanxianMod.MOD_ID);
    private static final DeferredRegister<StructurePieceType> PIECES =
            DeferredRegister.create(Registries.STRUCTURE_PIECE, YuanxianMod.MOD_ID);
    static final Supplier<StructureType<OrchardSanctuary>> SANCTUARY =
            STRUCTURES.register("ningyuan_sanctuary", () -> () -> OrchardSanctuary.CODEC);
    static final Supplier<StructurePieceType> SANCTUARY_PIECE =
            PIECES.register("ningyuan_sanctuary", () -> (StructurePieceType.ContextlessType) OrchardSanctuaryPiece::new);
    private static final DeferredRegister<CreativeModeTab> TABS=DeferredRegister.create(Registries.CREATIVE_MODE_TAB,YuanxianMod.MOD_ID);
    private static final List<Supplier<? extends Item>> DISPLAY=new ArrayList<>();
    public static final BlockSetType SET=BlockSetType.register(new BlockSetType("yuanxian:ningyuan"));
    public static final WoodType WOOD_TYPE=WoodType.register(new WoodType("yuanxian:ningyuan",SET));
    static TreeGrower grower(int tier) {
        var id = ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "ningyuan_tree_" + tier);
        ResourceKey<ConfiguredFeature<?,?>> tree = ResourceKey.create(Registries.CONFIGURED_FEATURE, id);
        return new TreeGrower(id.toString(), Optional.empty(), Optional.of(tree), Optional.empty());
    }
    private static BlockBehaviour.Properties wood() { return BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2,3).sound(SoundType.WOOD).ignitedByLava(); }
    private static BlockBehaviour.Properties sapling() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).noCollission().randomTicks()
                .instabreak().sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY);
    }
    private static BlockBehaviour.Properties leaves() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).strength(.2F).randomTicks()
                .sound(SoundType.GRASS).noOcclusion().ignitedByLava().isValidSpawn((s,l,p,e)->false)
                .isSuffocating((s,l,p)->false).isViewBlocking((s,l,p)->false)
                .isRedstoneConductor((s,l,p)->false).pushReaction(PushReaction.DESTROY);
    }
    private static <B extends Block> DeferredBlock<B> block(String name,Supplier<B> factory) {
        var block=BLOCKS.register(name,factory);DISPLAY.add(ITEMS.registerItem(name,p->new OrchardItems.PlantBlockItem(block.get(),p)));return block;
    }
    public static final DeferredBlock<RotatedPillarBlock> STRIPPED_LOG=block("stripped_ningyuan_log",()->new RotatedPillarBlock(wood()));
    public static final DeferredBlock<RotatedPillarBlock> STRIPPED_WOOD=block("stripped_ningyuan_wood",()->new RotatedPillarBlock(wood()));
    public static final DeferredBlock<NingyuanLogBlock> LOG=block("ningyuan_log",()->new NingyuanLogBlock(wood(),STRIPPED_LOG));
    public static final DeferredBlock<NingyuanLogBlock> WOOD=block("ningyuan_wood",()->new NingyuanLogBlock(wood(),STRIPPED_WOOD));
    public static final DeferredBlock<Block> PLANKS=block("ningyuan_planks",()->new Block(wood()));
    public static final DeferredBlock<StairBlock> STAIRS=block("ningyuan_stairs",()->new StairBlock(PLANKS.get().defaultBlockState(),wood()));
    public static final DeferredBlock<SlabBlock> SLAB=block("ningyuan_slab",()->new SlabBlock(wood()));
    public static final DeferredBlock<FenceBlock> FENCE=block("ningyuan_fence",()->new FenceBlock(wood()));
    public static final DeferredBlock<FenceGateBlock> FENCE_GATE=block("ningyuan_fence_gate",()->new FenceGateBlock(WOOD_TYPE,wood()));
    public static final DeferredBlock<DoorBlock> DOOR=block("ningyuan_door",()->new DoorBlock(SET,wood().noOcclusion()));
    public static final DeferredBlock<TrapDoorBlock> TRAPDOOR=block("ningyuan_trapdoor",()->new TrapDoorBlock(SET,wood().noOcclusion()));
    public static final DeferredBlock<PressurePlateBlock> PRESSURE_PLATE=block("ningyuan_pressure_plate",()->new PressurePlateBlock(SET,wood().noCollission().strength(.5F)));
    public static final DeferredBlock<ButtonBlock> BUTTON=block("ningyuan_button",()->new ButtonBlock(SET,30,wood().noCollission().strength(.5F)));
    public static final DeferredBlock<NingyuanSaplingBlock> SAPLING=block("ningyuan_sapling",()->new NingyuanSaplingBlock(1,sapling()));
    public static final DeferredBlock<NingyuanSaplingBlock> SAPLING_2=block("ningyuan_sapling_2",()->new NingyuanSaplingBlock(2,sapling()));
    public static final DeferredBlock<NingyuanSaplingBlock> SAPLING_3=block("ningyuan_sapling_3",()->new NingyuanSaplingBlock(3,sapling()));
    public static final DeferredBlock<NingyuanRootBlock> ROOT=BLOCKS.register("ningyuan_root",
            ()->new NingyuanRootBlock(wood().randomTicks().pushReaction(PushReaction.BLOCK)));
    public static final DeferredBlock<NingyuanLeavesBlock> LEAVES=block("ningyuan_leaves",()->new NingyuanLeavesBlock(leaves()));
    public static final DeferredBlock<LeavesBlock> WHITE_LEAVES=block("ningyuan_white_leaves",()->new LeavesBlock(leaves()));
    public static final DeferredBlock<LeavesBlock> GOLD_LEAVES=block("ningyuan_gold_leaves",()->new LeavesBlock(leaves()));
    public static final DeferredBlock<LeavesBlock> VIOLET_LEAVES=block("ningyuan_violet_leaves",()->new LeavesBlock(leaves()));
    public static final DeferredBlock<NingyuanBlossomBlock> BLOSSOM=BLOCKS.register("ningyuan_blossom",
            ()->new NingyuanBlossomBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PINK)
                    .instabreak().noCollission().sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY)));
    private static final List<DeferredBlock<LeavesBlock>> CROWNS=List.of(WHITE_LEAVES,GOLD_LEAVES,VIOLET_LEAVES);
    public static LeavesBlock crown(int tier) { return CROWNS.get(tier-1).get(); }
    public static final DeferredBlock<NingyuanFruitBlock> FRUIT=block("ningyuan_fruit_cluster",()->new NingyuanFruitBlock(BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).noCollission().randomTicks().instabreak().sound(SoundType.CROP).pushReaction(PushReaction.DESTROY)));
    public static final DeferredBlock<FlowerPotBlock> POTTED=BLOCKS.register("potted_ningyuan_sapling",()->new FlowerPotBlock(()->(FlowerPotBlock)Blocks.FLOWER_POT,SAPLING,BlockBehaviour.Properties.of().instabreak().noOcclusion().pushReaction(PushReaction.DESTROY)));
    public static final DeferredBlock<StandingSignBlock> SIGN=BLOCKS.register("ningyuan_sign",()->new StandingSignBlock(WOOD_TYPE,wood().noCollission().strength(1)));
    public static final DeferredBlock<WallSignBlock> WALL_SIGN=BLOCKS.register("ningyuan_wall_sign",()->new WallSignBlock(WOOD_TYPE,wood().noCollission().strength(1)));
    public static final DeferredBlock<CeilingHangingSignBlock> HANGING_SIGN=BLOCKS.register("ningyuan_hanging_sign",()->new CeilingHangingSignBlock(WOOD_TYPE,wood().noCollission().strength(1)));
    public static final DeferredBlock<WallHangingSignBlock> WALL_HANGING_SIGN=BLOCKS.register("ningyuan_wall_hanging_sign",()->new WallHangingSignBlock(WOOD_TYPE,wood().noCollission().strength(1)));
    public static final DeferredItem<SignItem> SIGN_ITEM=ITEMS.registerItem("ningyuan_sign",p->new SignItem(p.stacksTo(16),SIGN.get(),WALL_SIGN.get()));
    public static final DeferredItem<HangingSignItem> HANGING_SIGN_ITEM=ITEMS.registerItem("ningyuan_hanging_sign",p->new HangingSignItem(HANGING_SIGN.get(),WALL_HANGING_SIGN.get(),p.stacksTo(16)));
    public static final DeferredItem<BoatItem> BOAT=ITEMS.registerItem("ningyuan_boat",p->new BoatItem(false,OrchardBoatType.NINGYUAN.getValue(),p.stacksTo(1)));
    public static final DeferredItem<BoatItem> CHEST_BOAT=ITEMS.registerItem("ningyuan_chest_boat",p->new BoatItem(true,OrchardBoatType.NINGYUAN.getValue(),p.stacksTo(1)));
    public static final DeferredItem<OrchardItems.FertilizerItem> FERTILIZER=ITEMS.registerItem("ningyuan_fertilizer",OrchardItems.FertilizerItem::new);
    private static final List<DeferredItem<OrchardItems.EmbryoItem>> EMBRYOS=List.of(
            ITEMS.registerItem("ningyuan_embryo",p->new OrchardItems.EmbryoItem(1,p)),
            ITEMS.registerItem("ningyuan_embryo_2",p->new OrchardItems.EmbryoItem(2,p)),
            ITEMS.registerItem("ningyuan_embryo_3",p->new OrchardItems.EmbryoItem(3,p)));
    public static Item embryo(int tier) { return EMBRYOS.get(tier-1).get(); }
    public static final DeferredBlock<IronBarsBlock> LATTICE=block("ningyuan_lattice",()->new IronBarsBlock(wood().noOcclusion()));
    public static final DeferredBlock<SlabBlock> BORDER=block("jade_tree_pool_border",()->new SlabBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_CYAN).strength(2.5F,6).sound(SoundType.STONE).requiresCorrectToolForDrops()));
    public static final DeferredBlock<NingyuanLanternBlock> LANTERN=block("ningyuan_fruit_lantern",()->new NingyuanLanternBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_CYAN).strength(2).sound(SoundType.LANTERN).noOcclusion().lightLevel(s->OrchardRules.get().lanternLight()).pushReaction(PushReaction.DESTROY)));
    static final DeferredBlock<RotatedPillarBlock> DATE_STRIPPED = block("stripped_wangquan_log", () -> new RotatedPillarBlock(wood()));
    static final DeferredBlock<WangquanBlocks.Log> DATE_LOG = block("wangquan_log", () -> new WangquanBlocks.Log(wood().randomTicks()));
    static final DeferredBlock<Block> DATE_PLANKS = block("wangquan_planks", () -> new Block(wood()));
    static final DeferredBlock<WangquanBlocks.Sapling> DATE_SAPLING = block("wangquan_sapling", () -> new WangquanBlocks.Sapling(sapling()));
    static final DeferredBlock<WangquanBlocks.Leaves> DATE_LEAVES = block("wangquan_leaves", () -> new WangquanBlocks.Leaves(leaves()));
    static final DeferredBlock<WangquanBlocks.Cluster> DATE_CLUSTER = BLOCKS.register("wangquan_cluster",
            () -> new WangquanBlocks.Cluster(sapling().sound(SoundType.CROP).noOcclusion()));
    static final DeferredItem<Item> DATE = ITEMS.registerItem("wangquan_date", p -> new Item(p.food(WangquanTree.food())));
    static {
        FEATURES.register("ningyuan_tree",NingyuanTreeFeature::new);
        FEATURES.register("wangquan_tree", WangquanTree::new);
        block("wangquan_stairs", () -> new StairBlock(DATE_PLANKS.get().defaultBlockState(), wood()));
        block("wangquan_slab", () -> new SlabBlock(wood()));
        block("wangquan_fence", () -> new FenceBlock(wood()));
        block("wangquan_fence_gate", () -> new FenceGateBlock(WoodType.ACACIA, wood()));
        block("wangquan_door", () -> new DoorBlock(BlockSetType.ACACIA, wood().noOcclusion()));
        block("wangquan_lattice", () -> new IronBarsBlock(wood().noOcclusion()));
        DISPLAY.add(DATE);
        DISPLAY.addAll(EMBRYOS);
        DISPLAY.addAll(List.of(SIGN_ITEM,HANGING_SIGN_ITEM,BOAT,CHEST_BOAT,FERTILIZER));
        TABS.register("ningyuan_orchard",()->CreativeModeTab.builder().title(Component.literal("果树与木材"))
                .icon(()->new ItemStack(SAPLING.get())).displayItems((parameters,output)->{
                    DISPLAY.forEach(item->output.accept(item.get()));
                    com.example.yuanxian.item.ModItems.NINGYUAN_FRUITS.forEach(fruit -> output.accept(fruit.get()));
                }).build());
    }
    public static void register(IEventBus bus) {
        BLOCKS.register(bus);ITEMS.register(bus);FEATURES.register(bus);PLACEMENTS.register(bus);TABS.register(bus);
        STRUCTURES.register(bus);
        PIECES.register(bus);
        bus.addListener(OrchardContent::setup);bus.addListener(OrchardContent::signTypes);
    }
    private static void signTypes(BlockEntityTypeAddBlocksEvent event) {
        event.modify(BlockEntityType.SIGN,SIGN.get(),WALL_SIGN.get());
        event.modify(BlockEntityType.HANGING_SIGN,HANGING_SIGN.get(),WALL_HANGING_SIGN.get());
    }
    private static void setup(FMLCommonSetupEvent event) {
        event.enqueueWork(()->{
            OrchardRules.get();
            ((FlowerPotBlock)Blocks.FLOWER_POT).addPlant(SAPLING.getId(),POTTED);
            var fire=(FireBlock)Blocks.FIRE;
            for(var entry:BLOCKS.getEntries()) {
                Block b=entry.get();
                if(b==BORDER.get() || b==LANTERN.get() || b==POTTED.get()) continue;
                boolean foliage=b instanceof LeavesBlock || b==BLOSSOM.get();
                fire.setFlammable(b,foliage?30:5,foliage?60:20);
                if (b instanceof SaplingBlock || b instanceof LeavesBlock)
                    ComposterBlock.COMPOSTABLES.put(b,.3F);
            }
        });
    }
    private OrchardContent() { }
}
