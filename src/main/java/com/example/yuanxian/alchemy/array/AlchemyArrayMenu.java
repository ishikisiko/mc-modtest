package com.example.yuanxian.alchemy.array;

import com.example.yuanxian.machine.ChamberHost;

import com.example.yuanxian.alchemy.AlchemyKnowledge;
import com.example.yuanxian.alchemy.AlchemyRules;
import com.example.yuanxian.alchemy.array.AlchemyArrayRules.Tier;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

/** Private knowledge comes from the server; controls send bounded vanilla button intents. */
public final class AlchemyArrayMenu extends AbstractContainerMenu {
    public static final int WIDTH = 316, HEIGHT = 238;
    public static final int START = 0, STOP = 1, FIRST_RECIPE = 2;
    public static final int SECOND_RECIPE = FIRST_RECIPE + AlchemyRules.get().recipes().size();
    public static final int QUOTA = SECOND_RECIPE + AlchemyRules.get().recipes().size(), ROUTE = QUOTA + 4;
    public static final int MAX_BATCHES = AlchemyArrayBlockEntity.MAX_BATCHES;
    private static final int[][] MACHINE_SLOTS = {
        {124, 40}, {143, 40}, {207, 40}, {254, 40}, {274, 40}, {254, 60}, {274, 60},
        {162, 40}, {124, 76}, {143, 76}, {162, 76}
    };
    private static final int PLAYER_START = AlchemyArrayBlockEntity.SLOT_COUNT, HOTBAR_START = PLAYER_START + 27,
            PLAYER_END = HOTBAR_START + 9;
    private final Container container;
    private final ContainerData data;
    private final List<DataSlot> learned = new ArrayList<>();

    public AlchemyArrayMenu(int id, Inventory inventory) {
        this(id, inventory, new SimpleContainer(PLAYER_START), new SimpleContainerData(AlchemyArrayBlockEntity.DATA_COUNT));
    }

    public AlchemyArrayMenu(int id, Inventory inventory, Container container, ContainerData data) {
        super(AlchemyArrayContent.MENU.get(), id);
        checkContainerSize(container, PLAYER_START);
        checkContainerDataCount(data, AlchemyArrayBlockEntity.DATA_COUNT);
        if (!inventory.player.level().isClientSide() && !(container instanceof AlchemyArrayBlockEntity))
            throw new IllegalArgumentException("Array requires server controller");
        this.container = container;
        this.data = data;
        for (int i = 0; i < PLAYER_START; i++) {
            final int index = i;
            addSlot(new Slot(container, i, MACHINE_SLOTS[i][0], MACHINE_SLOTS[i][1]) {
                @Override public boolean isActive() { return index < 8 || showSecondLane(); }
                @Override public boolean mayPlace(ItemStack stack) {
                    return isActive() && !isLocked(index) && accepts(index, stack);
                }
                @Override public boolean mayPickup(Player player) { return isActive() && !isLocked(index); }
            });
        }
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++)
            addSlot(new Slot(inventory, 9 + row * 9 + col, 78 + col * 18, 156 + row * 18));
        for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col, 78 + col * 18, 214));

        addDataSlots(data);
        for (var recipe : AlchemyRules.get().recipes()) {
            DataSlot known = inventory.player instanceof ServerPlayer server ? new DataSlot() {
                @Override public int get() { return AlchemyKnowledge.knows(server, recipe.id()) ? 1 : 0; }
                @Override public void set(int value) { }
            } : DataSlot.standalone();
            learned.add(known);
            addDataSlot(known);
        }
    }

    private boolean isLocked(int slot) {
        return AlchemyArrayBlockEntity.locked(slot, active() ? lane() : -1);
    }

    private boolean accepts(int slot, ItemStack stack) {
        if (AlchemyArrayBlockEntity.outputSlot(slot)) return false;
        if (container instanceof AlchemyArrayBlockEntity root) return root.accepts(slot, stack);
        int inputLane = slot == AlchemyArrayBlockEntity.FUEL_SLOT ? lane() : slot >= 8 ? 1 : 0;
        int selected = selectedRecipe(inputLane);
        var recipes = AlchemyRules.get().recipes();
        return selected >= 0 && selected < recipes.size() && AlchemyArrayBlockEntity.accepts(recipes.get(selected), slot, stack);
    }

    public int progress() { return data.get(0); }
    public int duration() { return data.get(1); }
    public int status() { return data.get(2); }
    public Tier tier() { return Tier.values()[Math.clamp(data.get(3), 0, Tier.CONDENSING.ordinal())]; }
    public boolean formed() { return tier() != Tier.NONE; }
    public int selectedRecipe() { return selectedRecipe(0); }
    public int selectedRecipe(int lane) { return data.get(lane == 0 ? 4 : 19) - 1; }
    public boolean active() { return data.get(5) != 0; }
    public boolean enabled() { return data.get(6) != 0; }
    public int aptitude() { return data.get(7); }
    public int failures() { return data.get(8); }
    public int successes() { return data.get(18); }
    public int quota(int lane) { return data.get(20 + lane); }
    public int lane() { return data.get(22); }
    public int completed() { return data.get(23); }
    public int route(int quality) { return (data.get(24) >> (quality - 1) * 2) & 3; }
    public boolean showSecondLane() { return tier().supports(Tier.RETURN_FLAME) || selectedRecipe(1) >= 0; }
    public int mismatchIndex(Tier tier) { return data.get(tier == Tier.BRONZE ? 9 : 23 + tier.ordinal()) - 1; }
    public int mismatchCount(Tier tier) { return data.get(tier == Tier.BRONZE ? 10 : 25 + tier.ordinal()); }

    public Direction facing() {
        Direction direction = Direction.from3DDataValue(data.get(11));
        return direction.getAxis().isHorizontal() ? direction : Direction.NORTH;
    }

    public BlockPos controllerPos() {
        return new BlockPos((data.get(12) & 65535) | (data.get(13) << 16),
                (data.get(14) & 65535) | (data.get(15) << 16), (data.get(16) & 65535) | (data.get(17) << 16));
    }

    public boolean knows(int index) { return index >= 0 && index < learned.size() && learned.get(index).get() == 1; }
    public boolean isFor(AlchemyArrayBlockEntity root) { return container == root; }
    @Override public boolean stillValid(Player player) { return container.stillValid(player); }

    @Override public boolean clickMenuButton(Player player, int button) {
        if (!(player instanceof ServerPlayer server) || player.containerMenu != this
                || !(container instanceof AlchemyArrayBlockEntity root)) return false;
        if (button >= ChamberHost.CHAMBER_BUTTON)
            return stillValid(player) && root.openChamber(server, button - ChamberHost.CHAMBER_BUTTON);
        if (button == START) return root.enable(server, this);
        if (button == STOP) return root.stop(server, this);
        if (button >= FIRST_RECIPE && button < FIRST_RECIPE + learned.size())
            return root.select(server, this, button - FIRST_RECIPE);
        if (button >= SECOND_RECIPE && button < SECOND_RECIPE + learned.size())
            return root.select(server, this, 1, button - SECOND_RECIPE);
        if (button >= QUOTA && button < ROUTE) {
            int offset = button - QUOTA;
            return root.adjustQuota(server, this, offset / 2, offset % 2 == 0 ? -1 : 1);
        }
        return button >= ROUTE && button < ROUTE + 4 && root.cycleRoute(server, this, button - ROUTE);
    }

    @Override public void clicked(int slot, int button, ClickType type, Player player) {
        if (slot >= 0 && slot < PLAYER_START && (!slots.get(slot).isActive() || isLocked(slot))) return;
        super.clicked(slot, button, type, player);
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), original = stack.copy();
        if (index < PLAYER_START) {
            if (!moveItemStackTo(stack, PLAYER_START, PLAYER_END, true)) return ItemStack.EMPTY;
        } else {
            boolean acceptsHerb = false;
            for (int dest = 0; dest < PLAYER_START && !stack.isEmpty(); dest++) {
                if (!slots.get(dest).isActive() || !accepts(dest, stack)) continue;
                acceptsHerb = true;
                if (!isLocked(dest)) moveItemStackTo(stack, dest, dest + 1, false);
            }
            if (!acceptsHerb) {
                if (index < HOTBAR_START) {
                    if (!moveItemStackTo(stack, HOTBAR_START, PLAYER_END, false)) return ItemStack.EMPTY;
                } else if (!moveItemStackTo(stack, PLAYER_START, HOTBAR_START, false)) return ItemStack.EMPTY;
            }
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        if (stack.getCount() == original.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, stack);
        return original;
    }
}
