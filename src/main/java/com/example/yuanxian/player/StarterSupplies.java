package com.example.yuanxian.player;

import com.example.yuanxian.item.ModItems;
import com.example.yuanxian.talisman.TalismanContent;
import com.example.yuanxian.worldplan.runtime.WorldPlanRuntime;
import com.mojang.serialization.Codec;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** 每个世界分别保存玩家的领取记录；重连和死亡均不刷新初始物资。 */
public final class StarterSupplies {
    private static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, "yuanxian");
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Boolean>> RECEIVED =
            TYPES.register("starter_supplies_received", () -> AttachmentType.builder(() -> false)
                    .serialize(Codec.BOOL).copyOnDeath().build());
    private static final DeferredHolder<AttachmentType<?>, AttachmentType<Boolean>> MINE_RECEIVED =
            TYPES.register("mine_talisman_received", () -> AttachmentType.builder(() -> false)
                    .serialize(Codec.BOOL).copyOnDeath().build());
    private static final ModConfigSpec SPEC;
    private static final ModConfigSpec.IntValue COOKED_BEEF_COUNT;
    private static final ModConfigSpec.IntValue TORCH_COUNT;
    private static final ModConfigSpec.BooleanValue STARTER_GEAR_ENABLED;

    static {
        var builder = new ModConfigSpec.Builder();
        COOKED_BEEF_COUNT = builder.comment("每名玩家首次进入这个世界时获得的熟牛排数量。")
                .defineInRange("cookedBeefCount", 16, 1, 64);
        TORCH_COUNT = builder.comment("首次发放物资时赠送的火把数量，设为 0 时不发。")
                .defineInRange("torchCount", 32, 0, 64);
        STARTER_GEAR_ENABLED = builder.comment("首次发放物资时附带一套开局装备。")
                .define("starterGearEnabled", true);
        SPEC = builder.build();
    }

    private StarterSupplies() {}

    public static void register(IEventBus bus, ModContainer container) {
        TYPES.register(bus);
        container.registerConfig(ModConfig.Type.SERVER, SPEC, "yuanxian-starter-supplies-server.toml");
        NeoForge.EVENT_BUS.addListener(StarterSupplies::login);
    }

    private static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        boolean supplied = player.getData(RECEIVED);
        if (!supplied) giveGear(player);
        if (player.getData(MINE_RECEIVED)) return;
        var server = player.serverLevel().getServer();
        if (!server.getWorldData().worldGenOptions().generateStructures()) return;
        var survey = WorldPlanRuntime.generator(server.overworld())
                .flatMap(g -> g.starterMine().cavernSnapshot()).orElse(null);
        // 已领过物资且矿场从一开始就存在的玩家，不能靠更新或重登再领一次。
        if (survey == null || survey.plot().isEmpty() || (supplied && !survey.shelves())) return;
        var talisman = TalismanContent.MINE.get();
        if (!player.getInventory().contains(stack -> stack.is(talisman)))
            player.getInventory().placeItemBackInInventory(new ItemStack(talisman));
        player.setData(MINE_RECEIVED, true);
    }

    private static void giveGear(ServerPlayer player) {
        List<ItemStack> gear = STARTER_GEAR_ENABLED.get() ? StarterGear.create() : List.of();
        player.setData(RECEIVED, true);
        // 原版背包入口会把放不下的余量掉在玩家脚边，不覆盖已有物品。手册排在最前，新玩家进门就拿在手里。
        player.getInventory().placeItemBackInInventory(new ItemStack(ModItems.CULTIVATION_HANDBOOK.get()));
        gear.forEach(player.getInventory()::placeItemBackInInventory);
        player.getInventory().placeItemBackInInventory(new ItemStack(Items.COOKED_BEEF, COOKED_BEEF_COUNT.get()));
        player.getInventory().placeItemBackInInventory(new ItemStack(TalismanContent.DONGTIAN.get()));
        int torches = TORCH_COUNT.get();
        if (torches > 0) player.getInventory().placeItemBackInInventory(new ItemStack(Items.TORCH, torches));
    }
}
