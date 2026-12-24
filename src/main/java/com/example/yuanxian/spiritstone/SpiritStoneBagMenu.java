package com.example.yuanxian.spiritstone;

import com.example.yuanxian.sim.runtime.commerce.CommerceMenus;
import com.example.yuanxian.storagebag.BagLayout;
import com.example.yuanxian.storagebag.BagPage;
import java.math.BigInteger;
import java.util.ArrayList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class SpiritStoneBagMenu extends WalletMenu {
    public static final int TOGGLE = 0, PREVIOUS = 1, NEXT = 2, TAKE = 3;
    // 高位保留交易序号，低 16 位区分每一行的取一枚和取一叠。
    private static final int ACTIONS = 1 << 16;
    private static final int MAX_PAGE_SIZE = (ACTIONS - TAKE) / 2;
    private final String source;
    private final BagPage page = new BagPage(3, MAX_PAGE_SIZE);
    private ItemStack snapshot;

    public SpiritStoneBagMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, buf.readUtf(160));
    }

    SpiritStoneBagMenu(int id, Inventory inventory, String source) {
        super(CommerceMenus.BAG.get(), id, inventory, BagLayout.LEDGER_COLUMN, 194, inventoryIndex(inventory, source));
        this.source = source;
        addDataSlot(page);
        snapshot = bag().copy();
    }

    private static int inventoryIndex(Inventory inventory, String source) {
        for (int i = 0; i < inventory.getContainerSize(); i++) if (source.equals("inventory:" + i)) return i;
        return -1;
    }

    public ItemStack bag() {
        for (var slot : SpiritStoneSources.slots(inventory.player, true)) {
            if (slot.key().equals(source)) return slot.read().get();
        }
        return ItemStack.EMPTY;
    }

    public boolean arrange(BagLayout layout) {
        layoutInventory(layout.width(), layout.height());
        return page.resize(Math.min(layout.pageSize(), MAX_PAGE_SIZE));
    }

    public int resizeButton() { return page.resizeButton(); }
    public int page() { return page.get(); }
    public int pageSize() { return page.size(); }
    public int pages(int size) { return page.pages(size); }
    public int firstEntry() { return page.first(); }

    @Override public boolean stillValid(Player player) {
        return super.stillValid(player) && (player.level().isClientSide() || SpiritStoneStorage.isBag(bag()));
    }

    @Override public void broadcastChanges() {
        if (inventory.player instanceof ServerPlayer) {
            var current = bag();
            if (!ItemStack.matches(current, snapshot)) {
                snapshot = current.copy();
                page.set(Math.min(page(), pages(SpiritStoneStorage.entries(current).size()) - 1));
                advance(Result.READY);
            }
        }
        super.broadcastChanges();
    }

    // An old double-click must never withdraw the next row after the first one was emptied.
    public int button(int action) { return sequence() * ACTIONS + action; }

    @Override public boolean clickMenuButton(Player player, int button) {
        if (!(player instanceof ServerPlayer) || player.containerMenu != this || !stillValid(player)) return false;
        if (button < 0) {
            int first = firstEntry();
            if (!page.resize(-button)) return false;
            if (first != firstEntry()) advance(Result.READY);
            return true;
        }
        if (!getCarried().isEmpty() || button / ACTIONS != sequence()) return false;
        var bag = bag();
        if (!ItemStack.matches(snapshot, bag)) { broadcastChanges(); return false; }
        int action = button % ACTIONS;
        int pages = pages(SpiritStoneStorage.entries(bag).size());
        Result result = Result.READY;
        if (action == TOGGLE) {
            result = toggle(player, bag);
        } else if (action == PREVIOUS && page() > 0) {
            page.set(page() - 1);
        } else if (action == NEXT && page() + 1 < pages) {
            page.set(page() + 1);
        } else if (action >= TAKE && action < TAKE + 2 * pageSize()) {
            int index = firstEntry() + (action - TAKE) / 2;
            if (index >= SpiritStoneStorage.entries(bag).size()) return false;
            result = withdraw(player, bag, index, (action - TAKE) % 2 == 1);
        } else return false;
        snapshot = bag().copy();
        page.set(Math.min(page(), pages(SpiritStoneStorage.entries(snapshot).size()) - 1));
        finish(result);
        return true;
    }

    public static Result toggle(Player player, ItemStack bag) {
        var access = SpiritStoneSources.open(player);
        int index = access.indexOf(bag);
        if (index < 0) return Result.CHANGED;
        // The offhand and Curios slot are outside the 36 visible slots. Use their sync writers too.
        var copies = access.copies();
        boolean enable = !SpiritStoneStorage.autoCollect(bag);
        SpiritStoneStorage.autoCollect(copies.get(index), enable);
        if (!access.commit(copies)) return Result.CHANGED;
        if (enable) SpiritStoneBagEvents.resume(player);
        return Result.READY;
    }

    /** One transaction for the hand shortcut and the bag screen, including formerly valid items. */
    public static Result withdraw(Player player, ItemStack held, int entryIndex, boolean stack) {
        var access = SpiritStoneSources.open(player);
        int index = access.indexOf(held);
        if (index < 0) return Result.CHANGED;
        var copies = access.copies();
        var bag = copies.get(index);
        var inside = new ArrayList<>(SpiritStoneStorage.entries(bag));
        if (!inside.isEmpty()) {
            if (entryIndex < 0 || entryIndex >= inside.size()) return Result.CHANGED;
            var entry = inside.get(entryIndex);
            var item = entry.item();
            int amount = stack ? entry.quantity().min(BigInteger.valueOf(item.getMaxStackSize())).intValueExact() : 1;
            if (SpiritStoneStorage.insertLoose(copies, item, amount, 36) != 0) return Result.FULL;
            var left = entry.quantity().subtract(BigInteger.valueOf(amount));
            if (left.signum() == 0) inside.remove(entryIndex);
            else inside.set(entryIndex, new SpiritStoneLedger.Entry(item, left));
            SpiritStoneStorage.entries(bag, inside);
        }
        SpiritStoneStorage.autoCollect(bag, false);
        if (!access.commit(copies)) return Result.CHANGED;
        SpiritStoneBagEvents.keepLoose(access);
        return Result.READY;
    }
}
