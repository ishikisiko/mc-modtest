package com.example.yuanxian.talisman.array;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;

public final class TalismanArrayPortMenu extends AbstractContainerMenu {
    private final TalismanArrayPort port;
    private final ContainerData state;

    public TalismanArrayPortMenu(int id, Inventory inventory) { this(id, inventory, null); }

    TalismanArrayPortMenu(int id, Inventory inventory, TalismanArrayPort port) {
        super(TalismanArrayContent.PORT_MENU.get(), id);
        this.port = port;
        state = port == null ? new SimpleContainerData(3) : new ContainerData() {
            @Override public int get(int index) {
                return switch (index) {
                    case 0 -> port.output() ? 1 : 0;
                    case 1 -> port.route();
                    default -> {
                        var core = port.owner();
                        yield core == null ? 0 : core.tier();
                    }
                };
            }
            @Override public void set(int index, int value) {}
            @Override public int getCount() { return 3; }
        };
        addDataSlots(state);
    }

    public int value(int field) { return state.get(field); }
    @Override public boolean stillValid(Player player) { return port == null || TalismanArrayEntity.usable(port, player); }
    @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
    @Override public boolean clickMenuButton(Player player, int id) {
        return player.containerMenu == this && port != null && player instanceof ServerPlayer server && port.configure(server, id);
    }
}
