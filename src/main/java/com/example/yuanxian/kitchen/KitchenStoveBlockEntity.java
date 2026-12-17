package com.example.yuanxian.kitchen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.SidedInvWrapper;

public final class KitchenStoveBlockEntity extends BaseContainerBlockEntity implements WorldlyContainer {
    public static final int INPUTS = 5, BOWLS = 5, FUEL = 6, CATALYST = 7, PRODUCT = 8, BUCKETS = 9, BOTTLES = 10, SIZE = 11;
    public static final int DATA_SIZE = 7;
    public static final int SELECTED = 0, PROGRESS = 1, MANUAL = 2, BATCHES = 3, STATUS = 4, TIER = 5, FIRE = 6;
    public static final int IDLE = 0, COOKING = 1, MISSING_INPUT = 2, MISSING_BOWL = 3, MISSING_FUEL = 4, OUTPUT_BLOCKED = 5;
    public static final int MISSING_CATALYST = 6, MISSING_FIRE = 7;
    private static final int[] TOP = {0, 1, 2, 3, 4}, LEFT = {FUEL}, RIGHT = {BOWLS}, BACK = {CATALYST},
            BOTTOM = {PRODUCT, BUCKETS, BOTTLES}, NONE = {};

    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    private final StoveFuel fuel = new StoveFuel();
    private int selected, progress;
    private int requestedTier = 1;
    private int status;
    private boolean manual;
    private final ContainerData data = new ContainerData() {
        @Override public int get(int index) {
            return switch (index) {
                case SELECTED -> selected;
                case PROGRESS -> progress;
                case MANUAL -> manual ? 1 : 0;
                case BATCHES -> fuel.remaining(tier());
                case STATUS -> status;
                case TIER -> tier();
                case FIRE -> fuel.fire();
                default -> 0;
            };
        }
        @Override public void set(int index, int value) { }
        @Override public int getCount() { return DATA_SIZE; }
    };

    public KitchenStoveBlockEntity(BlockPos pos, BlockState state) {
        super(KitchenContent.STOVE_ENTITY.get(), pos, state);
    }

    @Override protected Component getDefaultName() { return Component.translatable("block.yuanxian.kitchen_stove"); }
    @Override public int getContainerSize() { return SIZE; }
    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> contents) { items = contents; }
    @Override public boolean stillValid(Player player) { return Container.stillValidBlockEntity(this, player); }
    @Override protected AbstractContainerMenu createMenu(int id, Inventory inventory) { return new KitchenMenu(id, inventory, this, data); }

    public KitchenRules.Recipe recipe() { return KitchenRules.get().stove.get(selected); }

    private int tier() { return recipe().tiered() ? requestedTier : 1; }

    boolean control(ServerPlayer player, int button) {
        if (!stillValid(player) || player.isSpectator()) return false;
        var recipes = KitchenRules.get().stove;
        if (button >= 0 && button < recipes.size()) {
            if (selected != button) {
                selected = button;
                resetCooking();
            }
            return true;
        }
        if (button == KitchenMenu.NEXT_TIER && recipe().tiered()) {
            requestedTier = requestedTier % FoodTier.MAX + 1;
            resetCooking();
            return true;
        }
        if (button == KitchenMenu.TOGGLE_COOK) {
            manual = !manual;
            setChanged();
            return true;
        }
        return false;
    }

    private void resetCooking() {
        progress = 0;
        manual = false;
        status = IDLE;
        setChanged();
    }

    public static KitchenRules.Ingredient material(KitchenRules.Recipe recipe, int slot) {
        int index = 0;
        for (var ingredient : recipe.ingredients()) {
            if (ingredient.bowl()) continue;
            if (index++ == slot) return ingredient;
        }
        return null;
    }

    public static boolean accepts(KitchenRules.Recipe recipe, int tier, int slot, ItemStack stack) {
        var heat = KitchenRules.get().heat(tier);
        if (slot == FUEL) return heat.usesCharcoal() ? stack.is(Items.CHARCOAL) : heat.units(stack) > 0;
        if (slot == CATALYST) return heat.catalyst() != null && heat.catalyst().matches(stack);
        if (slot == BOWLS) return recipe.servedInBowl() && stack.is(Items.BOWL);
        if (slot < 0 || slot >= INPUTS) return false;
        var ingredient = material(recipe, slot);
        return ingredient != null && ingredient.matches(stack);
    }

    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return accepts(recipe(), tier(), slot, stack); }

    private boolean fits(int slot, ItemStack stack) {
        ItemStack old = getItem(slot);
        return stack.isEmpty() || old.isEmpty() || ItemStack.isSameItemSameComponents(stack, old)
                && old.getCount() + stack.getCount() <= old.getMaxStackSize();
    }

    private void store(int slot, ItemStack stack) {
        if (stack.isEmpty()) return;
        ItemStack old = getItem(slot);
        if (old.isEmpty()) items.set(slot, stack);
        else old.grow(stack.getCount());
    }

    private static ItemStack remainder(KitchenRules.Recipe recipe, ItemStack source, ItemStack container) {
        for (var ingredient : recipe.ingredients()) {
            if (ingredient.matches(source)) return container.copyWithCount(ingredient.count());
        }
        return ItemStack.EMPTY;
    }

    private int ready(KitchenRules.Recipe recipe, ItemStack result, ItemStack buckets, ItemStack bottles) {
        for (int slot = 0; slot < INPUTS; slot++) {
            var material = material(recipe, slot);
            if (material != null && (!material.matches(getItem(slot)) || getItem(slot).getCount() < material.count()))
                return MISSING_INPUT;
        }
        if (recipe.servedInBowl() && !getItem(BOWLS).is(Items.BOWL)) return MISSING_BOWL;
        if (!fits(PRODUCT, result) || !fits(BUCKETS, buckets) || !fits(BOTTLES, bottles)) return OUTPUT_BLOCKED;
        int tier = tier();
        var heat = KitchenRules.get().heat(tier);
        if (heat.catalyst() != null && fuel.remaining(tier) == 0 && !heat.catalyst().matches(getItem(CATALYST)))
            return MISSING_CATALYST;
        if (!fuel.ready(tier, getItem(FUEL))) return heat.usesCharcoal() ? MISSING_FUEL : MISSING_FIRE;
        return COOKING;
    }

    public void tick() {
        if (level == null) return;
        boolean running = manual || level.hasNeighborSignal(worldPosition);
        if (!running) {
            status = IDLE;
            setLit(false);
            return;
        }
        var recipe = recipe();
        ItemStack result = recipe.result(tier());
        ItemStack buckets = remainder(recipe, Items.WATER_BUCKET.getDefaultInstance(), Items.BUCKET.getDefaultInstance());
        ItemStack bottles = remainder(recipe, Items.HONEY_BOTTLE.getDefaultInstance(), Items.GLASS_BOTTLE.getDefaultInstance());
        status = ready(recipe, result, buckets, bottles);
        setLit(status == COOKING);
        if (status != COOKING) return;
        if (++progress < recipe.ticks()) {
            setChanged();
            return;
        }
        // 同一服务端 tick 内核对输入和出菜空间，成功时才消耗食材、灵料和本份火候。
        for (int slot = 0; slot < INPUTS; slot++) {
            var material = material(recipe, slot);
            if (material != null) getItem(slot).shrink(material.count());
        }
        if (recipe.servedInBowl()) getItem(BOWLS).shrink(1);
        fuel.spend(tier(), getItem(FUEL), getItem(CATALYST));
        store(PRODUCT, result);
        store(BUCKETS, buckets);
        store(BOTTLES, bottles);
        progress = 0;
        setChanged();
    }

    private void setLit(boolean lit) {
        var state = getBlockState();
        if (level != null && state.getValue(KitchenStationBlock.LIT) != lit)
            level.setBlock(worldPosition, state.setValue(KitchenStationBlock.LIT, lit), Block.UPDATE_CLIENTS);
    }

    @Override public int[] getSlotsForFace(Direction side) {
        if (side == null || isRemoved()) return NONE;
        if (side == Direction.UP) return TOP;
        if (side == Direction.DOWN) return BOTTOM;
        Direction front = getBlockState().getValue(KitchenStationBlock.FACING);
        if (side == front.getClockWise()) return LEFT;
        if (side == front.getCounterClockWise()) return RIGHT;
        if (side == front.getOpposite()) return BACK;
        return NONE;
    }

    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) {
        if (!canPlaceItem(slot, stack)) return false;
        for (int allowed : getSlotsForFace(side)) if (allowed == slot) return true;
        return false;
    }
    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        return !isRemoved() && side == Direction.DOWN && slot >= PRODUCT && slot < SIZE;
    }
    public IItemHandler sidedHandler(Direction side) {
        return getSlotsForFace(side).length == 0 ? null : new SidedInvWrapper(this, side);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, items, registries);
        tag.putInt("recipe", selected);
        tag.putInt("progress", progress);
        tag.putInt("tier", requestedTier);
        fuel.save(tag);
        tag.putBoolean("manual", manual);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, registries);
        selected = Math.clamp(tag.getInt("recipe"), 0, KitchenRules.get().stove.size() - 1);
        progress = Math.clamp(tag.getInt("progress"), 0, recipe().ticks() - 1);
        requestedTier = Math.clamp(tag.getInt("tier"), 1, FoodTier.MAX);
        fuel.load(tag);
        manual = tag.getBoolean("manual");
    }
}
