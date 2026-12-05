package com.example.yuanxian.machine;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

public final class ChamberMenu extends AbstractContainerMenu {
    static final int BUFFER_SIZE = 9;
    private static final int SPIRIT_OFFSET = BUFFER_SIZE;
    private static final int PLAYER_START = SPIRIT_OFFSET + 3;
    public static final int WIDTH = 176, HEIGHT = 206, BAG_Y = 124;
    public static final int ROUTE = 3, BACK = 4;
    public static final String[] GRADES = {"上品", "中品", "下品"};
    private static final int[] XY_START = {26, 49};
    private final ChamberEntity chamber;
    private final ChamberHost parent;
    private final ContainerData data;

    public ChamberMenu(int id, Inventory inventory) { this(id, inventory, null, null); }

    ChamberMenu(int id, Inventory inventory, ChamberEntity chamber, ChamberHost parent) {
        super(ChamberContent.MENU.get(), id);
        this.chamber = chamber;
        this.parent = parent;
        data = chamber == null ? new SimpleContainerData(6) : new ContainerData() {
            @Override public int get(int field) {
                return switch (field) {
                    case 0 -> chamber.mode().ordinal();
                    case 1 -> { var handler = chamber.items(); yield handler == null ? 0 : handler.getSlots(); }
                    case 2 -> chamber.route();
                    case 3 -> chamber.routes();
                    case 4 -> parent == null ? 0 : 1;
                    case 5 -> (parent != null ? parent : chamber.owner())
                            instanceof com.example.yuanxian.forging.array.ForgingArrayBlockEntity ? 1 : 0;
                    default -> 0;
                };
            }
            @Override public void set(int field, int value) {}
            @Override public int getCount() { return 6; }
        };
        var inv = chamber == null ? new ItemStackHandler(PLAYER_START) : new InventoryView();
        addDataSlots(data);
        for (int i = 0; i < PLAYER_START; i++) {
            final int index = i;
            int x = i < SPIRIT_OFFSET ? XY_START[0] + i % 5 * 27 : 103;
            int y = i < SPIRIT_OFFSET ? XY_START[1] + i / 5 * 23 : 43 + (i - SPIRIT_OFFSET) * 22;
            addSlot(new SlotItemHandler(inv, i, x, y) {
                @Override public boolean isActive() {
                    return mode() == ChamberEntity.Mode.SPIRIT ? index >= SPIRIT_OFFSET : index < data.get(1);
                }
                @Override public boolean mayPlace(ItemStack stack) {
                    return isActive() && (mode() == ChamberEntity.Mode.SPIRIT
                            ? ChamberEntity.acceptsStone(index - SPIRIT_OFFSET, stack)
                            : mode() == ChamberEntity.Mode.INPUT && super.mayPlace(stack));
                }
                @Override public boolean mayPickup(Player actor) { return isActive() && super.mayPickup(actor); }
            });
        }
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++)
            addSlot(new Slot(inventory, 9 + row * 9 + col, 8 + col * 18, BAG_Y + row * 18));
        for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col, 8 + col * 18, BAG_Y + 58));
    }

    private final class InventoryView implements IItemHandlerModifiable {
        private int mapped(int slot) {
            return mode() == ChamberEntity.Mode.SPIRIT ? slot - SPIRIT_OFFSET
                    : slot < SPIRIT_OFFSET ? slot : -1;
        }
        @Override public int getSlots() { return PLAYER_START; }
        @Override public ItemStack getStackInSlot(int slot) {
            var handler = chamber.items();
            int index = mapped(slot);
            return ChamberEntity.valid(handler, index) ? handler.getStackInSlot(index) : ItemStack.EMPTY;
        }
        @Override public void setStackInSlot(int slot, ItemStack item) {
            var handler = chamber.items();
            int index = mapped(slot);
            if (handler instanceof IItemHandlerModifiable modifiable && ChamberEntity.valid(handler, index))
                modifiable.setStackInSlot(index, item);
        }
        @Override public ItemStack insertItem(int slot, ItemStack item, boolean simulate) {
            var handler = chamber.items();
            int index = mapped(slot);
            return ChamberEntity.valid(handler, index) ? handler.insertItem(index, item, simulate) : item;
        }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
            var handler = chamber.items();
            int index = mapped(slot);
            return ChamberEntity.valid(handler, index) ? handler.extractItem(index, amount, simulate) : ItemStack.EMPTY;
        }
        @Override public int getSlotLimit(int slot) {
            var handler = chamber.items();
            int index = mapped(slot);
            return ChamberEntity.valid(handler, index) ? handler.getSlotLimit(index) : 0;
        }
        @Override public boolean isItemValid(int slot, ItemStack item) {
            IItemHandler handler = chamber.items();
            int index = mapped(slot);
            return ChamberEntity.valid(handler, index) && handler.isItemValid(index, item);
        }
    }

    public ChamberEntity.Mode mode() { return ChamberEntity.Mode.values()[data.get(0)]; }
    public int route() { return data.get(2); }
    public int routes() { return data.get(3); }
    public boolean canReturn() { return data.get(4) != 0; }
    public boolean forge() { return data.get(5) != 0; }
    public boolean connected() { return data.get(1) > 0; }

    @Override public boolean stillValid(Player player) {
        return chamber == null || chamber.usable(player, parent);
    }

    @Override public boolean clickMenuButton(Player player, int id) {
        if (!(player instanceof ServerPlayer server) || chamber == null || player.containerMenu != this
                || !stillValid(player)) return false;
        if (id == BACK && parent != null) { server.openMenu(parent); return true; }
        if (!player.mayBuild() || !getCarried().isEmpty()) return false;
        if (id >= 0 && id < ChamberEntity.Mode.values().length) return chamber.choose(ChamberEntity.Mode.values()[id]);
        return id == ROUTE && chamber.cycleRoute();
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        if (index >= PLAYER_START && mode() == ChamberEntity.Mode.OUTPUT) return ItemStack.EMPTY;
        var slot = slots.get(index);
        if (!slot.isActive() || !slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var original = stack.copy();
        // Electronic views may return a copy. Commit the exact remainder through the slot.
        stack = stack.copy();
        boolean moved = index < PLAYER_START ? moveItemStackTo(stack, PLAYER_START, slots.size(), true)
                : moveItemStackTo(stack, mode() == ChamberEntity.Mode.SPIRIT ? SPIRIT_OFFSET : 0,
                        mode() == ChamberEntity.Mode.SPIRIT ? PLAYER_START : SPIRIT_OFFSET, false);
        if (!moved) return ItemStack.EMPTY;
        slot.setByPlayer(stack);
        slot.onTake(player, stack);
        return original;
    }
}
