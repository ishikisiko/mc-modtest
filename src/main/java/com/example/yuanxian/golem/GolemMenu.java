package com.example.yuanxian.golem;

import com.example.yuanxian.alchemy.array.AlchemyArrayBlockEntity;
import com.example.yuanxian.forging.ForgeMark;
import com.example.yuanxian.forging.ForgingIngredients;
import com.example.yuanxian.forging.ForgingRules;
import com.example.yuanxian.forging.WorkshopRules;
import com.example.yuanxian.forging.array.ForgingArrayBlockEntity;
import com.example.yuanxian.qiankun.QiankunCoreEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;

import java.util.List;

public final class GolemMenu extends AbstractContainerMenu {
    public static final int MODE = 100, RECIPE = 200, REMOVE = 6500, HANDLE = 6600;
    public static final int ADD = 1, UPGRADE = 2, STOCK = 3, CHAIN = 4, TRAIT = 5, RECOVER = 6;
    public static final int LESS = 7, MORE = 8, LESS_TEN = 9, MORE_TEN = 10, SET = 11;
    private static final int BASE = 15, ROWS = 8, SIZE = BASE + ROWS * 5;

    public record Entry(GolemOrders.Recipe recipe, int amount, boolean stock, int handle, boolean running) {}

    private final WorkshopGolem golem;
    private final QiankunCoreEntity remote;
    private final ContainerData state;
    private int mode, selected, amount = 1, handle, trait, chain, feedback;
    private boolean stock;

    public GolemMenu(int id, Inventory inventory) {
        super(GolemContent.MENU.get(), id);
        golem = null;
        remote = null;
        state = new SimpleContainerData(SIZE);
        addDataSlots(state);
    }

    GolemMenu(int id, Inventory inventory, WorkshopGolem golem, QiankunCoreEntity remote) {
        super(GolemContent.MENU.get(), id);
        this.golem = golem;
        this.remote = remote;
        if (golem.forgingStation()) mode = GolemOrders.Mode.EQUIPMENT.ordinal();
        state = new ContainerData() {
            @Override public int get(int i) { return serverValue(i); }
            @Override public void set(int i, int value) {}
            @Override public int getCount() { return SIZE; }
        };
        addDataSlots(state);
    }

    private int serverValue(int i) {
        if (i >= BASE) {
            int index = (i - BASE) / 5;
            var order = golem.order(index);
            if (order == null) return 0;
            return switch ((i - BASE) % 5) {
                case 0 -> order.recipe().mode().ordinal();
                case 1 -> GolemOrders.recipes(order.recipe().mode()).indexOf(order.recipe());
                case 2 -> order.amount();
                case 3 -> order.stock() ? 1 : 0;
                case 4 -> GolemRules.INSTANCE.handles().indexOf(GolemRules.handle(order.handle()));
                default -> 0;
            };
        }
        return switch (i) {
            case 0 -> golem.grade();
            case 1 -> golem.status().ordinal();
            case 2 -> golem.orderCount();
            case 3 -> golem.activeOrder() + 1;
            case 4 -> mode;
            case 5 -> selected;
            case 6 -> amount;
            case 7 -> handle;
            case 8 -> stock ? 1 : 0;
            case 9 -> feedback;
            case 10 -> trait;
            case 11 -> chain;
            case 12 -> golem.central() ? 1 : 0;
            case 13 -> golem.forgingStation() ? 1 : 0;
            case 14 -> remote != null ? 1 : 0;
            default -> 0;
        };
    }

    public int grade() { return state.get(0); }
    public WorkshopGolem.Status status() { return WorkshopGolem.Status.values()[state.get(1)]; }
    public int count() { return state.get(2); }
    public GolemOrders.Mode mode() { return GolemOrders.Mode.values()[state.get(4)]; }
    public int selected() { return state.get(5); }
    public int amount() { return state.get(6); }
    public int handle() { return state.get(7); }
    public boolean stock() { return state.get(8) != 0; }
    public int feedback() { return state.get(9); }
    public int trait() { return state.get(10); }
    public int chain() { return state.get(11); }
    public boolean central() { return state.get(12) != 0; }
    public boolean remote() { return state.get(14) != 0; }
    public boolean forgingStation() { return state.get(13) != 0; }
    public boolean canOrderSet() {
        return grade() >= 3 && mode() == GolemOrders.Mode.EQUIPMENT
                && GolemOrders.armorSet(GolemOrders.recipes(mode()).get(selected())).size() == 4;
    }
    public Entry entry(int i) {
        int offset = BASE + i * 5;
        return new Entry(GolemOrders.recipes(GolemOrders.Mode.values()[state.get(offset)]).get(state.get(offset + 1)),
                state.get(offset + 2), state.get(offset + 3) != 0, state.get(offset + 4), state.get(3) == i + 1);
    }

    public List<GolemOrders.Recipe> precursors() {
        var list = GolemOrders.recipes(mode());
        if (grade() < 4 || !central() || mode() != GolemOrders.Mode.EQUIPMENT || selected() >= list.size()) return List.of();
        var rule = ForgingRules.get().recipe(list.get(selected()).id()).orElseThrow();
        var costs = WorkshopRules.get().blankCosts(rule).keySet();
        return GolemOrders.recipes(GolemOrders.Mode.INGOT).stream()
                .filter(r -> costs.stream().anyMatch(c -> ForgingIngredients.matches(c, r.icon()))).toList();
    }

    @Override public boolean stillValid(Player player) {
        if (golem == null) return true;
        if (!golem.owned(player) || golem.level() != player.level()) return false;
        if (remote != null) return golem.grade() == 4 && golem.linked(remote) && remote.available()
                && player.canInteractWithBlock(remote.getBlockPos(), 0);
        return player.distanceToSqr(golem) <= 64;
    }

    @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }

    private boolean modeAllowed(GolemOrders.Mode choice) {
        var station = golem.station();
        return choice == GolemOrders.Mode.ALCHEMY ? station instanceof AlchemyArrayBlockEntity
                : station instanceof ForgingArrayBlockEntity;
    }

    @Override public boolean clickMenuButton(Player player, int id) {
        if (!(player instanceof ServerPlayer server) || golem == null || player.containerMenu != this || !stillValid(player)) return false;
        feedback = 0;
        var recipeList = GolemOrders.recipes(mode());
        if (id >= MODE && id < MODE + GolemOrders.Mode.values().length) {
            var choice = GolemOrders.Mode.values()[id - MODE];
            if (!modeAllowed(choice)) return false;
            mode = choice.ordinal();
            selected = handle = chain = 0;
            stock = false;
        } else if (id >= RECIPE && id < RECIPE + recipeList.size()) {
            selected = id - RECIPE;
            chain = handle = 0;
        } else if (id >= REMOVE && id < REMOVE + ROWS) {
            feedback = golem.discardOrder(id - REMOVE) ? 1 : 4;
        } else if (id >= HANDLE && id < HANDLE + GolemRules.INSTANCE.handles().size()) {
            int next = id - HANDLE;
            var entry = recipeList.get(selected);
            if ((mode() == GolemOrders.Mode.EQUIPMENT || mode() == GolemOrders.Mode.REFIT)
                    && WorkshopRules.get().craft(entry.id()).tool() && GolemRules.INSTANCE.handles().get(next).grade() <= grade()) handle = next;
        } else switch (id) {
            case LESS -> amount = Math.max(1, amount - 1);
            case MORE -> amount = Math.min(999, amount + 1);
            case LESS_TEN -> amount = Math.max(1, amount - 10);
            case MORE_TEN -> amount = Math.min(999, amount + 10);
            case STOCK -> {
                if (grade() >= 2 && mode() != GolemOrders.Mode.REFIT && mode() != GolemOrders.Mode.REFINE) stock = !stock;
            }
            case CHAIN -> chain = (chain + 1) % (1 + precursors().size());
            case TRAIT -> trait = (trait + 1) % ForgeMark.TRAITS.size();
            case UPGRADE -> {
                if (remote != null) return false;
                feedback = golem.upgrade(server) ? 1 : 3;
            }
            case RECOVER -> feedback = golem.cancelRecovery() ? 1 : 4;
            case SET, ADD -> {
                var options = precursors();
                var prerequisite = chain > 0 && chain <= options.size() ? options.get(chain - 1) : null;
                boolean accepted = modeAllowed(mode()) && (id == SET
                        ? golem.addArmorSet(server, recipeList.get(selected), amount, stock, prerequisite)
                        : golem.addOrder(server, recipeList.get(selected), amount, stock, handle, prerequisite, trait));
                feedback = accepted ? 1 : 2;
                if (feedback == 2) server.displayClientMessage(Component.literal("请检查工单数量、炉阵级别、储存、器谱或丹方资格。"), true);
            }
            default -> { return false; }
        }
        broadcastChanges();
        return true;
    }
}
