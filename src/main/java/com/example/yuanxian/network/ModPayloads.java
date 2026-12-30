package com.example.yuanxian.network;

import com.example.yuanxian.combat.network.CombatPayloads;
import com.example.yuanxian.cultivation.network.CultivationPayloads;
import com.example.yuanxian.entity.RideableFlyingSwordEntity;
import com.example.yuanxian.sim.runtime.net.WorldSimPayloads;
import com.example.yuanxian.worldplan.townmap.TownMapLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ModPayloads {
    private static final Logger LOGGER = LoggerFactory.getLogger(ModPayloads.class);
    /** Protocol 43 adds fate-granted ability IDs to existing binding/hotbar semantics without changing packet fields. Protocol 40 adds the owner-only four-slot combat hotbar readout. Protocol 37 adds workpiece/temper components and the forging workshop menu. Protocol 36 adds bounded held-building variant selection. Protocol 35 adds the bounded frozen-plan atlas to world-sim snapshots. Protocol 20 adds saved crafting aptitudes and server-derived quality caps to the owning snapshot (19: stele sessions). Protocol 19 adds stele screen open/close and a session token to bounded fate intents (18: fate snapshot/budget; 17: empty charging-only cancellation intent; 16: qi status and charge/release intents; 15: sect tasks; 14: scripture hall; 13: sect dialogue; 11: study progress; 10: core-technique switch). */
    // Protocol 44 adds owner-only story snapshots, NPC dialogue pages and bounded session intents.
    // Protocol 48 adds flight boost/safe landing, talisman aptitude, and formal tribulation snapshots.
    // Protocol 50 adds the handheld forging hammer and persistent shared anvil inventory.
    // Protocol 54 adds at most eight server-authored capital entries to the existing atlas section.
    // Protocol 55 adds a bounded city-ID/fingerprint intent for confirmed atlas travel.
    // Protocol 61 synchronizes the persisted NPC prodigy identity.
    // Protocol 59 adds profile v5 qualities, body-defense attributes and bounded MOCK breakthrough intents.
    // 协议64在私有修炼快照中同步长生累计加值与半点进度。
    // 协议69在 NPC 交谈和命簿人物详情中同步只读出生天赋。
    // 协议70为取物器增加有界召唤配置、测试关系操作和私有单位列表。
    // 协议71增加测试 NPC 的功法、熟练度和自动施放配置。
    // 协议76增加服务器拥有的洲域、城镇入场报幕。
    // 协议79为取物器增加蓝图选择与搭建确认。
    // 协议80增加篆纹阵投影交互与六行附魔界面。
    // 协议81在篆纹阵菜单中同步抽取费用的灵石品级。
    // 向玩家同步附近省城的地图身份与实际落点。
    // 协议96增加服务器同步的药效图标。
    // 协议104扩充器谱同步，并移开锻器台的器谱按钮区间。
    // 协议114增加东荒剑坪熟练度转移。
    // 协议115增加军帖、战况及战后关令的只读同步。
    // 协议117增加品质取物器的玩家功法操作与回执。
    // 协议118在原版配方之前同步服务端校验过的制作和交易规则。
    // 协议119增加面板觉醒、灵石袋和街市交易。
    // 协议124增加舆图的高程、道路、矿场和村落，并同步个人标记与古迹。
    // 协议125按功法 ID 同步修士详情、心法栏位与本人熟练度。
    // 协议126为买卖界面增加店主信息、限购状态和货单刷新。
    // 伤害飘字单独发给出手者，公共命中表现包仍不携带伤害数值。
    // 协议133要求双方采用同一版场地构件目录和照魄孔雀的单部位实体布局。
    // 协议134将住宅报价改为洞天石坪布局，请求只含离岛或建造意图。
    // 协议138按注册 ID 提交玩家天命，新增点将幡、战影与拳形同步。
    public static final String PROTOCOL_VERSION = "143";

    private ModPayloads() {
    }

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener(ModPayloads::registerPayloadHandlers);
    }

    private static void registerPayloadHandlers(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);
        com.example.yuanxian.cultivation.fate.MartialNetwork.register(registrar);
        com.example.yuanxian.cultivation.fate.SwordSpiritNetwork.register(registrar);
        registrar.playToClient(com.example.yuanxian.tuning.TuningPayload.TYPE, com.example.yuanxian.tuning.TuningPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> com.example.yuanxian.tuning.GameplayTuning.receive(payload)));
        registrar.playToClient(com.example.yuanxian.tide.TideViewFrame.TYPE,
                com.example.yuanxian.tide.TideViewFrame.STREAM_CODEC,
                (frame, context) -> context.enqueueWork(() -> com.example.yuanxian.tide.TideViewFrame.receive(frame)));
        com.example.yuanxian.worldplan.landmark.DonghuangTransferIntent.register(registrar);
        com.example.yuanxian.spiritstone.OpenSpiritStoneBag.register(registrar);
        com.example.yuanxian.quickuse.QuickUseIntent.register(registrar);
        com.example.yuanxian.exploration.treasure.FragmentFocusPayload.register(registrar);
        registrar.playToClient(MedicineEffectsPayload.TYPE, MedicineEffectsPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> MedicineEffectsPayload.receive(payload)));
        registrar.playToClient(ImplementMotionPayload.TYPE, ImplementMotionPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> ImplementMotionPayload.receive(payload)));
        registrar.playToServer(com.example.yuanxian.enchanting.SealProjectionIntent.TYPE,
                com.example.yuanxian.enchanting.SealProjectionIntent.STREAM_CODEC,
                (intent, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) intent.handle(player);
                }));
        registrar.playToClient(com.example.yuanxian.arrival.ArrivalPayload.TYPE,
                com.example.yuanxian.arrival.ArrivalPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> com.example.yuanxian.arrival.ArrivalPayload.receive(payload)));
        registrar.playToServer(TestUnitPayload.TYPE, TestUnitPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) com.example.yuanxian.item.TestUnitRuntime.request(player, payload);
                }));
        registrar.playToClient(TestUnitSnapshotPayload.TYPE, TestUnitSnapshotPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> TestUnitSnapshotPayload.receive(payload)));
        registrar.playToClient(com.example.yuanxian.cultivation.fate.SpiritBodyStatusPayload.TYPE,
                com.example.yuanxian.cultivation.fate.SpiritBodyStatusPayload.STREAM_CODEC,
                (p,c)->c.enqueueWork(()->com.example.yuanxian.cultivation.fate.SpiritBodyStatusPayload.receive(p)));
        registrar.playToClient(com.example.yuanxian.cultivation.fate.PhoenixFormPayload.TYPE,
                com.example.yuanxian.cultivation.fate.PhoenixFormPayload.STREAM_CODEC,
                (p,c)->c.enqueueWork(()->com.example.yuanxian.cultivation.fate.PhoenixFormPayload.receive(p)));
        registrar.playToClient(com.example.yuanxian.worldplan.atlas.AtlasNotes.TYPE,
                com.example.yuanxian.worldplan.atlas.AtlasNotes.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> com.example.yuanxian.worldplan.atlas.AtlasNotes.receive(payload)));
        registrar.playToServer(com.example.yuanxian.worldplan.atlas.AtlasPinIntent.TYPE,
                com.example.yuanxian.worldplan.atlas.AtlasPinIntent.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player)
                        com.example.yuanxian.wilderness.dungeon.AtlasJournal.edit(player, payload);
                }));
        registrar.playToServer(AtlasSectTravelPayload.TYPE,AtlasSectTravelPayload.STREAM_CODEC,
                (payload,context)->context.enqueueWork(()->{
                    if(context.player() instanceof net.minecraft.server.level.ServerPlayer player)
                        com.example.yuanxian.worldplan.travel.AtlasCityTravelService.requestSect(player,payload);
                }));
        registrar.playToServer(AtlasCityTravelPayload.TYPE,AtlasCityTravelPayload.STREAM_CODEC,
                (payload,context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player)
                        com.example.yuanxian.worldplan.travel.AtlasCityTravelService.request(player,payload);
                }));
        registrar.playToClient(com.example.yuanxian.cultivation.tribulation.TribulationStatusPayload.TYPE,
                com.example.yuanxian.cultivation.tribulation.TribulationStatusPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> com.example.yuanxian.cultivation.tribulation.TribulationStatusPayload.receive(payload)));
        com.example.yuanxian.sim.runtime.player.MentorTrial.registerPayloads(registrar);
        registrar.playToClient(com.example.yuanxian.npc.NpcDialoguePayload.TYPE,
                com.example.yuanxian.npc.NpcDialoguePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> com.example.yuanxian.npc.NpcDialoguePayload.receive(payload)));
        registrar.playToServer(com.example.yuanxian.npc.NpcDialogueIntent.TYPE,
                com.example.yuanxian.npc.NpcDialogueIntent.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer p) com.example.yuanxian.npc.NpcDialogue.choose(p, payload);
                }));
        registrar.playToServer(CourtyardVariantPayload.TYPE,CourtyardVariantPayload.STREAM_CODEC,(payload,context)->{
            if(context.player() instanceof ServerPlayer player)context.enqueueWork(()->
                    com.example.yuanxian.courtyard.CourtyardAssemblyItem.select(player,
                            payload.offhand()?net.minecraft.world.InteractionHand.OFF_HAND:net.minecraft.world.InteractionHand.MAIN_HAND,
                            payload.item(),payload.variant()));
        });
        registrar.playToClient(com.example.yuanxian.housing.HousingOffer.TYPE,com.example.yuanxian.housing.HousingOffer.STREAM_CODEC,
            (payload,context)->context.enqueueWork(()->com.example.yuanxian.housing.HousingOffer.receive(payload)));
        registrar.playToServer(com.example.yuanxian.housing.HousingIntent.TYPE,com.example.yuanxian.housing.HousingIntent.STREAM_CODEC,
            (payload,context)->context.enqueueWork(()->{if(context.player() instanceof ServerPlayer p)com.example.yuanxian.housing.HousingRuntime.choose(p,payload);}));
        registrar.playToServer(QualityPickerArrayPayload.TYPE, QualityPickerArrayPayload.STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player)
                        com.example.yuanxian.item.QualityPickerArrays.request(player, payload.selection(), payload.ticket());
                }));
        registrar.playToServer(TechniquePickerPayload.TYPE, TechniquePickerPayload.STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player)
                        com.example.yuanxian.item.TechniquePicker.request(player, payload);
                }));
        registrar.playToClient(TechniquePickerPayload.Feedback.TYPE, TechniquePickerPayload.Feedback.STREAM_CODEC,
                (feedback, context) -> context.enqueueWork(feedback::receive));
        registrar.playToServer(RealmPickerPayload.TYPE, RealmPickerPayload.STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player)
                        com.example.yuanxian.item.RealmPicker.request(player, payload);
                }));
        registrar.playToClient(RealmPickerPayload.Feedback.TYPE, RealmPickerPayload.Feedback.STREAM_CODEC,
                (feedback, context) -> context.enqueueWork(feedback::receive));
        registrar.playToServer(QualityPickerPayload.TYPE, QualityPickerPayload.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) context.enqueueWork(() ->
                    com.example.yuanxian.item.QualityPicker.give(player, payload.item(), payload.quality(), payload.trait(), payload.fullStack()));
        });
        registrar.playToServer(
                FlyingSwordInputPayload.TYPE,
                FlyingSwordInputPayload.STREAM_CODEC,
                ModPayloads::handleFlyingSwordInput);
        registrar.playToServer(com.example.yuanxian.sim.runtime.commerce.CommerceIntentPayload.TYPE,
                com.example.yuanxian.sim.runtime.commerce.CommerceIntentPayload.STREAM_CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) context.enqueueWork(() -> {
                        if (player.containerMenu instanceof com.example.yuanxian.sim.runtime.commerce.CommerceMenu menu)
                            menu.act(player, payload);
                        else if (player.containerMenu instanceof com.example.yuanxian.market.MarketMenu market)
                            market.buy(player, payload);
                    });
                });
        registrar.playToServer(FlyingSwordRecallPayload.TYPE, FlyingSwordRecallPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer p
                            && p.isAlive() && !p.isRemoved()
                            && p.getVehicle() instanceof RideableFlyingSwordEntity sword && sword.isOwnedBy(p)
                            && sword.hasPassenger(p) && sword.level() == p.level())
                        sword.requestLanding();
                }));
        CultivationPayloads.register(registrar);
        CombatPayloads.register(registrar);
        WorldSimPayloads.register(registrar);
        com.example.yuanxian.story.net.StoryPayloads.register(registrar);
        registrar.playToClient(TownMapLocation.TYPE, TownMapLocation.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> TownMapLocation.receive(payload)));
        LOGGER.info(
                "Payload handlers registered: flying-sword input, cultivation snapshots (time with month, profile v5)/intents/core-technique switch/status with study progress, combat intents/snapshots/actions, world-sim queries/snapshots, confirmed atlas city travel, and the sect dialogue/intent (protocol {})",
                PROTOCOL_VERSION);
    }

    private static void handleFlyingSwordInput(
            FlyingSwordInputPayload payload,
            IPayloadContext context) {
        if (!payload.hasOnlyKnownFlags() || !(context.player() instanceof ServerPlayer player)) {
            return;
        }
        if (!(player.getVehicle() instanceof RideableFlyingSwordEntity sword)
                || !sword.hasPassenger(player)
                || !sword.isOwnedBy(player)
                || sword.level() != player.level()
                || !player.isAlive()
                || player.isRemoved()) {
            return;
        }

        sword.acceptInput(player, payload.flags(), player.serverLevel().getGameTime());
    }
}
