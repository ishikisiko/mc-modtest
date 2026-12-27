package com.example.yuanxian.talisman;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import com.example.yuanxian.cultivation.CultivationService;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.common.NeoForge;

/** 独立注册族，减少三个并行 demo 的共享文件冲突。 */
public final class TalismanContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks("yuanxian");
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("yuanxian");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "yuanxian");
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, "yuanxian");
    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, "yuanxian");
    private static final DeferredRegister<net.neoforged.neoforge.attachment.AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.ATTACHMENT_TYPES, "yuanxian");
    public static final Supplier<TalismanDeskBlock> DESK = BLOCKS.registerBlock("talisman_desk", TalismanDeskBlock::new,
            BlockBehaviour.Properties.of().strength(2.5F).noOcclusion().sound(SoundType.WOOD).pushReaction(PushReaction.BLOCK));
    public static final Supplier<BlockItem> DESK_ITEM = ITEMS.registerItem("talisman_desk", p -> new BlockItem(DESK.get(), p.stacksTo(1)));
    public static final Supplier<Item> PAPER = ITEMS.registerSimpleItem("talisman_paper");
    public static final Supplier<Item> INK = ITEMS.registerSimpleItem("spiritual_ink");
    // 开局物资单独注册，不进入制符案与拓符阵的符式列表。
    public static final Supplier<CavernTalismanItem> MINE = ITEMS.registerItem("talisman_mine",
            p -> new CavernTalismanItem(p.stacksTo(1)));
    public static final Supplier<DongtianTalismanItem> DONGTIAN = ITEMS.registerItem("talisman_dongtian",
            DongtianTalismanItem::new);
    public record Variant(TalismanForm form, int realm) {
        public String itemId() {
            String base = "talisman_" + form.id();
            return realm < 2 ? base : base + "_" + TalismanRules.get().realms().get(realm - 1).id();
        }

        public Component name() { return Component.translatable("item.yuanxian." + itemId()); }
        public boolean allows(ServerPlayer player) {
            if (realm == 0) return true;
            var current = CultivationService.getProfile(player).realmId();
            var realms = TalismanRules.get().realms();
            for (int i = realm - 1; i < realms.size(); i++) {
                if (current.getNamespace().equals("yuanxian") && current.getPath().equals(realms.get(i).id()))
                    return true;
            }
            return false;
        }
    }

    private static List<Variant> variants() {
        var variants = new ArrayList<Variant>();
        for (var form : TalismanForm.values()) variants.add(new Variant(form, form.battle() ? 1 : 0));
        for (int realm = 2; realm <= TalismanRules.get().realms().size(); realm++)
            for (var form : TalismanForm.values()) if (form.battle()) variants.add(new Variant(form, realm));
        return List.copyOf(variants);
    }

    public static final List<Variant> VARIANTS = variants();
    public static final int FORMULA_COUNT = VARIANTS.size();
    private static final List<Supplier<TalismanItem>> FORMULAS = VARIANTS.stream()
            .<Supplier<TalismanItem>>map(variant -> ITEMS.registerItem(variant.itemId(), p -> new TalismanItem(p, variant)))
            .toList();
    public static final Supplier<TalismanItem> LIGHTNING = FORMULAS.get(TalismanForm.LIGHTNING.ordinal());
    public static final Supplier<TalismanItem> SNARE = FORMULAS.get(TalismanForm.SNARE.ordinal());
    public static final Supplier<TalismanItem> WARD = FORMULAS.get(TalismanForm.WARD.ordinal());
    public static final Supplier<TalismanItem> HOME = FORMULAS.get(TalismanForm.HOME.ordinal());
    public static final Supplier<TalismanItem> RECALL = FORMULAS.get(TalismanForm.RECALL.ordinal());
    public static final Supplier<net.neoforged.neoforge.attachment.AttachmentType<RecallMark>> RECALL_MARK =
            ATTACHMENTS.register("talisman_recall_mark", () -> net.neoforged.neoforge.attachment.AttachmentType
                    .builder(() -> RecallMark.EMPTY).serialize(RecallMark.CODEC).copyOnDeath().build());
    public static final Supplier<DataComponentType<Integer>> QUALITY = COMPONENTS.registerComponentType("talisman_quality",
            b -> b.persistent(Codec.intRange(1, 4)).networkSynchronized(ByteBufCodecs.VAR_INT.map(TalismanQuality::require, TalismanQuality::require)));
    public static final Supplier<BlockEntityType<TalismanDeskBlockEntity>> DESK_ENTITY = ENTITIES.register("talisman_desk",
            () -> BlockEntityType.Builder.of(TalismanDeskBlockEntity::new, DESK.get()).build(null));
    public static final Supplier<MenuType<TalismanMenu>> MENU = MENUS.register("talisman_desk",
            () -> new MenuType<>(TalismanMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final Supplier<MenuType<TalismanTravelMenu>> TRAVEL_MENU = MENUS.register("talisman_travel",
            () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(TalismanTravelMenu::new));
    private TalismanContent() { }
    public static String formulaId(int index) {
        return VARIANTS.get(index).itemId().substring("talisman_".length());
    }
    static TalismanItem baseItem(TalismanForm form) {
        return FORMULAS.get(form.ordinal()).get();
    }
    static void startCooldown(ServerPlayer player, TalismanForm form) {
        int ticks = TalismanRules.get().use("cooldown_ticks");
        // 原版按物品同步遮罩。同一符式的各境界是不同物品，品质则是堆叠组件。
        for (int i = 0; i < VARIANTS.size(); i++) {
            if (VARIANTS.get(i).form() == form) player.getCooldowns().addCooldown(FORMULAS.get(i).get(), ticks);
        }
    }
    public static ItemStack result(int recipe, int quality) {
        ItemStack stack = new ItemStack(FORMULAS.get(recipe).get());
        TalismanQuality.apply(stack, quality); return stack;
    }
    public static void register(IEventBus bus) {
        BLOCKS.register(bus); ITEMS.register(bus); ENTITIES.register(bus); MENUS.register(bus); COMPONENTS.register(bus); ATTACHMENTS.register(bus);
        com.example.yuanxian.talisman.array.TalismanArrayContent.register(bus);
        TalismanRuntime.register();
        NeoForge.EVENT_BUS.addListener(TalismanCommands::register);
    }
    public static void creative(net.minecraft.world.item.CreativeModeTab.Output output) {
        output.accept(DESK_ITEM.get()); output.accept(PAPER.get()); output.accept(INK.get());
        FORMULAS.forEach(form -> output.accept(form.get()));
        output.accept(MINE.get());
        output.accept(DONGTIAN.get());
        com.example.yuanxian.talisman.array.TalismanArrayContent.creative(output);
    }
}
