package com.example.yuanxian.golem;

import com.example.yuanxian.alchemy.array.AlchemyArrayBlockEntity;
import com.example.yuanxian.forging.ForgingCosts;
import com.example.yuanxian.forging.array.ForgingArrayBlockEntity;
import com.example.yuanxian.industry.MachineEntity;
import com.example.yuanxian.qiankun.QiankunCoreEntity;
import com.example.yuanxian.spiritstone.SpiritStoneSources;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public final class WorkshopGolem extends PathfinderMob {
    private static final EntityDataAccessor<Integer> GRADE = SynchedEntityData.defineId(WorkshopGolem.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> APPEARANCE = SynchedEntityData.defineId(WorkshopGolem.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> WORK_START = SynchedEntityData.defineId(WorkshopGolem.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> GREET_START = SynchedEntityData.defineId(WorkshopGolem.class, EntityDataSerializers.LONG);

    public record Appearance(String key, String name) {}
    public static final List<Appearance> APPEARANCES = List.of(
            new Appearance("suanni", "吞火狻猊"), new Appearance("bronze", "青铜灵童"), new Appearance("owl", "青花瓷鸮"));

    public enum Status {
        IDLE("等待工单"), PORT("请绑定完整生产阵的傀儡接口"), STORAGE("储存不可用"),
        MOVING("前往接口"), BUSY("工位忙碌"), HEATING("正在加工"), FULL("储存已满，成品留在阵中"),
        WAITING("等材料或所需炉阵级别"), STOCKED("库存已达到目标");
        public final String text;
        Status(String text) { this.text = text; }
    }

    private UUID owner;
    private BlockPos port, storage, core;
    private UUID coreId;
    private BlockPos line;
    private boolean forgingStation;
    private final ArrayList<GolemOrders.Order> orders = new ArrayList<>();
    private int active = -1;
    private boolean precursor;
    private Status status = Status.IDLE;

    public WorkshopGolem(EntityType<? extends WorkshopGolem> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 24).add(Attributes.MOVEMENT_SPEED, .23)
                .add(Attributes.KNOCKBACK_RESISTANCE, .35).add(Attributes.FOLLOW_RANGE, 24);
    }

    @Override protected void registerGoals() { goalSelector.addGoal(0, new FloatGoal(this)); }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.IRON_GOLEM_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.IRON_GOLEM_DEATH; }
    @Override protected void playStepSound(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        playSound(SoundEvents.WOOD_STEP, .2F, 1.2F);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(GRADE, 1);
        builder.define(APPEARANCE, 0);
        builder.define(WORK_START, -1L);
        builder.define(GREET_START, -1L);
    }

    public int grade() { return entityData.get(GRADE); }
    public boolean working() { return workStart() >= 0; }
    public long workStart() { return entityData.get(WORK_START); }
    public long greetStart() { return entityData.get(GREET_START); }
    public int appearance() { return entityData.get(APPEARANCE); }
    public Status status() { return status; }
    public boolean owned(Player player) { return isAlive() && player.getUUID().equals(owner) && !player.isSpectator(); }
    void claim(ServerPlayer player) {
        if (owner != null) return;
        owner = player.getUUID();
        face(player.getX(), player.getZ());
    }

    void acknowledge(ServerPlayer player) {
        if (!owned(player) || working() || !getNavigation().isDone()) return;
        face(player.getX(), player.getZ());
        entityData.set(GREET_START, level().getGameTime());
    }

    private void face(double x, double z) {
        float yaw = (float) Math.toDegrees(Math.atan2(getX() - x, z - getZ()));
        setYRot(yaw);
        setYHeadRot(yaw);
        setYBodyRot(yaw);
    }

    int orderCount() { return orders.size(); }
    GolemOrders.Order order(int index) { return index >= 0 && index < orders.size() ? orders.get(index) : null; }
    int activeOrder() { return active; }

    private ServerLevel world() { return (ServerLevel) level(); }
    BlockEntity station() { return port == null ? null : GolemSocket.controller(level(), port); }
    boolean forgingStation() { return forgingStation; }
    boolean central() { return core != null; }
    boolean linked(QiankunCoreEntity central) {
        return core != null && core.equals(central.getBlockPos()) && central.identity().equals(coreId);
    }

    private boolean toLocal(BlockPos pos) {
        return pos.closerThan(workOrigin(), GolemRules.INSTANCE.local_range() + .001);
    }

    private BlockPos workOrigin() {
        if (line != null) return line;
        return port == null ? blockPosition() : port;
    }

    private boolean permission(ServerPlayer player, BlockPos pos) {
        return player.level() == level() && world().hasChunkAt(pos) && world().mayInteract(player, pos);
    }

    boolean bindPort(ServerPlayer player, BlockPos pos) {
        var controller = GolemSocket.controller(world(), pos);
        if (!owned(player) || !permission(player, pos) || controller == null || !permission(player, controller.getBlockPos())
                || active >= 0 || !pos.closerThan(blockPosition(), GolemRules.INSTANCE.local_range() + .001)) return false;
        var previous = station();
        if (previous != null && GolemOrders.furnace(previous).ownedBy(getUUID())) return false;
        if (!pos.equals(port)) orders.clear();
        line = null;
        port = pos.immutable();
        forgingStation = controller instanceof ForgingArrayBlockEntity;
        if (storage != null && !toLocal(storage)) storage = null;
        if (core != null && !core.closerThan(port, GolemRules.INSTANCE.network_range() + .001)) {
            core = null;
            coreId = null;
        }
        return true;
    }

    boolean bindStorage(ServerPlayer player, BlockPos pos) {
        if (!owned(player) || !permission(player, pos) || active >= 0) return false;
        var target = level().getBlockEntity(pos);
        if (target instanceof QiankunCoreEntity network && grade() >= 3 && network.available()
                && pos.closerThan(workOrigin(), GolemRules.INSTANCE.network_range() + .001)) {
            core = pos.immutable();
            coreId = network.identity();
            return true;
        }
        if ((target instanceof ChestBlockEntity || target instanceof BarrelBlockEntity) && toLocal(pos)) {
            storage = pos.immutable();
            core = null;
            coreId = null;
            return true;
        }
        return false;
    }

    public boolean bindLine(ServerPlayer player, BlockPos machine) {
        if (!owned(player) || !permission(player, machine) || active >= 0 || !orders.isEmpty()
                || !machine.closerThan(blockPosition(), GolemRules.INSTANCE.local_range() + .001)) return false;
        var previous = station();
        if (previous != null && GolemOrders.furnace(previous).ownedBy(getUUID())) return false;
        port = null;
        line = machine.immutable();
        if (storage != null && !toLocal(storage)) storage = null;
        if (core != null && !core.closerThan(line, GolemRules.INSTANCE.network_range() + .001)) {
            core = null;
            coreId = null;
        }
        return true;
    }

    public boolean assignedTo(UUID id, BlockPos machine) {
        return isAlive() && id.equals(owner) && machine.equals(line)
                && machine.closerThan(blockPosition(), GolemRules.INSTANCE.local_range() + .001);
    }

    public Container lineStorage(UUID id, BlockPos machine) {
        return assignedTo(id, machine) ? storage() : null;
    }

    private Container storage() {
        if (core != null) {
            if (!level().hasChunkAt(core)) return null;
            return level().getBlockEntity(core) instanceof QiankunCoreEntity network && linked(network) && network.available()
                    ? network.storage() : null;
        }
        if (storage == null || !level().hasChunkAt(storage) || !toLocal(storage)) return null;
        var entity = level().getBlockEntity(storage);
        if (entity instanceof ChestBlockEntity chest && chest.getLootTable() == null) return chest;
        if (entity instanceof BarrelBlockEntity barrel && barrel.getLootTable() == null) return barrel;
        return null;
    }

    boolean upgrade(ServerPlayer player) {
        if (!owned(player) || grade() == 4) return false;
        var source = SpiritStoneSources.open(player);
        var paid = ForgingCosts.plan(source.copies(), GolemRules.INSTANCE.upgrades().get(grade() - 1));
        if (paid.isEmpty() || !source.commit(paid.get())) return false;
        entityData.set(GRADE, grade() + 1);
        playSound(SoundEvents.ANVIL_USE, .55F, 1.5F);
        return true;
    }

    boolean addOrder(ServerPlayer player, GolemOrders.Recipe recipe, int amount, boolean stock, int handle, GolemOrders.Recipe chain, int trait) {
        if (!owned(player) || orders.size() >= (grade() == 1 ? 1 : grade() == 2 ? 4 : 8)
                || handle < 0 || handle >= GolemRules.INSTANCE.handles().size()) return false;
        var station = station();
        if (station == null || !permission(player, station.getBlockPos())) return false;
        var destination = central() ? core : storage;
        if (destination == null || !permission(player, destination)) return false;
        var order = GolemOrders.authorize(player, station, recipe, GolemRules.INSTANCE.handles().get(handle),
                grade(), amount, stock, chain, trait);
        if (order == null) return false;
        orders.add(order);
        return true;
    }

    boolean addArmorSet(ServerPlayer player, GolemOrders.Recipe recipe, int count, boolean stock, GolemOrders.Recipe chain) {
        var recipes = GolemOrders.armorSet(recipe);
        var station = station();
        var destination = central() ? core : storage;
        if (!owned(player) || grade() < 3 || recipes.size() != 4 || orders.size() + recipes.size() > 8
                || station == null || !permission(player, station.getBlockPos())
                || destination == null || !permission(player, destination)) return false;
        var entries = new ArrayList<GolemOrders.Order>();
        for (var piece : recipes) {
            var order = GolemOrders.authorize(player, station, piece, GolemRules.INSTANCE.handles().getFirst(),
                    grade(), count, stock, chain, 0);
            if (order == null) return false;
            entries.add(order);
        }
        orders.addAll(entries);
        return true;
    }

    boolean discardOrder(int index) {
        if (index < 0 || index >= orders.size() || index == active) return false;
        orders.remove(index);
        if (active > index) active--;
        return true;
    }

    boolean cancelRecovery() {
        var station = station();
        if (station == null || active < 0 || storage() == null) return false;
        var furnace = GolemOrders.furnace(station);
        if (!furnace.ownedBy(getUUID()) || !furnace.recover(owner, false, storage())) return false;
        station.setChanged();
        int index = active;
        active = -1;
        precursor = false;
        return discardOrder(index);
    }

    void open(ServerPlayer player, QiankunCoreEntity remote) {
        if (!owned(player)) return;
        player.openMenu(new SimpleMenuProvider((id, inv, ignored) -> new GolemMenu(id, inv, this, remote),
                Component.literal("机关傀儡")));
    }

    InteractionResult cycleAppearance(ServerPlayer player) {
        if (!owned(player)) {
            player.displayClientMessage(Component.literal("只有主人能更换傀儡外观。"), true);
            return InteractionResult.FAIL;
        }
        int next = (appearance() + 1) % APPEARANCES.size();
        entityData.set(APPEARANCE, next);
        player.displayClientMessage(Component.literal("已切换为" + APPEARANCES.get(next).name() + "。"), true);
        return InteractionResult.CONSUME;
    }

    @Override protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        // 潜行换装时让副手魔杖接手，平时仍可用空主手打开工单。
        if (player.getItemInHand(hand).is(GolemContent.WAND.get())
                || (player.isShiftKeyDown() && player.getOffhandItem().is(GolemContent.WAND.get()))) {
            return InteractionResult.PASS;
        }
        if (!(player instanceof ServerPlayer server)) return InteractionResult.SUCCESS;
        if (owned(server)) open(server, null);
        else server.displayClientMessage(Component.literal("此傀儡由它的主人派工。"), true);
        return InteractionResult.CONSUME;
    }

    @Override public void tick() {
        super.tick();
        if (level() instanceof ServerLevel && isAlive() && tickCount % 10 == 0) {
            status = work();
            updateWorkPose();
        }
    }

    private void updateWorkPose() {
        BlockPos target = status == Status.HEATING ? port : null;
        // 工坊可在本地范围内远程派工，只有站在运行设备旁才伸手操作。
        if (line != null && line.closerToCenterThan(position(), 1.5) && level().hasChunkAt(line)
                && level().getBlockEntity(line) instanceof MachineEntity machine && machine.operatedBy(this)) {
            target = line;
        }
        if (target != null) {
            face(target.getX() + .5, target.getZ() + .5);
            if (!working()) entityData.set(WORK_START, level().getGameTime());
        } else if (working()) {
            entityData.set(WORK_START, -1L);
        }
        if ((target != null || status == Status.MOVING) && greetStart() >= 0) entityData.set(GREET_START, -1L);
    }

    private Status work() {
        if (orders.isEmpty() && active < 0) {
            getNavigation().stop();
            return Status.IDLE;
        }
        var station = station();
        if (station == null) { getNavigation().stop(); return Status.PORT; }
        var front = level().getBlockState(port).getValue(BlockStateProperties.HORIZONTAL_FACING);
        var stand = Vec3.atBottomCenterOf(port.relative(front).above());
        // Ground navigation can finish at the adjacent node when the shell reaches
        // into the last step. Only accept a worker on the front side of this socket.
        var offset = position().subtract(stand);
        var ahead = position().subtract(Vec3.atCenterOf(port));
        boolean atStation = Math.abs(offset.y) < .75 && offset.horizontalDistanceSqr() <= 2.25
                && ahead.x * front.getStepX() + ahead.z * front.getStepZ() > .25;
        if (!atStation) {
            if (!stand.closerThan(position(), GolemRules.INSTANCE.local_range() + 1)) {
                getNavigation().stop();
                return Status.PORT;
            }
            getNavigation().moveTo(stand.x, stand.y, stand.z, 1);
            return Status.MOVING;
        }
        getNavigation().stop();
        var face = Vec3.atCenterOf(port.above());
        getLookControl().setLookAt(face.x, face.y, face.z);
        var furnace = GolemOrders.furnace(station);
        if (furnace.ownedBy(getUUID())) {
            if (!furnace.ready()) return Status.HEATING;
            var inventory = storage();
            if (inventory == null) return Status.STORAGE;
            if (!furnace.deliver(getUUID(), inventory)) return Status.FULL;
            station.setChanged();
            var order = order(active);
            if (order != null && !precursor && !order.stock()) {
                if (order.amount() == 1) orders.remove(active);
                else orders.set(active, order.remaining());
            }
            active = -1;
            precursor = false;
            return Status.IDLE;
        }
        active = -1;
        precursor = false;
        var inventory = storage();
        if (inventory == null) return Status.STORAGE;
        if (!GolemOrders.available(station)) return Status.BUSY;
        var snapshot = GolemInventory.copy(inventory);
        boolean stocked = true;
        for (int i = 0; i < orders.size(); i++) {
            var order = orders.get(i);
            if (order.stock() && GolemOrders.stock(order, snapshot) >= order.amount()) continue;
            stocked = false;
            var plan = GolemOrders.prepare(station, order, snapshot, owner, getRandom());
            boolean subtask = false;
            if (plan == null && station instanceof ForgingArrayBlockEntity forge) {
                plan = GolemOrders.precursor(forge, order, snapshot);
                subtask = plan != null;
            }
            if (plan == null) continue;
            GolemInventory.commit(inventory, plan.remaining());
            furnace.loadBatch(getUUID(), owner, plan);
            active = i;
            precursor = subtask;
            station.setChanged();
            playSound(SoundEvents.WOODEN_BUTTON_CLICK_ON, .3F, .85F);
            return Status.HEATING;
        }
        return stocked ? Status.STOCKED : Status.WAITING;
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (owner != null) tag.putUUID("Owner", owner);
        if (port != null) tag.putLong("Port", port.asLong());
        if (storage != null) tag.putLong("Storage", storage.asLong());
        if (core != null && coreId != null) {
            tag.putLong("Central", core.asLong());
            tag.putUUID("CentralId", coreId);
        }
        if (line != null) tag.putLong("Line", line.asLong());
        tag.putInt("Grade", grade());
        tag.putInt("Appearance", appearance());
        tag.putBoolean("Forging", forgingStation);
        tag.putInt("WorkingOrder", active);
        tag.putBoolean("Precursor", precursor);
        var saved = new ListTag();
        for (var order : orders) saved.add(order.save());
        tag.put("Orders", saved);
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        line = tag.contains("Line", Tag.TAG_LONG) ? BlockPos.of(tag.getLong("Line")) : null;
        port = tag.contains("Port", Tag.TAG_LONG) ? BlockPos.of(tag.getLong("Port")) : null;
        storage = tag.contains("Storage", Tag.TAG_LONG) ? BlockPos.of(tag.getLong("Storage")) : null;
        coreId = tag.hasUUID("CentralId") ? tag.getUUID("CentralId") : null;
        core = coreId != null ? BlockPos.of(tag.getLong("Central")) : null;
        entityData.set(GRADE, Math.clamp(tag.getInt("Grade"), 1, 4));
        int appearance = tag.getInt("Appearance");
        entityData.set(APPEARANCE, appearance >= 0 && appearance < APPEARANCES.size() ? appearance : 0);
        forgingStation = tag.getBoolean("Forging");
        orders.clear();
        for (var entry : tag.getList("Orders", Tag.TAG_COMPOUND)) {
            var order = GolemOrders.Order.load((CompoundTag) entry);
            if (orders.size() < 8 && order != null && owner != null
                    && Objects.requireNonNull(GolemRules.handle(order.handle())).grade() <= grade()) orders.add(order);
        }
        active = tag.contains("WorkingOrder", Tag.TAG_INT) && order(tag.getInt("WorkingOrder")) != null ? tag.getInt("WorkingOrder") : -1;
        precursor = tag.getBoolean("Precursor");
    }
}
