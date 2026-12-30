package com.example.yuanxian.client.cultivation;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.client.hmenu.HMenuScreen;
import com.example.yuanxian.client.sim.ClientWorldSimState;
import com.example.yuanxian.cultivation.TrialInteraction;
import com.example.yuanxian.cultivation.meditation.MeditationStatus;
import com.example.yuanxian.cultivation.meditation.MeditationStopReason;
import com.example.yuanxian.cultivation.meditation.StageBreakthroughPillItem;
import com.example.yuanxian.item.ModItems;
import com.example.yuanxian.cultivation.nascent.NascentTrial;
import com.example.yuanxian.cultivation.network.CultivationSnapshotReceiver;
import com.example.yuanxian.cultivation.network.CultivationTimeSnapshotReceiver;
import com.example.yuanxian.cultivation.network.MeditationIntentAction;
import com.example.yuanxian.cultivation.network.MeditationStatusReceiver;
import com.example.yuanxian.cultivation.network.NascentStatusPayload;
import com.example.yuanxian.cultivation.network.SpiritTrialIntentPayload;
import com.example.yuanxian.cultivation.network.SpiritTrialStatusPayload;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(
        modid = YuanxianMod.MOD_ID,
        value = Dist.CLIENT)
public final class ClientCultivationEvents {
    private static NascentStatusPayload nascent = new NascentStatusPayload(NascentTrial.Phase.INACTIVE, 0);

    private static SpiritTrialStatusPayload spirit = SpiritTrialStatusPayload.IDLE;
    private static boolean useWasDown;
    private static boolean holdingPillUse;

    static {
        SpiritTrialStatusPayload.installReceiver(value -> spirit = value);
        NascentStatusPayload.installReceiver(value -> nascent = value);
        CultivationSnapshotReceiver.install(ClientCultivationState::replace);
        CultivationTimeSnapshotReceiver.install(ClientCultivationState::replaceTime);
        MeditationStatusReceiver.install(ClientCultivationEvents::receiveMeditationStatus);
        com.example.yuanxian.cultivation.network.AwakeningScreenReceiver.install(ClientAwakening::open);
    }

    /** Eagerly installs owning-client receivers from the actual client mod entry point. */
    public static void initialize() { }

    public static NascentStatusPayload nascent() { return nascent; }
    public static boolean spiritTrialActive() { return spirit.active(); }

    static SpiritTrialStatusPayload.Action spiritAction() {
        return spirit.action();
    }

    // 吃掉最后一颗后手中可能已空。松键前不再触发地面或副手交互，避免打断刚开始的静坐。
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void suppressHeldPillUse(InputEvent.InteractionKeyMappingTriggered event) {
        if (event.isUseItem() && holdingPillUse) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    @SubscribeEvent
    static void onTrialUse(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem() || event.getHand() != InteractionHand.MAIN_HAND) return;
        boolean shatter = nascent.phase() == NascentTrial.Phase.READY;
        if (!shatter && spirit.action() == SpiritTrialStatusPayload.Action.NONE) return;
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || !mc.isWindowActive() || !TrialInteraction.available(mc.player)
                || mc.hitResult == null || mc.hitResult.getType() != HitResult.Type.MISS) return;

        event.setCanceled(true);
        event.setSwingHand(false);
        // 按住使用键不能替玩家确认下一次落雷或散婴。
        if (useWasDown) return;
        useWasDown = true;
        if (shatter) ClientCultivationIntentSender.send(MeditationIntentAction.NASCENT_SHATTER);
        else PacketDistributor.sendToServer(new SpiritTrialIntentPayload(spirit.attempt(), spirit.strike(), spirit.action()));
    }

    private ClientCultivationEvents() {
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        nascent = new NascentStatusPayload(NascentTrial.Phase.INACTIVE, 0);
        spirit = SpiritTrialStatusPayload.IDLE;
        useWasDown = false;
        holdingPillUse = false;
        ClientCultivationState.clear();
        ClientAwakening.clear();
        ClientWorldSimState.clear();
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        useWasDown = minecraft.options.keyUse.isDown();
        if (!useWasDown || minecraft.player == null) {
            holdingPillUse = false;
        } else if (minecraft.player.isUsingItem()) {
            var stack = minecraft.player.getUseItem();
            holdingPillUse = stack.is(ModItems.PILL_ZHUJI.get()) || stack.getItem() instanceof StageBreakthroughPillItem;
        }
        SpiritGroundParticles.tick(minecraft);
        while (ClientCultivationKeyMappings.OPEN_PROFILE.consumeClick()) {
            if (minecraft.player != null && minecraft.screen == null) {
                HMenuScreen.open();
            }
        }
        consumeIntent(
                minecraft,
                ClientCultivationKeyMappings.START_NORMAL_MEDITATION,
                MeditationIntentAction.START_NORMAL);
        consumeIntent(
                minecraft,
                ClientCultivationKeyMappings.START_SPIRIT_MEDITATION,
                MeditationIntentAction.START_SPIRIT);
        consumeIntent(
                minecraft,
                ClientCultivationKeyMappings.STOP_MEDITATION,
                MeditationIntentAction.STOP);
    }

    private static void consumeIntent(
            Minecraft minecraft,
            net.minecraft.client.KeyMapping key,
            MeditationIntentAction action) {
        while (key.consumeClick()) {
            if (minecraft.player != null && minecraft.screen == null) {
                ClientCultivationIntentSender.send(action);
            }
        }
    }

    private static void receiveMeditationStatus(MeditationStatus status) {
        ClientCultivationState.replaceMeditation(status);
        if (status.reason() == MeditationStopReason.NONE) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            String key = "message.yuanxian.cultivation.session."
                    + status.reason().name().toLowerCase(Locale.ROOT);
            minecraft.player.displayClientMessage(Component.translatable(key), true);
        }
    }
}
