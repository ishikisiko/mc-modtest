package com.example.yuanxian.industry;

import com.example.yuanxian.forging.ForgingIngredients;
import com.example.yuanxian.golem.GolemInventory;
import com.example.yuanxian.golem.WorkshopGolem;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/** Every machine can be the front of a line. Only that front holds the joint order, escrow and returns. */
public final class MachineEntity extends BlockEntity implements MenuProvider {
    enum State {
        IDLE("待命"), RUNNING("加工中"), PAUSED("已暂停"), STOCKED("备货充足"), FUEL("缺下品灵石"),
        BLOCKED("出料仓已满"), STATION("缺工位"), BUSY("工位占用"), POWER("功率不足"),
        MISSING("还缺"), UNLOADED("设备不完整"), WORKER("傀儡未就位"), LIMIT("工单已满"),
        LOCKED("境界或技艺不足"), OWNER("需本人授权"), BUFFER("中间仓已满"), PURCHASE("等待采购"), PRICE("超过采购限价"),
        BUDGET("采购预算不足"), PAYMENT("请核对采购灵石和找零");
        final String text;
        State(String text) { this.text = text; }
    }
    private static final Set<String> RETURNS = Set.of("yuanxian:ore_sludge", "yuanxian:herbal_residue",
            "yuanxian:amber_oil", IndustryRules.WARM);
    final MachineBuffer inventory = new MachineBuffer(this);
    final Procurement purchase = new Procurement();
    final List<ProductionOrder> orders = new ArrayList<>();
    final List<WorkBatch> running = new ArrayList<>();
    final Map<String,Integer> floors = new LinkedHashMap<>();
    final int[] resonance = new int[5];
    private UUID owner, worker, lastBolt;
    private long serial;
    private int clearance, sealPower, cursor;
    int energy, heat, lightning, load, connected = 1, staff;
    boolean paused;
    State status = State.IDLE;
    int detail = -1, shortage;
    LinePlanner.Route route = LinePlanner.Route.AUTO;

    MachineEntity(BlockPos pos, BlockState state) { super(IndustryContent.ENTITY.get(), pos, state); }
    IndustryRules.Machine spec() { return ((MachineBlock) getBlockState().getBlock()).spec; }
    Direction sidePort() { return getBlockState().getValue(MachineBlock.FACING).getClockWise(); }
    boolean ownedBy(ServerPlayer player) { return player.getUUID().equals(owner); }
    boolean sameOwner(MachineEntity other) { return owner != null && owner.equals(other.owner); }
    boolean busy() { return !running.isEmpty() || !orders.isEmpty() && !paused; }
    boolean packed() {
        return !inventory.isEmpty() || !running.isEmpty() || !orders.isEmpty() || !floors.isEmpty()
                || energy > 0 || lightning > 0 || heat > 0 || sealPower > 0 || Arrays.stream(resonance).anyMatch(v -> v > 0);
    }
    int floor(String item) { return floors.getOrDefault(item, 0); }
    boolean canExport(String item) { return RETURNS.contains(item); }
    boolean hasCore() { return MachineBuffer.core(inventory.getItem(MachineBuffer.CORE), spec().element()); }
    IItemHandler port(Direction side) { return inventory.port(side); }

    boolean formed() {
        var state = getBlockState();
        var block = (MachineBlock) state.getBlock();
        for (int i = 1; i < spec().size(); i++) {
            var pos = block.offset(worldPosition, state.getValue(MachineBlock.FACING), i);
            if (!level.hasChunkAt(pos) || level.getBlockState(pos) != state.setValue(MachineBlock.PART, i)) return false;
        }
        return !isRemoved();
    }

    void placed(ServerPlayer player) {
        purchase.stop();
        if (!player.getUUID().equals(owner)) {
            worker = null;
            staff = 0;
            orders.clear();
            floors.clear();
            clearance = IndustryRules.realm(player);
        }
        owner = player.getUUID();
        setChanged();
    }
    public boolean canUse(ServerPlayer player) {
        return player.level() == level && player.isAlive() && player.mayBuild() && !player.isSpectator()
                && level.mayInteract(player, worldPosition) && player.canInteractWithBlock(worldPosition, 4)
                && !isRemoved() && (owner == null || player.getUUID().equals(owner) || player.hasPermissions(2));
    }

    public static boolean bind(ServerPlayer player, BlockPos pos, WorkshopGolem golem) {
        var root = MachineBlock.root(player.level(), pos);
        if (root == null || !root.canUse(player) || !golem.bindLine(player, root.worldPosition)) return false;
        if (root.owner == null) root.placed(player);
        root.worker = golem.getUUID();
        root.staff = golem.grade();
        root.setChanged();
        return true;
    }

    private WorkshopGolem operator() {
        if (worker == null || !(level instanceof ServerLevel server)) return null;
        return server.getEntity(worker) instanceof WorkshopGolem golem && golem.assignedTo(owner, worldPosition) ? golem : null;
    }

    public boolean operatedBy(WorkshopGolem golem) {
        return !paused && status == State.RUNNING && operator() == golem;
    }

    boolean hasWorker() { return worker != null; }

    void releaseWorker() {
        purchase.stop();
        worker = null;
        staff = 0;
        orders.removeIf(order -> order.low != 0);
        while (orders.size() > 1) orders.removeLast();
        floors.clear();
    }

    int grade() {
        var actor = operator();
        return actor == null ? 0 : actor.grade();
    }
    private int limit() { return IndustryRules.config().orderSlots().get(Math.max(0, grade()-1)); }

    void charge(UUID bolt) {
        if (!spec().id().equals("etching_table") || bolt.equals(lastBolt)) return;
        lastBolt = bolt;
        lightning = Math.min(lightning + 1, IndustryRules.config().lightningCapacity());
        setChanged();
    }

    int powerLimit() {
        var upgrade = inventory.getItem(MachineBuffer.BOOST);
        var cfg = IndustryRules.config();
        if (upgrade.getCount() < cfg.overhead()) return cfg.baseWatts();
        return cfg.upgrades().getOrDefault(BuiltInRegistries.ITEM.getKey(upgrade.getItem()).getPath(), cfg.baseWatts());
    }
    private boolean power(int cost) {
        if (energy < cost) {
            var stone = inventory.getItem(MachineBuffer.FUEL);
            if (!IndustryRules.FUEL.equals(IndustryRules.id(stone))) return false;
            stone.shrink(1);
            energy += IndustryRules.config().energyPerStone();
        }
        energy -= cost;
        load += cost;
        return true;
    }

    void quick(ServerPlayer player, InteractionHand hand) {
        var held = player.getItemInHand(hand);
        if (held.isEmpty()) {
            for (int i = 0; i < MachineBuffer.SIZE; i++) {
                int slot = (MachineBuffer.OUTPUT + i) % MachineBuffer.SIZE;
                if (inventory.getItem(slot).isEmpty() || slot >= MachineBuffer.BOOST && busy()) continue;
                player.setItemInHand(hand, inventory.removeItemNoUpdate(slot));
                setChanged();
                return;
            }
        } else if (inventory.canPlaceItem(0, held)) {
            player.setItemInHand(hand, ItemHandlerHelper.insertItemStacked(port(null), held, false));
        }
    }

    @Override public Component getDisplayName() { return getBlockState().getBlock().getName(); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        if (!(player instanceof ServerPlayer server) || !canUse(server)) return null;
        if (owner == null) placed(server);
        staff = grade();
        return new MachineMenu(id, inv, this);
    }

    boolean enqueue(ServerPlayer player, IndustrialRecipe recipe, int amount, int low) {
        if (!canUse(player) || amount < 1 || amount > 999 || low < 0 || low > amount) return false;
        if (orders.size() >= limit()) return report(player, State.LIMIT);
        if (low > 0 && grade() < 2) return report(player, State.WORKER);
        if (!IndustryOutputs.known(player, recipe)) return report(player, State.LOCKED);
        clearance = IndustryRules.realm(player);
        orders.add(new ProductionOrder(recipe, amount, low));
        paused = false;
        setChanged();
        return true;
    }

    boolean suit(ServerPlayer player, IndustrialRecipe selection) {
        if (!selection.equipment() || grade() < 3 || orders.size()+4 > limit()) return report(player, State.WORKER);
        var set = IndustryRules.suit(selection);
        if (set.size() != 4 || set.stream().anyMatch(s -> !IndustryOutputs.known(player, s))) return report(player, State.LOCKED);
        for (var recipe : set) enqueue(player, recipe, 1, 0);
        return true;
    }

    private boolean report(ServerPlayer player, State state) {
        player.displayClientMessage(Component.literal(state.text), true);
        return false;
    }

    private void waitFor(State reason, IndustrialRecipe step, int amount) {
        if (status != State.IDLE && status != State.STOCKED) return;
        status = reason;
        detail = IndustryRules.recipes().indexOf(step);
        shortage = amount;
    }

    private void missing(String key, int amount) {
        if (status != State.IDLE && status != State.STOCKED) return;
        status = State.MISSING;
        detail = BuiltInRegistries.ITEM.getId(ForgingIngredients.display(key, List.of()).getItem());
        shortage = amount;
    }

    private void delivered(WorkshopNetwork network, WorkshopNetwork.Station station, WorkBatch batch) {
        var cfg = IndustryRules.config();
        String product = batch.step.product().substring(batch.step.product().indexOf(':') + 1);
        if (cfg.heatProducts().contains(product)) heat = Math.min(heat + 1, cfg.heatCapacity());
        if (station.machine() != null) {
            int from = station.machine().spec().element();
            if (network.connected(from))
                resonance[from] = Math.min(cfg.resonanceCapacity(), resonance[from] + batch.watts * batch.duration / cfg.resonanceDivisor());
        }
    }

    private void run(ServerLevel server, WorkshopNetwork network, Container warehouse) {
        var it = running.iterator();
        while (it.hasNext()) {
            var batch = it.next();
            if (!batch.ready()) {
                var station = network.find(batch.step);
                if (station == null) {
                    waitFor(network.supports(batch.step) ? State.BUSY : State.STATION, batch.step, 0);
                    continue;
                }
                if (batch.watts > network.watts()) { waitFor(State.POWER, batch.step, batch.watts); continue; }
                if (!power(batch.watts)) { waitFor(State.FUEL, batch.step, 1); continue; }
                network.reserve(station, batch.watts);
                if (batch.runSecond()) delivered(network, station, batch);
                setChanged();
            }
            if (batch.ready()) {
                if (inventory.deliver(batch.output, batch.finishedProduct, warehouse)) {
                    it.remove();
                    setChanged();
                } else waitFor(batch.finishedProduct ? State.BLOCKED : State.BUFFER, batch.step, 0);
            }
        }
    }

    LinePlanner.Plan preview(IndustrialRecipe step, int amount) {
        var golem = operator();
        Container warehouse = golem == null ? null : golem.lineStorage(owner, worldPosition);
        var stock = new MachineBuffer.Supply(inventory, warehouse, floors);
        return plan(step, amount, stock, new WorkshopNetwork((ServerLevel)level, this));
    }

    private LinePlanner.Plan plan(IndustrialRecipe step, int amount, MachineBuffer.Supply store, WorkshopNetwork network) {
        boolean recycle = IndustryRules.planner().producers(IndustryRules.COLD).stream()
                .anyMatch(r -> r.route().equals("return") && r.realm() <= clearance && network.supports(r));
        return IndustryRules.planner().plan(List.of(new LinePlanner.Request(step, amount)), projected(store), route, recycle);
    }

    private Map<String,Integer> projected(MachineBuffer.Supply store) {
        var counts = new HashMap<>(store.counts);
        for (var batch : running) {
            for (var output : batch.output)
                if (!batch.finishedProduct) counts.merge(IndustryRules.id(output), output.getCount(), Integer::sum);
        }
        return counts;
    }

    private int present(String product, MachineBuffer.Supply store) {
        int total = store.counts.getOrDefault(product, 0);
        for (int i = MachineBuffer.OUTPUT; i < MachineBuffer.FUEL; i++) {
            var stack = inventory.getItem(i);
            if (IndustryRules.id(stack).equals(product)) total += stack.getCount();
        }
        for (var batch : running) for (var stack : batch.output)
            if (IndustryRules.id(stack).equals(product)) total += stack.getCount();
        return total;
    }
    private boolean begin(ServerLevel server, WorkshopNetwork network, MachineBuffer.Supply store,
                          IndustrialRecipe step, boolean finalStep) {
        if (step.realm() > clearance) { waitFor(State.LOCKED, step, 0); return false; }
        var station = network.find(step);
        if (station == null) {
            if (!network.supports(step)) waitFor(State.STATION, step, 0);
            return false;
        }
        var actor = server.getServer().getPlayerList().getPlayer(owner);
        if (step.station().equals("alchemy") || step.station().equals("talisman") || step.equipment()) {
            if (actor == null) { waitFor(State.OWNER, step, 0); return false; }
            if (!IndustryOutputs.known(actor, step)) { waitFor(State.LOCKED, step, 0); return false; }
        }
        var cfg = IndustryRules.config();
        var inputs = new LinkedHashMap<>(step.inputs());
        boolean useBolt = station.charged(step);
        if (useBolt) inputs.remove(IndustryRules.LIGHTNING);
        boolean printing = step.station().equals("talisman");
        if (printing && sealPower == 0) inputs.merge(IndustryRules.FUEL, 1, Integer::sum);
        var paid = store.reserve(inputs);
        if (paid == null) {
            for (var entry : inputs.entrySet()) {
                int gap = entry.getValue() - store.counts.getOrDefault(entry.getKey(), 0);
                if (gap > 0) { missing(entry.getKey(), gap); break; }
            }
            return false;
        }
        boolean heated = step.station().equals("extraction_kettle") && heat > 0;
        int duration = Math.max(1, step.seconds() - (heated ? cfg.heatReduction() : 0));
        int from = station.machine() == null ? -1 : (station.machine().spec().element()+4)%5;
        int discount = from < 0 || !network.connected(from) ? 0
                : Math.min(step.watts() / cfg.resonanceDivisor(), resonance[from] / duration);
        int watts = step.watts() - discount;
        if (network.watts() < watts) { waitFor(State.POWER, step, watts); return false; }
        if (energy < watts && inventory.getItem(MachineBuffer.FUEL).isEmpty()) {
            waitFor(State.FUEL, step, 1);
            return false;
        }
        var output = IndustryOutputs.result(step, actor, 1);
        var room = GolemInventory.copy(inventory);
        for (int i = 0; i < MachineBuffer.INPUTS; i++)
            if (paid.remaining().get(i).isEmpty() && !store.slots.get(i).isEmpty()
                    && store.slots.get(i).getCount() == room.get(i).getCount()) room.set(i, ItemStack.EMPTY);
        for (var existing : running) MachineBuffer.fits(room, existing.output, existing.finishedProduct);
        if (!MachineBuffer.fits(room, output, finalStep) && !(finalStep && store.hasWarehouse())) {
            waitFor(finalStep ? State.BLOCKED : State.BUFFER, step, 0);
            return false;
        }
        // No inventory or energy is touched until all authorizations, outputs and inputs pass together.
        store.commit(paid);
        if (heated) heat--;
        if (discount != 0) resonance[from] -= discount * duration;
        if (useBolt) {
            station.machine().lightning--;
            station.machine().setChanged();
        }
        if (printing) sealPower = (sealPower + cfg.talismanYield()-1) % cfg.talismanYield();
        var batch = new WorkBatch(++serial, step, finalStep, duration, watts, paid.consumed(), output);
        network.reserve(station, watts);
        running.add(batch);
        setChanged();
        return true;
    }

    private void dispatch(ServerLevel server, WorkshopNetwork network, Container warehouse) {
        int size = orders.size();
        if (size == 0 || running.size() >= network.size()) return;
        var store = new MachineBuffer.Supply(inventory, warehouse, floors);
        boolean purchased = false;
        for (int n = 0; n < size; n++) {
            var order = orders.get((cursor + n) % size);
            int wanted = order.required(present(order.step.product(), store));
            if (wanted == 0) continue;
            var plan = plan(order.step, wanted, store, network);
            if (!purchased && staff == 4 && purchase.remaining > 0 && !plan.missing().isEmpty()
                    && route != LinePlanner.Route.MANUAL && plan.batches().keySet().stream().allMatch(network::supports)) {
                var actor = server.getServer().getPlayerList().getPlayer(owner);
                var result = purchase.deliver(actor, inventory, plan.missing());
                if (result != null) {
                    purchased = true;
                    waitFor(result, order.step, 0);
                    store = new MachineBuffer.Supply(inventory, warehouse, floors);
                    setChanged();
                }
            }
            for (var pair : plan.batches().entrySet()) {
                var step = pair.getKey();
                boolean finalStep = step == order.step;
                for (int i = 0; i < pair.getValue() && running.size() < network.size(); i++) {
                    if (!begin(server, network, store, step, finalStep)) break;
                    if (finalStep) order.started();
                    store = new MachineBuffer.Supply(inventory, warehouse, floors);
                }
            }
        }
        if (orders.removeIf(order -> order.low == 0 && order.remaining == 0)) setChanged();
        cursor = (cursor + 1) % Math.max(1, orders.size());
    }

    void tick(ServerLevel server) {
        if (Math.floorMod(server.getGameTime()+worldPosition.hashCode(), 20) != 0) return;
        status = State.IDLE;
        load = 0;
        detail = -1;
        shortage = 0;
        if (paused) { status = State.PAUSED; return; }
        if (orders.isEmpty() && running.isEmpty()) return;
        if (!formed()) { status = State.UNLOADED; return; }
        var golem = operator();
        if (worker != null && golem == null) { status = State.WORKER; return; }
        staff = golem == null ? 0 : golem.grade();
        Container warehouse = golem == null ? null : golem.lineStorage(owner, worldPosition);
        var network = new WorkshopNetwork(server, this);
        connected = network.size();
        for (int i = 0; i < resonance.length; i++) if (!network.connected(i)) resonance[i] = 0;
        run(server, network, warehouse);
        dispatch(server, network, warehouse);
        if (!running.isEmpty() && (load > 0 || status == State.IDLE)) status = State.RUNNING;
        else if (status == State.IDLE && !orders.isEmpty()) status = State.STOCKED;
    }

    CompoundTag program() {
        var tag = new CompoundTag();
        tag.putString("Route", route.name());
        ListTag todo = new ListTag();
        for (var order : orders) todo.add(order.save());
        tag.put("Orders", todo);
        var keep = new CompoundTag();
        floors.forEach(keep::putInt);
        tag.put("Floors", keep);
        return tag;
    }

    private void readProgram(CompoundTag tag) {
        route = Arrays.stream(LinePlanner.Route.values()).filter(r -> r.name().equals(tag.getString("Route")))
                .findFirst().orElse(LinePlanner.Route.AUTO);
        orders.clear();
        for (var elem : tag.getList("Orders", Tag.TAG_COMPOUND)) {
            var order = ProductionOrder.load((CompoundTag) elem);
            if (order != null && orders.size() < 8) orders.add(order);
        }
        floors.clear();
        var keep = tag.getCompound("Floors");
        for (String key : keep.getAllKeys()) if (floors.size() < 32 && keep.getInt(key) > 0)
            floors.put(key, Math.min(999, keep.getInt(key)));
    }

    boolean applyProgram(ServerPlayer player, CompoundTag tag) {
        if (!canUse(player) || busy() || !orders.isEmpty()) return false;
        var before = program();
        readProgram(tag);
        if (orders.size() > limit() || orders.stream().anyMatch(o ->
                o.low > 0 && grade() < 2 || !IndustryOutputs.known(player, o.step))) {
            readProgram(before);
            return false;
        }
        clearance = IndustryRules.realm(player);
        setChanged();
        return true;
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.saveAdditional(tag, lookup);
        var contents = NonNullList.withSize(MachineBuffer.SIZE, ItemStack.EMPTY);
        for (int i = 0; i < contents.size(); i++) contents.set(i, inventory.getItem(i));
        ContainerHelper.saveAllItems(tag, contents, lookup);
        if (owner != null) tag.putUUID("Owner", owner);
        if (worker != null) tag.putUUID("Worker", worker);
        tag.putInt("Access", clearance);
        tag.putInt("Energy", energy);
        tag.putInt("Heat", heat);
        tag.putIntArray("Resonance", resonance);
        tag.putInt("Charge", lightning);
        tag.putInt("PrintPower", sealPower);
        tag.putLong("Serial", serial);
        tag.putBoolean("Paused", paused);
        tag.put("Program", program());
        tag.put("Purchase", purchase.save());
        var batches = new ListTag();
        for (var batch : running) batches.add(batch.save(lookup));
        tag.put("Batches", batches);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.loadAdditional(tag, lookup);
        var contents = NonNullList.withSize(MachineBuffer.SIZE, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, contents, lookup);
        for (int i = 0; i < contents.size(); i++) inventory.setItem(i, contents.get(i));
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        worker = tag.hasUUID("Worker") ? tag.getUUID("Worker") : null;
        clearance = tag.getInt("Access");
        energy = tag.getInt("Energy");
        heat = tag.getInt("Heat");
        lightning = tag.getInt("Charge");
        sealPower = tag.getInt("PrintPower");
        serial = tag.getLong("Serial");
        paused = tag.getBoolean("Paused");
        int[] saved = tag.getIntArray("Resonance");
        if (saved.length == resonance.length) System.arraycopy(saved, 0, resonance, 0, saved.length);
        readProgram(tag.getCompound("Program"));
        purchase.load(tag.getCompound("Purchase"));
        running.clear();
        for (var row : tag.getList("Batches", Tag.TAG_COMPOUND)) {
            var batch = WorkBatch.load((CompoundTag) row, lookup);
            if (batch != null && running.size() < IndustryRules.config().maxStations()) running.add(batch);
        }
    }
}
