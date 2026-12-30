package com.example.yuanxian.talisman.array;

import com.example.yuanxian.sim.runtime.player.MentorCopies;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.crafting.CraftingAptitudes;
import com.example.yuanxian.cultivation.crafting.CraftingRules;
import com.example.yuanxian.item.SpiritStoneTags;
import com.example.yuanxian.machine.*;
import com.example.yuanxian.talisman.TalismanContent;
import com.example.yuanxian.talisman.TalismanRules;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;

public final class TalismanArrayEntity extends BlockEntity implements ChamberHost {
    static final int INPUTS = 6;
    static final int LANES = 5;
    static final int QUOTA = 0, CONTINUOUS = 1, STOCK = 2;
    private static final int RAW_PAPER = 0, REDSTONE = 1, INK_SAC = 2, STONE = 3, PAPER = 4, INK = 5;

    private static final class Order {
        int recipe, mode, amount, remaining, route, priority;
        int quality = 1;
        boolean enabled;
    }

    private static final class Lane {
        ItemStack paid = ItemStack.EMPTY, paperHeld = ItemStack.EMPTY, inkHeld = ItemStack.EMPTY;
        int ticks, route, outputRoute, order = -1, paperCost, inkCost;
    }

    final ItemStackHandler inventory = new ItemStackHandler(INPUTS + LANES) {
        @Override public boolean isItemValid(int slot, ItemStack stack) { return accepts(slot, stack); }
        @Override protected void onContentsChanged(int slot) { setChanged(); }
    };
    private final Order[] orders = new Order[LANES];
    private final Lane[] lanes = new Lane[LANES];
    private int tier, power, cursor;
    private long checkedAt = Long.MIN_VALUE;
    private int stockRoutes;

    public TalismanArrayEntity(BlockPos pos, BlockState state) {
        super(TalismanArrayContent.CORE.get(), pos, state);
        for (int i = 0; i < LANES; i++) {
            orders[i] = new Order();
            lanes[i] = new Lane();
        }
    }

    static boolean accepts(int slot, ItemStack stack) {
        return switch (slot) {
            case RAW_PAPER -> stack.is(Items.PAPER);
            case REDSTONE -> stack.is(Items.REDSTONE);
            case INK_SAC -> stack.is(Items.INK_SAC);
            case STONE -> SpiritStoneTags.isLowGrade(stack);
            case PAPER -> stack.is(TalismanContent.PAPER.get()) && !MentorCopies.bound(stack);
            case INK -> stack.is(TalismanContent.INK.get());
            default -> false;
        };
    }

    public Direction front() { return getBlockState().getValue(TalismanArrayBlock.FACING); }
    public int tier() { return tier; }
    void invalidateStructure() { checkedAt = Long.MIN_VALUE; }
    static int laneCount(int tier) { return tier == 0 ? 0 : tier == 1 ? 3 : LANES; }

    public boolean calibrate(int lane) {
        if (lane < 0 || lane >= laneCount(currentTier()) || !lanes[lane].paid.isEmpty()) return false;
        String key = "YxAlignment"+lane;
        if (getPersistentData().getInt(key) > 0) return false;
        getPersistentData().putInt(key, com.example.yuanxian.industry.IndustryRules.config().calibrations());
        getPersistentData().putInt(key+"Recipe", orders[lane].recipe);
        setChanged();
        return true;
    }

    private boolean calibrated(int lane, int recipe) {
        String key = "YxAlignment"+lane;
        return getPersistentData().getInt(key) > 0 && getPersistentData().getInt(key+"Recipe") == recipe;
    }

    public int freeLineHeads() {
        int free = 0;
        for (int i = 0; i < laneCount(tier); i++)
            if (lanes[i].paid.isEmpty() && !orders[i].enabled && inventory.getStackInSlot(INPUTS + i).isEmpty()) free++;
        return free;
    }

    public int currentTier() {
        if (!(level instanceof ServerLevel) || isRemoved()) return 0;
        long now = level.getGameTime();
        if (checkedAt == now) return tier;
        checkedAt = now;
        int next = TalismanArrayPattern.inspect(level, worldPosition, front(), Map.of());
        if (tier != next) {
            tier = next;
            stockRoutes = 0;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
        return tier;
    }

    @Override public List<ChamberHost.Seat> chamberSeats(boolean validate) {
        int formed = validate ? currentTier() : tier;
        if (formed == 0) return List.of();
        return TalismanArrayLayout.form(formed).sockets().stream().map(cell -> new ChamberHost.Seat(
                TalismanArrayLayout.world(worldPosition, front(), cell.local()), cell.outward(front()))).toList();
    }

    @Override public int chamberRoutes() { return tier == 3 ? TalismanArrayLayout.settings().routes() : 0; }

    @Override public IItemHandler chamberItems(ChamberEntity.Mode mode, int route) {
        if (mode == ChamberEntity.Mode.INPUT)
            return new ChamberInventory(inventory, slot -> true, RAW_PAPER, REDSTONE, INK_SAC, PAPER, INK);
        if (mode == ChamberEntity.Mode.OUTPUT)
            return new ChamberInventory(inventory, slot -> slot - INPUTS < laneCount(tier) && routeFor(slot - INPUTS) == route,
                    INPUTS, INPUTS + 1, INPUTS + 2, INPUTS + 3, INPUTS + 4);
        return null;
    }

    private void refillStone() {
        if (!inventory.getStackInSlot(STONE).isEmpty()) return;
        for (var chamber : spiritChambers()) {
            var stack = chamber.takeStone(2, 1, false);
            if (!stack.isEmpty()) {
                inventory.setStackInSlot(STONE, stack);
                return;
            }
        }
    }

    void tick(ServerLevel world) {
        int formed = currentTier();
        if (formed == 0) return;

        // A reserved batch owns its inputs and delivery route until it completes.
        int active = laneCount(formed);
        for (int i = 0; i < active; i++) complete(i);
        if (world.getGameTime() % 4 != 0) return;

        refillStone();
        var targets = stockTargets(world, formed);
        stockRoutes = 0;
        for (int route = 1; route < targets.length; route++) {
            if (targets[route] != null) stockRoutes |= 1 << route;
        }
        for (int i = 0; i < active; i++) {
            var lane = lanes[i];
            if (!lane.paid.isEmpty() || !inventory.getStackInSlot(INPUTS + i).isEmpty()) continue;
            if (formed < 3) {
                start(i, i, orders[i], targets, formed);
                continue;
            }
            // Rotate among orders of equal priority after each successful reservation.
            for (int priority = 4; priority >= 0 && lane.paid.isEmpty(); priority--) {
                for (int offset = 0; offset < active; offset++) {
                    int candidate = (cursor + offset) % active;
                    var order = orders[candidate];
                    if (order.priority == priority && start(i, candidate, order, targets, formed)) {
                        cursor = (candidate + 1) % active;
                        break;
                    }
                }
            }
        }
    }

    private void complete(int index) {
        var lane = lanes[index];
        if (lane.paid.isEmpty()) return;
        if (lane.ticks > 0) {
            lane.ticks--;
            setChanged();
        }
        if (lane.ticks != 0 || !inventory.getStackInSlot(INPUTS + index).isEmpty()) return;
        String alignment = "YxAlignment"+index;
        if (getPersistentData().getBoolean(alignment+"InUse")) {
            getPersistentData().putInt(alignment, Math.max(0, getPersistentData().getInt(alignment)-lane.paid.getCount()));
            getPersistentData().remove(alignment+"InUse");
        }
        inventory.setStackInSlot(INPUTS + index, lane.paid);
        lane.outputRoute = lane.route;
        lane.paid = lane.paperHeld = lane.inkHeld = ItemStack.EMPTY;
        lane.order = -1;
        setChanged();
    }

    private boolean start(int laneIndex, int orderIndex, Order order, IItemHandler[] targets, int formed) {
        if (!order.enabled || (formed < 3 && (order.mode == STOCK || order.route > 0))) return false;
        int limit = laneIndex < 3 ? 1 : TalismanArrayLayout.settings().batch();
        ItemStack result = TalismanContent.result(order.recipe, order.quality);
        int needed = switch (order.mode) {
            case QUOTA -> order.remaining;
            case STOCK -> stockDeficit(order, result, targets[order.route]);
            default -> limit;
        };
        int count = Math.min(needed, limit);
        boolean aligned = calibrated(laneIndex, order.recipe);
        if (aligned) count = Math.min(count, getPersistentData().getInt("YxAlignment"+laneIndex));
        if (count <= 0) return false;

        var rules = TalismanRules.get();
        int paper = rules.draw("paper_count");
        int ink = rules.draw("ink_count");
        // A batch lane can start with a partial batch when the remaining materials only cover it.
        if (!prepare(PAPER, RAW_PAPER, -1, TalismanContent.PAPER.get().getDefaultInstance(), paper * count,
                TalismanArrayLayout.settings().paperYield())) return false;
        if (!prepare(INK, INK_SAC, REDSTONE, TalismanContent.INK.get().getDefaultInstance(), ink * count,
                TalismanArrayLayout.settings().inkYield())) return false;
        refillStone();
        int stoneYield = TalismanArrayLayout.settings().stoneYield();
        count = Math.min(count, inventory.getStackInSlot(PAPER).getCount() / paper);
        count = Math.min(count, inventory.getStackInSlot(INK).getCount() / ink);
        count = Math.min(count, power + inventory.getStackInSlot(STONE).getCount() * stoneYield);
        if (count <= 0) return false;

        int stones = Math.max(0, (count - power + stoneYield - 1) / stoneYield);
        consume(STONE, stones);
        power += stones * stoneYield - count;
        var lane = lanes[laneIndex];
        lane.paperHeld = inventory.extractItem(PAPER, paper * count, false);
        lane.inkHeld = inventory.extractItem(INK, ink * count, false);
        if (order.mode == QUOTA) {
            order.remaining -= count;
            if (order.remaining == 0) order.enabled = false;
        }
        lane.paid = result.copyWithCount(count);
        getPersistentData().putBoolean("YxAlignment"+laneIndex+"InUse", aligned);
        lane.ticks = aligned ? com.example.yuanxian.industry.IndustryRules.config().calibratedSeconds()*20
                : TalismanArrayLayout.settings().ticks();
        lane.route = order.route;
        lane.order = orderIndex;
        lane.paperCost = paper * count;
        lane.inkCost = ink * count;
        setChanged();
        return true;
    }

    private boolean prepare(int slot, int raw, int extra, ItemStack product, int need, int yield) {
        ItemStack input = inventory.getStackInSlot(slot);
        if (!input.isEmpty() && !ItemStack.isSameItemSameComponents(input, product)) return true;
        while (input.getCount() < need && input.getCount() + yield <= inventory.getSlotLimit(slot)
                && !inventory.getStackInSlot(raw).isEmpty()
                && (extra < 0 || !inventory.getStackInSlot(extra).isEmpty())) {
            refillStone();
            if (inventory.getStackInSlot(STONE).isEmpty()) break;
            consume(raw, 1);
            consume(STONE, 1);
            if (extra >= 0) consume(extra, 1);
            input = product.copyWithCount(input.getCount() + yield);
            inventory.setStackInSlot(slot, input);
        }
        return !input.isEmpty();
    }

    private void consume(int slot, int count) {
        if (count > 0) inventory.extractItem(slot, count, false);
    }

    private IItemHandler[] stockTargets(ServerLevel world, int formed) {
        int routes = TalismanArrayLayout.settings().routes();
        var targets = new IItemHandler[routes + 1];
        boolean[] seen = new boolean[targets.length];
        for (var cell : TalismanArrayLayout.form(formed).sockets()) {
            var pos = TalismanArrayLayout.world(worldPosition, front(), cell.local());
            int route = switch (world.getBlockEntity(pos)) {
                case TalismanArrayPort port when port.output() -> port.route();
                case ChamberEntity chamber when chamber.mode() == ChamberEntity.Mode.OUTPUT
                        && chamber.owner() == this -> chamber.route();
                default -> -1;
            };
            if (route < 0) continue;
            if (formed < 3 && route != 0) continue;
            var direction = cell.outward(front());
            var target = pos.relative(direction);
            var neighbor = world.hasChunkAt(target) ? world.getBlockEntity(target) : null;
            boolean stockContainer = neighbor instanceof ChestBlockEntity || neighbor instanceof BarrelBlockEntity;
            var handler = stockContainer || neighbor instanceof HopperBlockEntity
                    ? world.getCapability(Capabilities.ItemHandler.BLOCK, target, direction.getOpposite()) : null;
            if (handler != null) deliver(route, handler, formed);
            if (formed == 3 && route > 0) {
                targets[route] = !seen[route] && stockContainer ? handler : null;
                seen[route] = true;
            }
        }
        return targets;
    }

    private void deliver(int route, IItemHandler target, int formed) {
        for (int i = 0; i < laneCount(formed); i++) {
            if (lanes[i].outputRoute != route) continue;
            int slot = INPUTS + i;
            var stack = inventory.getStackInSlot(slot);
            if (stack.isEmpty()) continue;
            var rest = ItemHandlerHelper.insertItemStacked(target, stack.copy(), false);
            if (rest.getCount() != stack.getCount()) inventory.setStackInSlot(slot, rest);
        }
    }

    private int stockDeficit(Order order, ItemStack result, IItemHandler target) {
        if (target == null || !ItemHandlerHelper.insertItemStacked(target, result, true).isEmpty()) return 0;
        int remaining = quantity(order);
        for (int slot = 0; slot < target.getSlots(); slot++) remaining -= matching(target.getStackInSlot(slot), result);
        for (int i = 0; i < LANES; i++) {
            if (lanes[i].route == order.route) remaining -= matching(lanes[i].paid, result);
            if (lanes[i].outputRoute == order.route) remaining -= matching(inventory.getStackInSlot(INPUTS + i), result);
        }
        return remaining;
    }

    private static int matching(ItemStack stack, ItemStack result) {
        return ItemStack.isSameItemSameComponents(stack, result) ? stack.getCount() : 0;
    }

    int routeFor(int lane) { return lanes[lane].outputRoute; }

    private static int quantity(Order order) { return TalismanArrayLayout.settings().quantities().get(order.amount); }

    int data(int selection, int field) {
        if (field == TalismanArrayMenu.ENABLED_ORDERS) {
            int enabled = 0;
            for (int i = 0; i < orders.length; i++) if (orders[i].enabled) enabled |= 1 << i;
            return enabled;
        }
        if (field >= TalismanArrayMenu.ORDER_RECIPES)
            return orders[field - TalismanArrayMenu.ORDER_RECIPES].recipe;
        var order = orders[selection];
        return switch (field) {
            case 0 -> tier;
            case 1 -> selection;
            case 2 -> order.recipe;
            case 3 -> order.quality;
            case 4 -> order.mode;
            case 5 -> quantity(order);
            case 6 -> order.remaining;
            case 7 -> order.route;
            case 8 -> order.priority;
            case 9 -> order.enabled ? 1 : 0;
            case 10 -> power;
            case TalismanArrayMenu.STOCK_TARGET_READY -> (stockRoutes >>> order.route) & 1;
            default -> lanes[field - 11].ticks;
        };
    }

    boolean configure(ServerPlayer player, int selection, int button) {
        int formed = currentTier();
        if (!usable(this, player) || selection >= laneCount(formed)) return false;
        var order = orders[selection];
        if (button == TalismanArrayMenu.RUN) {
            if (order.enabled) {
                order.enabled = false;
            } else {
                if (formed < 3 && (order.mode == STOCK || order.route != 0) || !authorize(player, order)) return false;
                if (order.mode == STOCK && order.route == 0) return false;
                if (order.mode == QUOTA && order.remaining == 0) order.remaining = quantity(order);
                order.enabled = true;
            }
        } else {
            if (order.enabled) return false;
            switch (button) {
                case TalismanArrayMenu.MODE -> order.mode = (order.mode + 1) % (formed == 3 ? 3 : 2);
                case TalismanArrayMenu.AMOUNT -> {
                    order.amount = (order.amount + 1) % TalismanArrayLayout.settings().quantities().size();
                    order.remaining = 0;
                }
                case TalismanArrayMenu.QUALITY -> order.quality = order.quality % 4 + 1;
                case TalismanArrayMenu.ROUTE -> {
                    if (formed != 3) return false;
                    order.route = (order.route + 1) % (TalismanArrayLayout.settings().routes() + 1);
                }
                case TalismanArrayMenu.PRIORITY -> {
                    if (formed != 3) return false;
                    order.priority = (order.priority + 1) % 5;
                }
                default -> {
                    int recipe = button - TalismanArrayMenu.RECIPE;
                    if (recipe < 0 || recipe >= TalismanContent.FORMULA_COUNT) return false;
                    order.recipe = recipe;
                    order.remaining = 0;
                }
            }
        }
        setChanged();
        return true;
    }

    private boolean authorize(ServerPlayer player, Order order) {
        CultivationService.initializeCraftingAptitudes(player);
        var aptitude = CultivationService.craftingAptitudes(player);
        boolean allowed = aptitude.talismanInitialized() && CultivationService.getProfile(player).spiritualRoot().isPresent()
                && TalismanContent.VARIANTS.get(order.recipe).allows(player)
                && order.quality <= aptitude.qualityCap(CraftingAptitudes.Profession.TALISMAN, CraftingRules.get());
        if (!allowed) player.displayClientMessage(Component.literal("你的境界或制符资质还无法授权这项工单"), true);
        return allowed;
    }

    static boolean usable(BlockEntity entity, Player player) {
        return !entity.isRemoved() && entity.getLevel() == player.level() && !player.isSpectator()
                && player.isAlive() && player.mayBuild() && player.canInteractWithBlock(entity.getBlockPos(), 4)
                && player.level().mayInteract(player, entity.getBlockPos())
                && player.level().getBlockEntity(entity.getBlockPos()) == entity;
    }

    @Override public Component getDisplayName() { return Component.literal("拓符阵"); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory items, Player player) {
        return usable(this, player) ? new TalismanArrayMenu(id, items, this) : null;
    }

    public List<ItemStack> recoveryContents() {
        var drops = new ArrayList<ItemStack>();
        for (int i = 0; i < inventory.getSlots(); i++) {
            var stack = inventory.getStackInSlot(i);
            if (!stack.isEmpty()) drops.add(stack.copy());
        }
        for (var lane : lanes) {
            if (lane.paid.isEmpty()) continue;
            if (!lane.paperHeld.isEmpty()) drops.add(lane.paperHeld.copy());
            else addDrops(drops, new ItemStack(TalismanContent.PAPER.get()), lane.paperCost);
            if (!lane.inkHeld.isEmpty()) drops.add(lane.inkHeld.copy());
            else addDrops(drops, new ItemStack(TalismanContent.INK.get()), lane.inkCost);
        }
        return drops;
    }

    List<ItemStack> drain() {
        var drops = recoveryContents();
        for (int i = 0; i < inventory.getSlots(); i++) inventory.setStackInSlot(i, ItemStack.EMPTY);
        for (var lane : lanes) lane.paid = lane.paperHeld = lane.inkHeld = ItemStack.EMPTY;
        return drops;
    }

    private static void addDrops(List<ItemStack> drops, ItemStack item, int count) {
        while (count > 0) {
            int drop = Math.min(count, item.getMaxStackSize());
            drops.add(item.copyWithCount(drop));
            count -= drop;
        }
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Inventory", inventory.serializeNBT(registries));
        tag.putInt("Power", power);
        tag.putInt("Cursor", cursor);
        var list = new ListTag();
        for (int i = 0; i < LANES; i++) {
            var order = orders[i];
            var lane = lanes[i];
            var entry = new CompoundTag();
            entry.putIntArray("Order", new int[]{order.recipe, order.quality, order.mode, order.amount,
                    order.remaining, order.route, order.priority, order.enabled ? 1 : 0});
            entry.putIntArray("Lane", new int[]{lane.ticks, lane.route, lane.outputRoute, lane.order,
                    lane.paperCost, lane.inkCost});
            entry.put("Paid", lane.paid.saveOptional(registries));
            if (!lane.paperHeld.isEmpty()) entry.put("PaperHeld", lane.paperHeld.save(registries));
            if (!lane.inkHeld.isEmpty()) entry.put("InkHeld", lane.inkHeld.save(registries));
            list.add(entry);
        }
        tag.put("Work", list);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Inventory")) inventory.deserializeNBT(registries, tag.getCompound("Inventory"));
        var settings = TalismanArrayLayout.settings();
        power = Math.clamp(tag.getInt("Power"), 0, settings.stoneYield() - 1);
        cursor = Math.clamp(tag.getInt("Cursor"), 0, LANES - 1);
        var saved = tag.getList("Work", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < Math.min(saved.size(), LANES); i++) {
            var entry = saved.getCompound(i);
            var o = entry.getIntArray("Order");
            var l = entry.getIntArray("Lane");
            if (o.length == 8) {
                var order = orders[i];
                order.recipe = Math.clamp(o[0], 0, TalismanContent.FORMULA_COUNT - 1);
                order.quality = Math.clamp(o[1], 1, 4);
                order.mode = Math.clamp(o[2], QUOTA, STOCK);
                order.amount = Math.clamp(o[3], 0, settings.quantities().size() - 1);
                order.remaining = Math.clamp(o[4], 0, quantity(order));
                order.route = Math.clamp(o[5], 0, settings.routes());
                order.priority = Math.clamp(o[6], 0, 4);
                order.enabled = o[7] == 1;
            }
            if (l.length == 6) {
                var lane = lanes[i];
                lane.ticks = Math.clamp(l[0], 0, settings.ticks());
                lane.route = Math.clamp(l[1], 0, settings.routes());
                lane.outputRoute = Math.clamp(l[2], 0, settings.routes());
                lane.order = Math.clamp(l[3], -1, LANES - 1);
                lane.paperCost = Math.clamp(l[4], 0, TalismanRules.get().draw("paper_count") * settings.batch());
                lane.inkCost = Math.clamp(l[5], 0, TalismanRules.get().draw("ink_count") * settings.batch());
                lane.paid = ItemStack.parseOptional(registries, entry.getCompound("Paid"));
                lane.paperHeld = ItemStack.parseOptional(registries, entry.getCompound("PaperHeld"));
                lane.inkHeld = ItemStack.parseOptional(registries, entry.getCompound("InkHeld"));
            }
        }
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var update = new CompoundTag();
        update.putInt("Tier", tier);
        return update;
    }

    @Override public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        setPresentationTier(Math.clamp(tag.getInt("Tier"), 0, TalismanArrayLayout.TIERS));
    }

    private void setPresentationTier(int next) {
        int previous = tier;
        tier = next;
        if (previous == next || level == null || !level.isClientSide()) return;
        var dirtySections = new java.util.HashSet<net.minecraft.core.SectionPos>();
        for (var cell : TalismanArrayLayout.form(Math.max(previous, next)).cells()) {
            var pos = TalismanArrayLayout.world(worldPosition, front(), cell.local());
            if (!level.hasChunkAt(pos) || !dirtySections.add(net.minecraft.core.SectionPos.of(pos))) continue;
            var state = level.getBlockState(pos);
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        }
    }

    @Override public void setRemoved() {
        if (level != null && level.isClientSide()) setPresentationTier(0);
        super.setRemoved();
    }

    @Override public void onChunkUnloaded() {
        if (level != null && level.isClientSide()) setPresentationTier(0);
        super.onChunkUnloaded();
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    @Override public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registries) {
        handleUpdateTag(packet.getTag(), registries);
    }
}
