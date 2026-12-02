package com.example.yuanxian.logistics.array;

import com.example.yuanxian.logistics.LogisticsContent;
import com.example.yuanxian.spiritstone.SpiritStoneInterfaceContent;
import java.util.function.IntSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class SpaceArrayMenu extends AbstractContainerMenu {
    public static final int WIDTH = 220, HEIGHT = 239;
    public static final int SELECT = 0, WAREHOUSE = 21;
    public static final int ALLOW = 3, DENY = 4;
    private static final int CONFIG = 32, ACTIONS = 5;
    public static final int BOTH = SpaceArrayCargoEntity.BOTH, INPUT = SpaceArrayCargoEntity.INPUT, OUTPUT = SpaceArrayCargoEntity.OUTPUT;
    public static final int OTHER = 0, CARGO = 1, FUEL = 2, STONE = 3;
    public static final int CELL_COUNT = SpaceArrayPattern.INTERFACE_CELLS.size();
    private static final int SETTINGS = SpaceArrayCargoEntity.SETTINGS;
    private static final int PLAYER_START = CELL_COUNT * SETTINGS;
    private final SpaceArrayCoreEntity core;
    private final SimpleContainer mirror = new SimpleContainer(PLAYER_START);
    private final DataSlot[] roles = new DataSlot[CELL_COUNT];
    private final DataSlot selected, formed, config, flow, deny, facing, stored, fuel;
    private BlockPos boundPos;
    private SpaceArrayCargoEntity boundPort;
    private int selectedCell = -1;

    public SpaceArrayMenu(int id, Inventory player) { this(id, player, null); }

    SpaceArrayMenu(int id, Inventory player, SpaceArrayCoreEntity core) {
        super(SpaceArrayContent.MENU.get(), id);
        this.core = core;
        for (int cell = 0; cell < CELL_COUNT; cell++) {
            int index = cell;
            roles[cell] = data(() -> liveRole(index));
            for (int setting = 0; setting < SETTINGS; setting++) addSlot(new PortSlot(cell, setting));
        }
        if (core != null) {
            for (int cell = 0; cell < CELL_COUNT; cell++) {
                if (liveRole(cell) == CARGO || liveRole(cell) == FUEL) {
                    select(cell);
                    break;
                }
            }
        }
        selected = data(() -> selectedCell);
        formed = data(() -> SpaceArrayPattern.mismatch(core.getLevel(), core.getBlockPos()) == null ? 1 : 0);
        config = data(() -> editablePort() == null ? 0 : 1);
        flow = data(() -> currentPort() == null ? BOTH : boundPort.mode());
        deny = data(() -> currentPort() != null && boundPort.blacklist() ? 1 : 0);
        facing = data(() -> liveFacing(selectedCell));
        stored = data(this::buffered);
        fuel = data(core == null ? () -> 0 : core::fuelCount);
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++) {
            addSlot(new Slot(player, 9 + row * 9 + col, 30 + 18 * col, 161 + 18 * row));
        }
        for (int col = 0; col < 9; col++) addSlot(new Slot(player, col, 30 + 18 * col, 219));
    }

    private DataSlot data(IntSupplier source) {
        return addDataSlot(core == null ? DataSlot.standalone() : new DataSlot() {
            @Override public int get() { return source.getAsInt(); }
            @Override public void set(int ignored) {}
        });
    }

    public static BlockPos offset(int cell) { return SpaceArrayPattern.INTERFACE_CELLS.get(cell).offset(); }
    public static boolean onLowerDeck(int cell) { return offset(cell).getY() == SpaceArrayPattern.LOWER_DECK_Y; }
    public static int configAction(int cell, int action) { return CONFIG + cell * ACTIONS + action; }
    public int role(int cell) { return cell >= 0 && cell < CELL_COUNT ? roles[cell].get() : OTHER; }
    public int selected() { return selected.get(); }
    public boolean formed() { return formed.get() != 0; }
    public boolean configurable() { return config.get() != 0; }
    public int mode() { return flow.get(); }
    public boolean blacklist() { return deny.get() != 0; }
    public Direction direction() { return facing.get() == 0 ? null : Direction.from3DDataValue(facing.get() - 1); }
    public int stored() { return stored.get(); }
    public int fuel() { return fuel.get(); }
    public boolean filtered() {
        int cell = selected();
        return cell >= 0 && cell < CELL_COUNT && LogisticsContent.isFilterPlugin(getSlot(cell * SETTINGS).getItem());
    }

    private BlockPos loadedPos(int cell) {
        if (cell < 0 || cell >= CELL_COUNT || core.getLevel() == null) return null;
        var pos = core.getBlockPos().offset(offset(cell));
        return core.getLevel().hasChunkAt(pos) ? pos : null;
    }

    private int liveRole(int cell) {
        var position = loadedPos(cell);
        if (position == null) return OTHER;
        var part = SpaceArrayPattern.part(core.getLevel().getBlockState(position));
        if (part == SpaceArrayContent.Part.PORT) return CARGO;
        if (part == SpaceArrayContent.Part.FUEL) return FUEL;
        return part == SpaceArrayContent.Part.RING ? STONE : OTHER;
    }

    private int liveFacing(int cell) {
        var pos = loadedPos(cell);
        if (pos == null) return 0;
        var state = core.getLevel().getBlockState(pos);
        return state.hasProperty(SpaceArrayBlock.FACING) ? state.getValue(SpaceArrayBlock.FACING).get3DDataValue() + 1 : 0;
    }

    private int buffered() {
        var pos = loadedPos(selectedCell);
        return pos != null && core.getLevel().getBlockEntity(pos) instanceof SpiritStoneInterfaceContent.PortEntity port
                ? port.storedCount() : 0;
    }

    private void select(int cell) {
        selectedCell = cell;
        boundPos = loadedPos(cell);
        boundPort = boundPos != null && core.getLevel().getBlockEntity(boundPos) instanceof SpaceArrayCargoEntity port ? port : null;
    }

    private SpaceArrayCargoEntity currentPort() {
        if (boundPort == null || core.getLevel() == null || !core.getLevel().hasChunkAt(boundPos)) return null;
        return core.getLevel().getBlockEntity(boundPos) == boundPort ? boundPort : null;
    }

    private SpaceArrayCargoEntity editablePort() {
        var port = currentPort();
        return port != null && SpaceArrayPattern.owner(core.getLevel(), boundPos) == core ? port : null;
    }

    @Override public boolean stillValid(Player player) {
        return core == null || player.mayBuild() && !player.isSpectator() && Container.stillValidBlockEntity(core, player);
    }

    private boolean canConfigure(Player player) {
        return core != null && player instanceof ServerPlayer server && server.containerMenu == this && stillValid(player);
    }

    @Override public boolean clickMenuButton(Player player, int button) {
        if (!canConfigure(player)) return false;
        if (button >= SELECT && button < SELECT + CELL_COUNT) {
            int cell = button - SELECT;
            int role = liveRole(cell);
            if (role != CARGO && role != FUEL) return false;
            select(cell);
            return true;
        }
        if (button == WAREHOUSE) {
            core.openCargo((ServerPlayer) player);
            return true;
        }
        if (button < CONFIG || button >= CONFIG + CELL_COUNT * ACTIONS || (button - CONFIG) / ACTIONS != selectedCell)
            return false;
        int action = (button - CONFIG) % ACTIONS;
        var port = editablePort();
        if (port == null) return false;
        if (action <= OUTPUT) {
            port.mode(action);
            return true;
        }
        if ((action == ALLOW || action == DENY) && port.filtered()) {
            port.blacklist(action == DENY);
            return true;
        }
        return false;
    }

    @Override public void clicked(int id, int button, ClickType type, Player player) {
        if (id < 0 || id >= PLAYER_START) {
            super.clicked(id, button, type, player);
            return;
        }
        if (!canConfigure(player) || id / SETTINGS != selectedCell) return;
        var port = editablePort();
        if (port == null) return;
        int setting = id % SETTINGS;
        if (setting == 0) {
            super.clicked(id, button, type, player);
            return;
        }
        if (!port.filtered() || type != ClickType.PICKUP) return;
        if (button == 1) {
            port.settings.setItem(setting, ItemStack.EMPTY);
        } else if (button == 0 && !getCarried().isEmpty()) {
            var rule = new ItemStack(getCarried().getItem());
            for (int i = 1; i < SETTINGS; i++) {
                if (i != setting && ItemStack.isSameItemSameComponents(rule, port.settings.getItem(i))) return;
            }
            port.settings.setItem(setting, rule);
        }
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (!canConfigure(player) || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        var slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var original = stack.copy();
        if (index < PLAYER_START) {
            if (!moveItemStackTo(stack, PLAYER_START, slots.size(), true)) return ItemStack.EMPTY;
        } else if (selectedCell >= 0 && editablePort() != null && LogisticsContent.isFilterPlugin(stack)) {
            int plugin = selectedCell * SETTINGS;
            if (!moveItemStackTo(stack, plugin, plugin + 1, false)) return ItemStack.EMPTY;
        } else {
            int hotbar = PLAYER_START + 27;
            if (!(index < hotbar ? moveItemStackTo(stack, hotbar, slots.size(), false)
                    : moveItemStackTo(stack, PLAYER_START, hotbar, false))) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return original;
    }

    private final class PortSlot extends Slot {
        private final int cell, setting, address;

        PortSlot(int cell, int setting) {
            super(mirror, cell * SETTINGS + setting, setting == 0 ? 18 : 30 + (setting - 1) * 18, setting == 0 ? 110 : 134);
            this.cell = cell;
            this.setting = setting;
            this.address = cell * SETTINGS + setting;
        }

        @Override public boolean isActive() {
            return cell == selected() && role(cell) == CARGO && (setting == 0 || filtered());
        }

        private SpaceArrayCargoEntity port() { return cell == selectedCell ? currentPort() : null; }

        @Override public ItemStack getItem() {
            if (core == null) return mirror.getItem(address);
            var port = port();
            return port == null ? ItemStack.EMPTY : port.settings.getItem(setting);
        }

        @Override public void set(ItemStack stack) {
            if (core == null) mirror.setItem(address, stack);
            else if (port() != null) boundPort.settings.setItem(setting, stack);
            setChanged();
        }

        @Override public void setChanged() {
            if (core != null && port() != null) boundPort.setChanged();
        }

        @Override public ItemStack remove(int amount) {
            if (core == null) return mirror.removeItem(address, amount);
            return port() == null ? ItemStack.EMPTY : boundPort.settings.removeItem(setting, amount);
        }

        @Override public boolean mayPlace(ItemStack stack) {
            return setting == 0 && isActive() && configurable() && LogisticsContent.isFilterPlugin(stack);
        }

        @Override public boolean mayPickup(Player player) { return setting == 0 && isActive() && configurable(); }
        @Override public int getMaxStackSize() { return 1; }
    }
}
