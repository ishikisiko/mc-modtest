package com.example.yuanxian.logistics;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class LogisticsMenu extends AbstractContainerMenu {
    public static final int WIDTH = 204, HEIGHT = 222;
    public static final int FILTER_SLOT = 0, UPGRADE_SLOT = 1, FIRST_RULE = 2, RULE_COUNT = 9;
    static final int PORT_SLOTS = FIRST_RULE + RULE_COUNT;
    public static final int EXTRACT = 0, STORE = 1, ALLOW = 2, DENY = 3;

    private final LogisticsInterfaceEntity port;
    private final Container settings;
    private final DataSlot extracting, blacklist, interval, batch;

    public LogisticsMenu(int id, Inventory player) {
        this(id, player, null);
    }

    LogisticsMenu(int id, Inventory player, LogisticsInterfaceEntity port) {
        super(LogisticsContent.MENU.get(), id);
        this.port = port;
        this.settings = port == null ? new SimpleContainer(PORT_SLOTS) : port.settings;
        extracting = addDataSlot(sync(() -> port.isExtracting() ? 1 : 0));
        blacklist = addDataSlot(sync(() -> port.blacklist ? 1 : 0));
        interval = addDataSlot(sync(port == null ? () -> 8 : port::interval));
        batch = addDataSlot(sync(port == null ? () -> 8 : port::batch));

        addSlot(new Slot(settings, FILTER_SLOT, 14, 61) {
            @Override public boolean mayPlace(ItemStack stack) { return validPlugin(FILTER_SLOT, stack); }
        });
        addSlot(new Slot(settings, UPGRADE_SLOT, 110, 61) {
            @Override public boolean mayPlace(ItemStack stack) { return validPlugin(UPGRADE_SLOT, stack); }
        });
        for (int i = 0; i < RULE_COUNT; i++) {
            addSlot(new Slot(settings, FIRST_RULE + i, 22 + 18 * i, 109) {
                @Override public boolean mayPlace(ItemStack stack) { return false; }
                @Override public boolean mayPickup(Player player) { return false; }
            });
        }
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++) {
            addSlot(new Slot(player, 9 + row * 9 + col, 22 + 18 * col, 143 + 18 * row));
        }
        for (int col = 0; col < 9; col++) addSlot(new Slot(player, col, 22 + 18 * col, 201));
    }

    private DataSlot sync(java.util.function.IntSupplier getter) {
        if (port == null) return DataSlot.standalone();
        return new DataSlot() {
            @Override public int get() { return getter.getAsInt(); }
            @Override public void set(int ignored) {}
        };
    }

    static boolean validPlugin(int slot, ItemStack stack) {
        return slot == FILTER_SLOT ? stack.is(LogisticsContent.FILTER.get())
                : slot == UPGRADE_SLOT && (stack.getItem() instanceof LogisticsSpeedItem || stack.is(LogisticsContent.CAPACITY.get()));
    }

    public boolean filtered() { return settings.getItem(FILTER_SLOT).is(LogisticsContent.FILTER.get()); }
    public boolean extracting() { return extracting.get() != 0; }
    public boolean blacklist() { return blacklist.get() != 0; }
    public int interval() { return interval.get(); }
    public int batch() { return batch.get(); }

    @Override public boolean stillValid(Player player) {
        return port == null || !player.isSpectator() && player.mayBuild() && Container.stillValidBlockEntity(port, player);
    }

    @Override public boolean clickMenuButton(Player player, int button) {
        if (!canConfigure(player)) return false;
        switch (button) {
            case EXTRACT, STORE -> port.setExtracting(button == EXTRACT);
            case ALLOW, DENY -> {
                if (!filtered()) return false;
                port.blacklist = button == DENY;
                port.setChanged();
            }
            default -> { return false; }
        }
        return true;
    }

    private boolean canConfigure(Player player) {
        return port != null && player instanceof ServerPlayer server && server.containerMenu == this && stillValid(player);
    }

    public boolean knownTag(ResourceLocation id) {
        return BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, id)).isPresent();
    }

    public int freeRule() {
        for (int slot = FIRST_RULE; slot < PORT_SLOTS; slot++) {
            if (settings.getItem(slot).isEmpty()) return slot;
        }
        return -1;
    }

    public boolean hasRules() {
        for (int slot = FIRST_RULE; slot < PORT_SLOTS; slot++) {
            if (!settings.getItem(slot).isEmpty()) return true;
        }
        return false;
    }

    public boolean containsTag(ResourceLocation id) { return containsRule(-1, LogisticsFilter.tagStack(id)); }

    void addTag(ServerPlayer player, ResourceLocation id) {
        if (!canConfigure(player) || !filtered() || !knownTag(id)) return;
        if (containsTag(id)) return;
        int slot = freeRule();
        if (slot >= 0) settings.setItem(slot, LogisticsFilter.tagStack(id));
    }

    private boolean containsRule(int except, ItemStack rule) {
        for (int i = FIRST_RULE; i < PORT_SLOTS; i++) {
            if (i != except && ItemStack.isSameItemSameComponents(rule, settings.getItem(i))) return true;
        }
        return false;
    }

    @Override public void clicked(int id, int button, ClickType type, Player player) {
        if (id < FIRST_RULE || id >= PORT_SLOTS) {
            super.clicked(id, button, type, player);
            return;
        }
        if (type != ClickType.PICKUP || !canConfigure(player) || !filtered()) return;
        if (button == 1) {
            settings.setItem(id, ItemStack.EMPTY);
        } else if (button == 0 && !getCarried().isEmpty()) {
            var rule = new ItemStack(getCarried().getItem());
            if (!containsRule(id, rule)) settings.setItem(id, rule);
        }
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size() || index >= FIRST_RULE && index < PORT_SLOTS) return ItemStack.EMPTY;
        var slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var original = stack.copy();
        if (index < FIRST_RULE) {
            if (!moveItemStackTo(stack, PORT_SLOTS, slots.size(), true)) return ItemStack.EMPTY;
        } else if (validPlugin(FILTER_SLOT, stack)) {
            if (!moveItemStackTo(stack, FILTER_SLOT, FILTER_SLOT + 1, false)) return ItemStack.EMPTY;
        } else if (validPlugin(UPGRADE_SLOT, stack)) {
            if (!moveItemStackTo(stack, UPGRADE_SLOT, UPGRADE_SLOT + 1, false)) return ItemStack.EMPTY;
        } else {
            int hotbar = PORT_SLOTS + 27;
            if (!(index < hotbar ? moveItemStackTo(stack, hotbar, slots.size(), false)
                    : moveItemStackTo(stack, PORT_SLOTS, hotbar, false))) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        if (stack.getCount() == original.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, stack);
        return original;
    }
}
