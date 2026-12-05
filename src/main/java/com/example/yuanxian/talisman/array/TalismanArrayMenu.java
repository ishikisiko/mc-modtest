package com.example.yuanxian.talisman.array;

import com.example.yuanxian.machine.ChamberHost;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

public final class TalismanArrayMenu extends AbstractContainerMenu {
    public static final int RUN = 10, MODE = 11, AMOUNT = 12, QUALITY = 13, ROUTE = 14, PRIORITY = 15, RECIPE = 100;
    public static final int INPUT_COUNT = TalismanArrayEntity.INPUTS, ORDER_COUNT = TalismanArrayEntity.LANES;
    private static final int[] INPUT_X = {55, 55, 77, 77, 109, 109};
    private static final int[] INPUT_Y = {41, 66, 66, 41, 41, 66};
    private static final int INVENTORY_X = 75, INVENTORY_Y = 157;
    static final int STOCK_TARGET_READY = 11 + TalismanArrayEntity.LANES;
    static final int ORDER_RECIPES = STOCK_TARGET_READY + 1;
    static final int ENABLED_ORDERS = ORDER_RECIPES + ORDER_COUNT;
    private static final int POSITION = ENABLED_ORDERS + 1;
    private static final int DATA_SIZE = POSITION + 6;
    private static final int ARRAY_SLOTS = TalismanArrayEntity.INPUTS + TalismanArrayEntity.LANES;
    private final TalismanArrayEntity core;
    private final ContainerData state;
    private int selection;

    public TalismanArrayMenu(int id, Inventory inventory) { this(id, inventory, null); }

    TalismanArrayMenu(int id, Inventory inventory, TalismanArrayEntity core) {
        super(TalismanArrayContent.MENU.get(), id);
        this.core = core;
        state = core == null ? new SimpleContainerData(DATA_SIZE) : new ContainerData() {
            @Override public int get(int index) {
                if (index < POSITION) return core.data(selection, index);
                var pos = core.getBlockPos();
                int[] coordinates = {pos.getX(), pos.getY(), pos.getZ()};
                return (coordinates[(index - POSITION) / 2] >>> ((index - POSITION) % 2 * 16)) & 65535;
            }
            @Override public void set(int index, int value) {}
            @Override public int getCount() { return DATA_SIZE; }
        };
        addDataSlots(state);
        var materials = core == null ? new ItemStackHandler(ARRAY_SLOTS) : core.inventory;
        for (int i = 0; i < ARRAY_SLOTS; i++) {
            final int slot = i;
            int x = i < INPUT_COUNT ? INPUT_X[i] : 80 + (i - INPUT_COUNT) * 34;
            int y = i < INPUT_COUNT ? INPUT_Y[i] : 120;
            addSlot(new SlotItemHandler(materials, i, x, y) {
                @Override public boolean mayPlace(ItemStack item) { return TalismanArrayEntity.accepts(slot, item); }
            });
        }
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col + row * 9 + 9, INVENTORY_X + col * 18, INVENTORY_Y + row * 18));
        }
        for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col, INVENTORY_X + col * 18, INVENTORY_Y + 58));
    }

    public net.minecraft.core.BlockPos controllerPos() {
        return new net.minecraft.core.BlockPos(position(0), position(2), position(4));
    }

    private int position(int offset) {
        return (state.get(POSITION + offset) & 65535) | (state.get(POSITION + offset + 1) << 16);
    }

    public int value(int field) { return state.get(field); }

    public boolean hasStockTarget() { return state.get(STOCK_TARGET_READY) != 0; }
    public int availableOrders() { return TalismanArrayEntity.laneCount(value(0)); }
    public int laneTicks(int lane) { return value(11 + lane); }
    public int orderRecipe(int order) { return value(ORDER_RECIPES + order); }
    public boolean orderEnabled(int order) { return (value(ENABLED_ORDERS) & (1 << order)) != 0; }

    @Override public boolean stillValid(Player player) { return core == null || TalismanArrayEntity.usable(core, player); }

    @Override public boolean clickMenuButton(Player player, int id) {
        if (!(player instanceof ServerPlayer server) || core == null || player.containerMenu != this || !stillValid(player)) return false;
        if (id >= ChamberHost.CHAMBER_BUTTON)
            return core.openChamber(server, id - ChamberHost.CHAMBER_BUTTON);
        if (id >= 0 && id < TalismanArrayEntity.laneCount(core.currentTier())) {
            selection = id;
            return true;
        }
        return core.configure(server, selection, id);
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        var slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        var item = slot.getItem();
        var before = item.copy();
        boolean moved = index < ARRAY_SLOTS ? moveItemStackTo(item, ARRAY_SLOTS, slots.size(), true)
                : moveItemStackTo(item, 0, TalismanArrayEntity.INPUTS, false);
        if (!moved) return ItemStack.EMPTY;
        if (item.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, item);
        return before;
    }
}
