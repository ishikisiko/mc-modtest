package com.example.yuanxian.spiritstone;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** These menus act on owned inventory slots directly. There are no temporary payment or result slots. */
public abstract class WalletMenu extends AbstractContainerMenu {
    public enum Result { READY, FULL, SHORT, CHANGED, BOUGHT }

    protected final Inventory inventory;
    private final int locked;
    private final DataSlot status = DataSlot.standalone();
    private final DataSlot sequence = DataSlot.standalone();

    protected WalletMenu(MenuType<?> type, int id, Inventory inventory, int width, int height, int locked) {
        super(type, id);
        this.inventory = inventory;
        this.locked = locked;
        layoutInventory(width, height);
        addDataSlot(status);
        addDataSlot(sequence);
    }

    protected final void layoutInventory(int width, int height) {
        int x = (width - 162) / 2 + 1;
        int y = height - 82;
        for (int i = 0; i < 36; i++) {
            int inventoryIndex = (i + 9) % 36;
            int slotY = y + (i < 27 ? 18 * (i / 9) : 58);
            var slot = new Slot(inventory, inventoryIndex, x + 18 * (i % 9), slotY) {
                @Override public boolean mayPlace(ItemStack stack) { return inventoryIndex != locked; }
                @Override public boolean mayPickup(Player player) { return inventoryIndex != locked; }
                @Override public boolean isActive() { return showsInventory(); }
            };
            if (i == slots.size()) addSlot(slot);
            else {
                slot.index = i;
                slots.set(i, slot);
            }
        }
    }

    /** 不画背包格子的界面仍保留槽位，背包变动靠它同步到客户端。 */
    protected boolean showsInventory() { return true; }

    protected final void finish(Result result) {
        advance(result);
        broadcastChanges();
    }

    protected final void advance(Result result) {
        status.set(result.ordinal());
        sequence.set((sequence.get() + 1) % 30001);
    }

    public final int sequence() { return sequence.get(); }
    public final Result result() { return Result.values()[status.get()]; }

    @Override public boolean stillValid(Player player) {
        return player == inventory.player && player.isAlive() && !player.isSpectator();
    }

    @Override public void clicked(int index, int button, ClickType type, Player player) {
        if (!stillValid(player) || type == ClickType.SWAP && locked >= 0 && button == locked
                || index >= 0 && (index >= slots.size() || getSlot(index).getContainerSlot() == locked)) return;
        super.clicked(index, button, type, player);
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (!stillValid(player) || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        var slot = getSlot(index);
        if (!slot.mayPickup(player) || !slot.hasItem()) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var before = stack.copy();
        if (!moveItemStackTo(stack, index < 27 ? 27 : 0, index < 27 ? 36 : 27, false)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return before;
    }
}
