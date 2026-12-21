package com.example.yuanxian.client.combat;

import com.example.yuanxian.combat.CombatMode;
import com.example.yuanxian.client.cultivation.ClientCultivationKeyMappings;
import com.example.yuanxian.quickuse.QuickSlots;
import com.example.yuanxian.quickuse.QuickUseIntent;
import com.example.yuanxian.quickuse.QuickUseItems;
import com.example.yuanxian.quickuse.QuickUseSnapshot;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.IdentityHashMap;
import java.util.Map;

import static com.example.yuanxian.quickuse.QuickUseIntent.Action;

@EventBusSubscriber(modid = "yuanxian", value = Dist.CLIENT)
public final class ClientQuickUse {
    static final QuickWheel WHEEL = new QuickWheel();
    private static final Map<Item, Integer> DURATIONS = new IdentityHashMap<>();
    private static QuickUseSnapshot view;
    private static long received;

    private ClientQuickUse() {}

    static void install() {
        QuickUseSnapshot.install(snapshot -> {
            var mc = Minecraft.getInstance();
            if (mc.player == null || snapshot.entityId() != mc.player.getId() || mc.level == null
                    || !snapshot.dimension().equals(mc.level.dimension().location())) return;
            view = snapshot;
            received = ClientCombatClock.ticks();
        });
    }

    static QuickSlots slots() {
        return view == null ? QuickSlots.DEFAULT : view.slots();
    }

    public static void cooldown(Item item, int duration) {
        if (!QuickUseItems.accepts(item)) return;
        if (duration > 0) DURATIONS.put(item, duration);
        else DURATIONS.remove(item);
    }

    static int remaining(Item item, float fraction) {
        return (int) Math.ceil(fraction * DURATIONS.getOrDefault(item, 0));
    }

    static float progress(int display, float partial) {
        if (view == null || view.drinking() != display || view.duration() == 0) return 0;
        double elapsed = ClientCombatClock.now(partial) - received;
        return (float) Math.clamp(1 - (view.remaining() - elapsed) / view.duration(), 0, 1);
    }

    static void mark(int index) {
        send(slots().marked(index) ? Action.UNMARK : Action.MARK, index);
    }

    private static void send(Action action, int index) {
        PacketDistributor.sendToServer(new QuickUseIntent(action, index));
    }

    private static boolean playing(Minecraft mc) {
        return mc.player != null && mc.level != null && mc.player.isAlive() && !mc.player.isSpectator()
                && mc.screen == null && mc.getOverlay() == null && !mc.isPaused() && mc.isWindowActive();
    }

    static boolean quick(Minecraft mc, int slot) {
        if (!slots().marked(slot) || ClientCombatState.mode() != CombatMode.CULTIVATION) return false;
        var stack = mc.player.getInventory().getItem(slot);
        return stack.isEmpty() || QuickUseItems.accepts(stack.getItem());
    }

    @SubscribeEvent public static void key(InputEvent.Key event) {
        input(InputConstants.getKey(event.getKey(), event.getScanCode()), event.getAction());
    }

    @SubscribeEvent public static void button(InputEvent.MouseButton.Post event) {
        input(InputConstants.Type.MOUSE.getOrCreate(event.getButton()), event.getAction());
    }

    /** NeoForge 在原版排入点击之后发事件。只取走本次速用点击，保留背包换位和创造栏存取。 */
    private static void input(InputConstants.Key key, int action) {
        var mc = Minecraft.getInstance();
        if (!playing(mc)) {
            WHEEL.cancel();
            return;
        }
        var wheelKey = ClientCombatKeyMappings.QUICK_WHEEL;
        if (!wheelKey.isUnbound() && wheelKey.getKey().equals(key)) {
            if (action == InputConstants.RELEASE) {
                int chosen = WHEEL.release(Util.getMillis(), slots().wheel());
                if (chosen >= 0) send(Action.WHEEL, chosen);
            } else if (wheelKey.consumeClick()) {
                // 原版选项可能仍保存灵石修炼的 B。避免一次按键同时开始修炼并消耗背包物品。
                var meditation = ClientCultivationKeyMappings.START_SPIRIT_MEDITATION;
                if (meditation.getKey().equals(key) && meditation.consumeClick()) {
                    WHEEL.cancel();
                    if (action == InputConstants.PRESS) {
                        mc.player.displayClientMessage(Component.literal("丹符轮盘与灵石修炼按键冲突，请在按键设置中改绑其中一项"), true);
                    }
                } else if (action == InputConstants.PRESS) {
                    WHEEL.press(Util.getMillis());
                }
            }
            return;
        }
        if (action == InputConstants.RELEASE || slots().mask() == 0
                || mc.player.isCreative() && (mc.options.keySaveHotbarActivator.isDown()
                || mc.options.keyLoadHotbarActivator.isDown())) return;
        for (int i = 0; i < QuickSlots.SIZE; i++) {
            var mapping = mc.options.keyHotbarSlots[i];
            if (mapping.isUnbound() || !mapping.getKey().equals(key) || !quick(mc, i)) continue;
            if (mapping.consumeClick() && action == InputConstants.PRESS) send(Action.HOTBAR, i);
            return;
        }
    }

    static boolean open() {
        return WHEEL.open(Util.getMillis());
    }

    public static boolean move(double dx, double dy) {
        if (!open()) return false;
        var mc = Minecraft.getInstance();
        if (!playing(mc)) {
            WHEEL.cancel();
            return false;
        }
        var window = mc.getWindow();
        WHEEL.move(dx * window.getGuiScaledWidth() / window.getScreenWidth(),
                dy * window.getGuiScaledHeight() / window.getScreenHeight());
        return true;
    }

    @SubscribeEvent public static void scroll(InputEvent.MouseScrollingEvent event) {
        var mc = Minecraft.getInstance();
        if (!playing(mc)) return;
        if (open()) {
            event.setCanceled(true);
            return;
        }
        if (slots().mask() == 0 || ClientCombatState.mode() != CombatMode.CULTIVATION) return;
        double amount = event.getScrollDeltaY() == 0 ? -event.getScrollDeltaX() : event.getScrollDeltaY();
        if (amount == 0) return;
        event.setCanceled(true);
        cycle(mc, amount > 0 ? -1 : 1);
    }

    private static void cycle(Minecraft mc, int step) {
        var inventory = mc.player.getInventory();
        for (int n = 1; n <= QuickSlots.SIZE; n++) {
            int next = Math.floorMod(inventory.selected + n * step, QuickSlots.SIZE);
            if (!quick(mc, next)) {
                inventory.selected = next;
                return;
            }
        }
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (!playing(mc)) {
            WHEEL.cancel();
            return;
        }
        if (quick(mc, mc.player.getInventory().selected)) cycle(mc, 1);
    }

    @SubscribeEvent public static void screen(ScreenEvent.Opening event) { WHEEL.cancel(); }

    @SubscribeEvent public static void leave(ClientPlayerNetworkEvent.LoggingOut event) {
        view = null;
        DURATIONS.clear();
        WHEEL.cancel();
    }
}
