package com.example.yuanxian.industry;

import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class MachineMenu extends AbstractContainerMenu {
    public static final int SELECT = 1000, REMOVE = 500, COUNT = 2000, LOW = 3000;
    public static final int ADD = 1, PAUSE = 2, ROUTE = 3, FLOOR = 4, SET = 5, RELEASE = 6, CLEAR_FLOOR = 7, DESIGN = 8;
    public static final int BUY = 4096, STOP = 9, MAX_BUDGET = TradeRates.RATES.budgetCap();
    public static final int DISPLAY = 8, QUEUE = 27, DETAILS = QUEUE + DISPLAY * 3;
    private static final int MAX_MATERIALS = 80, CELLS = DETAILS + 4 + MAX_MATERIALS * 2;
    public static final int FUEL = MachineBuffer.FUEL, CORE = MachineBuffer.CORE, BOOST = MachineBuffer.BOOST;
    private final MachineEntity root;
    private final Inventory inventory;
    private final ContainerData data;
    private final List<IndustrialRecipe> book = IndustryRules.recipes();
    private final List<String> materials = book.stream().flatMap(step -> step.inputs().keySet().stream()).distinct().sorted().toList();
    private final int[] summary = new int[CELLS - DETAILS];
    private int selection, amount = 4, minimum;
    private long lastPreview = Long.MIN_VALUE;

    public MachineMenu(int id, Inventory inventory) { this(id, inventory, null); }

    MachineMenu(int id, Inventory inventory, MachineEntity root) {
        super(IndustryContent.MENU.get(), id);
        this.root = root;
        this.inventory = inventory;
        Container buffer = root == null ? new SimpleContainer(MachineBuffer.SIZE) : root.inventory;
        data = root == null ? new SimpleContainerData(CELLS) : new ContainerData() {
            public int getCount() { return CELLS; }
            public int get(int index) { return read(index); }
            public void set(int index, int value) { }
        };
        if (root != null) {
            selection = root.orders.isEmpty() ? firstLocal(root.spec().id()) : book.indexOf(root.orders.getFirst().step);
            amount = book.get(selection).count();
            updatePreview();
        }
        for (int i = 0; i < MachineBuffer.SIZE; i++) {
            int index = i;
            int x = i < FUEL ? 144 + i%9*18 : 144 + (i-FUEL)*55;
            int y = i < MachineBuffer.OUTPUT ? 28 + i/9*18 : i < FUEL ? 94 : 122;
            addSlot(new Slot(buffer, i, x, y) {
                @Override public boolean mayPlace(ItemStack item) {
                    return MachineBuffer.input(index, item, machine().element()) && (index < BOOST || !busy());
                }
                @Override public boolean mayPickup(Player player) { return index < BOOST || !busy(); }
                @Override public int getMaxStackSize() {
                    if (index == CORE) return 1;
                    if (index == BOOST) return IndustryRules.config().overhead();
                    return 64;
                }
            });
        }
        for (int i = 0; i < 36; i++) {
            int slot = (i+9)%36;
            addSlot(new Slot(inventory, slot, 78+i%9*18, i < 27 ? 159+i/9*18 : 217));
        }
        addDataSlots(data);
    }

    private int firstLocal(String station) {
        for (int i = 0; i < book.size(); i++) if (book.get(i).station().equals(station)) return i;
        return 0;
    }

    private void updatePreview() {
        var plan = root.preview(selection(), amount);
        int power = plan.energy();
        summary[0] = Math.min(MAX_MATERIALS, plan.missing().size());
        summary[1] = plan.batches().size();
        summary[2] = power & 65535;
        summary[3] = power >>> 16;
        int slot = 4;
        for (var entry : plan.missing().entrySet()) {
            if (slot >= summary.length) break;
            summary[slot++] = materials.indexOf(entry.getKey());
            summary[slot++] = Math.min(65535, entry.getValue());
        }
        lastPreview = inventory.player.level().getGameTime();
    }

    public int estimatedEnergy() { return (value(DETAILS+2) & 65535) | value(DETAILS+3) << 16; }

    public Component missing(int index) {
        int slot = DETAILS + 4 + index * 2;
        String key = materials.get(value(slot));
        return com.example.yuanxian.forging.ForgingIngredients.description(key).copy()
                .append(" ×" + (value(slot + 1) & 65535));
    }

    @Override public void broadcastChanges() {
        if (root != null && !root.isRemoved() && inventory.player.level().getGameTime() - lastPreview >= 20)
            updatePreview();
        super.broadcastChanges();
    }

    private int read(int index) {
        if (index >= DETAILS) return summary[index - DETAILS];
        if (index >= QUEUE) {
            int pos = (index-QUEUE)/3;
            if (pos >= root.orders.size()) return -1;
            var order = root.orders.get(pos);
            return switch ((index-QUEUE)%3) {
                case 0 -> book.indexOf(order.step);
                case 1 -> order.low == 0 ? order.remaining : order.target;
                default -> order.low;
            };
        }
        return switch (index) {
            case 0 -> IndustryRules.config().machines().indexOf(root.spec());
            case 1 -> selection;
            case 2 -> amount;
            case 3 -> minimum;
            case 4 -> root.status.ordinal();
            case 5 -> root.detail;
            case 6 -> Math.min(root.shortage, 32767);
            case 7 -> root.energy;
            case 8 -> root.load;
            case 9 -> root.powerLimit();
            case 10 -> root.heat;
            case 11 -> root.lightning;
            case 12 -> root.connected;
            case 13 -> root.staff;
            case 14 -> root.orders.size();
            case 15 -> root.running.size();
            case 16 -> root.paused ? 1 : 0;
            case 17 -> root.route.ordinal();
            case 18 -> root.running.isEmpty() ? 0 : root.running.getFirst().progress();
            case 19 -> root.running.isEmpty() ? -1 : book.indexOf(root.running.getFirst().step);
            case 20 -> root.floor(book.get(selection).product());
            case 21 -> root.busy() ? 1 : 0;
            case 22 -> java.util.Arrays.stream(root.resonance).sum();
            case 23 -> root.hasWorker() ? 1 : 0;
            case 24 -> root.purchase.limit;
            case 25 -> root.purchase.remaining & 65535;
            case 26 -> root.purchase.remaining >>> 16;
            default -> 0;
        };
    }
    public int value(int key) { return data.get(key); }
    public int budget() { return (value(25) & 65535) | (value(26) << 16); }
    public static int purchase(int unit, int budget) { return BUY + unit * (MAX_BUDGET + 1) + budget; }
    public int selectedIndex() { return value(1); }
    public IndustrialRecipe selection() { return book.get(Math.clamp(selectedIndex(), 0, book.size()-1)); }
    public boolean busy() { return value(21) > 0; }
    public IndustryRules.Machine machine() { return IndustryRules.config().machines().get(Math.clamp(value(0),0,5)); }
    public LinePlanner.Route route() { return LinePlanner.Route.values()[value(17)]; }
    public String status() {
        var status = MachineEntity.State.values()[value(4)];
        int detail = value(5);
        String label = status.text;
        if (status == MachineEntity.State.MISSING && detail >= 0)
            return label + BuiltInRegistries.ITEM.byId(detail).getDescription().getString() + " ×" + value(6);
        if (status == MachineEntity.State.POWER) return label + "：需 " + value(6);
        if (status == MachineEntity.State.STATION && detail >= 0 && detail < book.size()) {
            var step = book.get(detail);
            String name = IndustryRules.stationName(step.station());
            if (step.furnace()) name = switch (IndustryRules.tier(step.realm())) {
                case 2 -> "凝火鼎";
                case 3 -> "镇星鼎";
                default -> step.equipment() ? "玄枢鼎" : name;
            };
            return label + "：" + name;
        }
        return label;
    }

    @Override public boolean stillValid(Player player) {
        return inventory.player == player && (root == null || player instanceof ServerPlayer server && root.canUse(server));
    }

    @Override public boolean clickMenuButton(Player player, int button) {
        if (root == null || !(player instanceof ServerPlayer server) || server.containerMenu != this || !stillValid(server)) return false;
        if (button == STOP || button >= BUY) {
            if (!root.ownedBy(server)) return false;
            if (button == STOP) root.purchase.stop();
            else if (root.grade() != 4 || !root.purchase.authorize(server, (button - BUY) / (MAX_BUDGET + 1),
                    (button - BUY) % (MAX_BUDGET + 1))) {
                player.displayClientMessage(Component.literal("请先在铁匠铺的工坊委托页指定采购地，并绑定四阶傀儡"), true);
                return false;
            }
        } else if (button >= SELECT && button < SELECT + book.size()) {
            selection = button-SELECT;
            amount = selection().count();
            minimum = 0;
        } else if (button > COUNT && button <= COUNT+999) {
            amount = button-COUNT;
            minimum = Math.min(minimum, amount);
        } else if (button >= LOW && button <= LOW+amount) {
            minimum = button-LOW;
        } else if (button >= REMOVE && button < REMOVE + root.orders.size()) {
            root.orders.remove(button-REMOVE);
        } else {
            switch (button) {
                case ADD -> { if (!root.enqueue(server, selection(), amount, minimum)) return false; }
                case SET -> { if (!root.suit(server, selection())) return false; }
                case PAUSE -> root.paused = !root.paused;
                case ROUTE -> root.route = LinePlanner.Route.values()[(root.route.ordinal()+1)%LinePlanner.Route.values().length];
                case FLOOR -> {
                    if (root.grade() < 2 || root.floors.size() >= 32 && root.floor(selection().product()) == 0) return false;
                    root.floors.put(selection().product(), amount);
                }
                case CLEAR_FLOOR -> root.floors.remove(selection().product());
                case RELEASE -> root.releaseWorker();
                case DESIGN -> {
                    boolean copied = WorkshopBlueprint.writeBlank(server, selection(), amount, root.route);
                    server.displayClientMessage(Component.literal(copied ? "已将所需工位和工单写入图纸" : "背包中需要一张空白工坊图纸"), true);
                }
                default -> { return false; }
            }
        }
        root.setChanged();
        lastPreview = inventory.player.level().getGameTime() - 20;
        broadcastChanges();
        return true;
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (!stillValid(player) || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        var from = slots.get(index);
        if (!from.hasItem() || !from.mayPickup(player)) return ItemStack.EMPTY;
        var item = from.getItem();
        var before = item.copy();
        if (index < MachineBuffer.SIZE) {
            if (!moveItemStackTo(item, MachineBuffer.SIZE, slots.size(), true)) return ItemStack.EMPTY;
        } else {
            boolean placed = false;
            for (int i = FUEL; i <= CORE; i++) {
                if (slots.get(i).mayPlace(item) && moveItemStackTo(item, i, i+1, false)) { placed = true; break; }
            }
            if (!placed && (!slots.get(0).mayPlace(item) || !moveItemStackTo(item, 0, MachineBuffer.INPUTS, false)))
                return ItemStack.EMPTY;
        }
        if (item.isEmpty()) from.setByPlayer(ItemStack.EMPTY);
        else from.setChanged();
        from.onTake(player, item);
        return before;
    }
}
