package com.example.yuanxian.quickuse;

import com.example.yuanxian.alchemy.MedicineRuntime;
import com.example.yuanxian.combat.CombatAttachments;
import com.example.yuanxian.combat.CombatMode;
import com.example.yuanxian.combat.CombatService;
import com.example.yuanxian.cultivation.fate.PhoenixRuntime;
import com.example.yuanxian.cultivation.meditation.MeditationManager;
import com.example.yuanxian.cultivation.meditation.MeditationStopReason;
import com.example.yuanxian.item.AlchemyPillItem;
import com.example.yuanxian.talisman.TalismanItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Map;
import java.util.WeakHashMap;

import static com.example.yuanxian.quickuse.QuickUseIntent.Action;
import static com.example.yuanxian.quickuse.QuickUseSnapshot.IDLE;
import static com.example.yuanxian.quickuse.QuickUseSnapshot.WHEEL;

@EventBusSubscriber(modid = "yuanxian")
public final class QuickUseRuntime {
    /** 服丹期间不换手，也不提前扣药。记录实际堆叠和组件副本，避免替换槽位后结算另一颗丹。 */
    private record Dose(int source, int display, ItemStack stack, ItemStack original, int start, int duration) {
        int remaining(ServerPlayer player) {
            return Math.max(0, duration - (player.tickCount - start));
        }
    }

    private static final Map<ServerPlayer, Dose> DRINKING = new WeakHashMap<>();
    private QuickUseRuntime() {}

    private static QuickSlots slots(ServerPlayer player) {
        return player.getData(CombatAttachments.QUICK_SLOTS);
    }

    private static boolean available(ServerPlayer player) {
        return player.isAlive() && !player.isRemoved() && !player.isSpectator() && !player.isSleeping()
                && !PhoenixRuntime.active(player) && player.containerMenu == player.inventoryMenu
                && player.inventoryMenu.getCarried().isEmpty();
    }

    private static boolean enabled(ServerPlayer player, int slot) {
        return CombatService.getMode(player) == CombatMode.CULTIVATION && slots(player).marked(slot);
    }

    static void handle(ServerPlayer player, QuickUseIntent intent) {
        if (!available(player)) return;
        int index = intent.index();
        QuickSlots settings = slots(player);
        if (intent.action() == Action.MARK || intent.action() == Action.UNMARK) {
            update(player, settings.mark(index, intent.action() == Action.MARK));
            return;
        }
        if (player.isUsingItem() || DRINKING.containsKey(player)
                || com.example.yuanxian.combat.runtime.CombatDodgeService.phased(player)) return;

        int source = index, display = index;
        if (intent.action() == Action.WHEEL) {
            var item = QuickUseItems.wheelItem(index);
            source = QuickUseItems.find(player.getInventory(), item);
            if (source < 0) {
                player.displayClientMessage(Component.literal("没有携带").append(item.getDescription()), true);
                return;
            }
            display = WHEEL;
            update(player, settings.select(index));
        } else if (!enabled(player, index)) {
            return;
        }

        ItemStack stack = player.getInventory().getItem(source);
        if (stack.isEmpty()) {
            player.displayClientMessage(Component.literal("这一格已用完"), true);
            return;
        }
        if (!QuickUseItems.accepts(stack.getItem())) return;
        MeditationManager.requestStop(player, MeditationStopReason.INTERACTED);
        if (stack.getItem() instanceof AlchemyPillItem pill) {
            String reason = MedicineRuntime.rejection(player, pill.effectId());
            if (reason != null) {
                player.displayClientMessage(Component.translatable(reason), true);
                return;
            }
            DRINKING.put(player, new Dose(source, display, stack, stack.copyWithCount(1),
                    player.tickCount, pill.getUseDuration(stack, player)));
            sync(player);
        } else if (stack.getItem() instanceof TalismanItem talisman && talisman.useFromSlot(player, source)) {
            // 回城符在选定石碑且传送成功后才会耗尽，届时由传送事务补位。
            afterUse(player, source, talisman);
        }
    }

    public static void interrupt(ServerPlayer player) {
        if (DRINKING.remove(player) == null) return;
        sync(player);
        player.displayClientMessage(Component.literal("服用被打断"), true);
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Dose dose = DRINKING.get(player);
        if (dose != null) advance(player, dose);

        // 主动放入物品会解除空格占位；移走整叠物品是整理背包，不应再次自动补入。
        QuickSlots settings = player.getExistingDataOrNull(CombatAttachments.QUICK_SLOTS);
        if (settings == null || settings.mask() == 0) return;
        var next = settings;
        for (int i = 0; i < QuickSlots.SIZE; i++) {
            if (settings.reserved(i) && !player.getInventory().getItem(i).isEmpty()) {
                next = next.withGhost(i, QuickSlots.EMPTY);
            }
        }
        if (next != settings) update(player, next);
    }

    private static void advance(ServerPlayer player, Dose dose) {
        var stack = player.getInventory().getItem(dose.source());
        if (!available(player) || player.isUsingItem() || MeditationManager.status(player).state().active()
                || stack != dose.stack() || stack.isEmpty()
                || !ItemStack.isSameItemSameComponents(stack, dose.original())
                || dose.display() != WHEEL && !enabled(player, dose.source())) {
            interrupt(player);
            return;
        }
        if (dose.remaining(player) > 0) return;
        DRINKING.remove(player);
        var pill = (AlchemyPillItem) stack.getItem();
        // 与手持服用共用结束校验、品质、药效、消耗和丹药天命。
        pill.finishUsingItem(stack, player.level(), player);
        afterUse(player, dose.source(), pill);
        sync(player);
    }

    public static void afterUse(ServerPlayer player, int slot, Item used) {
        Inventory inventory = player.getInventory();
        if (!slots(player).marked(slot) || !inventory.getItem(slot).isEmpty()) return;
        int source = QuickUseItems.replacement(inventory, used);
        if (source >= 0) {
            inventory.setItem(slot, inventory.removeItemNoUpdate(source));
        } else {
            update(player, slots(player).withGhost(slot, BuiltInRegistries.ITEM.getKey(used)));
        }
        inventory.setChanged();
        player.inventoryMenu.broadcastChanges();
    }

    /** 只参与原版自动入包的空槽选择，手动放置、交换及容器数字键不受影响。 */
    public static int pickupSlot(Inventory inventory, ItemStack incoming, int vanilla) {
        if (!(inventory.player instanceof ServerPlayer player)) return vanilla;
        var settings = player.getExistingDataOrNull(CombatAttachments.QUICK_SLOTS);
        if (settings == null || settings.mask() == 0) return vanilla;
        int free = vanilla;
        for (int i = 0; i < QuickSlots.SIZE; i++) {
            if (!settings.reserved(i) || !inventory.getItem(i).isEmpty()) continue;
            Item wanted = BuiltInRegistries.ITEM.get(settings.ghosts().get(i));
            if (QuickUseItems.priority(wanted, incoming.getItem()) > 0) return i;
            if (i == free) {
                do {
                    free++;
                } while (free < Inventory.INVENTORY_SIZE && !inventory.getItem(free).isEmpty());
            }
        }
        return free < Inventory.INVENTORY_SIZE ? free : -1;
    }

    private static void update(ServerPlayer player, QuickSlots next) {
        if (next == slots(player)) return;
        player.setData(CombatAttachments.QUICK_SLOTS, next);
        sync(player);
    }

    private static void sync(ServerPlayer player) {
        Dose dose = DRINKING.get(player);
        PacketDistributor.sendToPlayer(player, new QuickUseSnapshot(player.getId(),
                player.level().dimension().location(), slots(player), dose == null ? IDLE : dose.display(),
                dose == null ? 0 : dose.remaining(player), dose == null ? 0 : dose.duration()));
    }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sync(player);
    }

    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sync(player);
    }

    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            DRINKING.remove(player);
            sync(player);
        }
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) DRINKING.remove(player);
    }
}
