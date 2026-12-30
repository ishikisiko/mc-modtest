package com.example.yuanxian.alchemy.array;

import com.example.yuanxian.golem.GolemFurnace;
import com.example.yuanxian.golem.GolemSocket;
import com.example.yuanxian.alchemy.*;
import com.example.yuanxian.alchemy.array.AlchemyArrayRules.Role;
import com.example.yuanxian.alchemy.array.AlchemyArrayRules.Tier;
import com.example.yuanxian.machine.*;
import com.example.yuanxian.aptitude.AptitudeRuntime;
import com.example.yuanxian.block.entity.AlchemyFurnaceBlockEntity;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.crafting.*;
import com.example.yuanxian.item.SpiritStoneTags;
import com.example.yuanxian.spiritstone.SpiritStoneSources;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** The controller owns both herb lanes, the shared output and the frozen batch. */
public final class AlchemyArrayBlockEntity extends BlockEntity implements WorldlyContainer, ChamberHost {
    private final GolemFurnace golemFurnace = new GolemFurnace();

    public GolemFurnace golemFurnace() { return golemFurnace; }

    public static final int SLOT_COUNT = 11;
    public static final int FUEL_SLOT = 2, OUTPUT_START = 3, OUTPUT_END = 7;
    static final int DATA_COUNT = 29;
    static final int MAX_BATCHES = 16;
    private static final int[][] INPUT_SLOTS = {{0, 1, FUEL_SLOT, 7}, {8, 9, FUEL_SLOT, 10}};
    private static final int[] NO_SLOTS = {};

    private NonNullList<ItemStack> items = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);
    private NonNullList<ItemStack> reserved = NonNullList.withSize(4, ItemStack.EMPTY);
    private AlchemyBatch batch;
    private final String[] recipes = {"", ""};
    private final int[] quotas = {1, 0};
    private final int[] routes = new int[4];
    private int lane, completed;

    private UUID authorizer, identity = UUID.randomUUID();
    private int score, lastFailures, lastSuccess, progress, status, duration;
    private CraftingQualityRules.Modifier authorizedModifier = CraftingQualityRules.Modifier.NORMAL;
    private boolean enabled;
    private volatile Tier tier = Tier.NONE; // Read by client chunk baking threads.
    private AlchemyArrayPattern.Assembly structure;
    private int fittedBays;

    public final ContainerData data = new ContainerData() {
        @Override public int get(int i) {
            return switch (i) {
                case 0 -> progress;
                case 1 -> duration;
                case 2 -> status;
                case 3 -> tier.ordinal();
                case 4 -> recipeIndex(0) + 1;
                case 5 -> active() ? 1 : 0;
                case 6 -> enabled ? 1 : 0;
                case 7 -> score;
                case 8 -> lastFailures;
                case 9 -> mismatchIndex() + 1;
                case 10 -> mismatchCount();
                case 11 -> facing().get3DDataValue();
                case 12 -> worldPosition.getX() & 65535;
                case 13 -> worldPosition.getX() >>> 16;
                case 14 -> worldPosition.getY() & 65535;
                case 15 -> worldPosition.getY() >>> 16;
                case 16 -> worldPosition.getZ() & 65535;
                case 17 -> worldPosition.getZ() >>> 16;
                case 18 -> lastSuccess;
                case 19 -> recipeIndex(1) + 1;
                case 20, 21 -> quotas[i - 20];
                case 22 -> lane;
                case 23 -> completed;
                case 24 -> routes[0] | routes[1] << 2 | routes[2] << 4 | routes[3] << 6;
                case 25, 26 -> mismatch(Tier.values()[i - 23]).mismatchIndex() + 1;
                case 27, 28 -> mismatch(Tier.values()[i - 25]).mismatchCount();
                default -> 0;
            };
        }

        @Override public void set(int i, int value) { }
        @Override public int getCount() { return DATA_COUNT; }
    };

    public AlchemyArrayBlockEntity(BlockPos pos, BlockState state) {
        super(AlchemyArrayContent.CONTROLLER_ENTITY.get(), pos, state);
    }

    public boolean active() { return batch != null; }
    public boolean enabled() { return enabled; }
    public boolean formed() { return tier != Tier.NONE; }
    public Tier tier() { return tier; }
    public int fittedBays() { return fittedBays; }
    public boolean running() { return getBlockState().getValue(AlchemyArrayBlock.LIT); }
    public int progress() { return progress; }
    public int duration() { return duration; }
    public int status() { return status; }
    public int failures() { return lastFailures; }
    public String selectedRecipe() { return recipes[0]; }
    public UUID authorizer() { return authorizer; }
    public UUID identity() { return identity; }
    public int mismatchIndex() { return mismatch(Tier.BRONZE).mismatchIndex(); }
    public int mismatchCount() { return mismatch(Tier.BRONZE).mismatchCount(); }

    static int herbSlot(int lane, int ingredient) { return INPUT_SLOTS[lane][ingredient == 2 ? 3 : ingredient]; }
    private static int herbLane(int slot) { return slot >= 8 ? 1 : 0; }
    static boolean outputSlot(int slot) { return slot >= OUTPUT_START && slot < OUTPUT_END; }
    static boolean locked(int slot, int activeLane) {
        return activeLane >= 0 && !outputSlot(slot) && (slot == FUEL_SLOT || herbLane(slot) == activeLane);
    }

    private Direction facing() { return getBlockState().getValue(AlchemyArrayBlock.FACING); }

    private int recipeIndex(int lane) {
        if (recipes[lane].isEmpty()) return -1;
        var all = AlchemyRules.get().recipes();
        for (int i = 0; i < all.size(); i++) if (all.get(i).id().equals(recipes[lane])) return i;
        return -1;
    }

    private AlchemyRules.Recipe recipe(int lane) { return AlchemyRules.get().recipe(recipes[lane]).orElse(null); }

    private Tier requiredTier(int lane) {
        Tier required = recipe(lane).minimumArray();
        return quotas[1] > 0 && required == Tier.BRONZE ? Tier.RETURN_FLAME : required;
    }

    private AlchemyArrayPattern.Check mismatch(Tier target) {
        return structure == null ? new AlchemyArrayPattern.Check(false, -1, 0) : structure.check(target);
    }

    public AlchemyArrayPattern.Check freshCheck() {
        if (level == null) return mismatch(Tier.BRONZE);
        structure = AlchemyArrayPattern.inspect(level, worldPosition, facing());
        Tier before = tier;
        int previousBays = fittedBays;
        tier = structure.tier();
        fittedBays = structure.fittedBays();
        if (!level.isClientSide() && (before != tier || previousBays != fittedBays)) {
            AlchemyArrayPattern.invalidatePorts(level, worldPosition, facing());
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
        return structure.check(tier);
    }

    private boolean validActor(ServerPlayer player, AlchemyArrayMenu menu) {
        return level != null && !level.isClientSide() && player.level() == level && player.isAlive()
                && !player.isSpectator() && player.containerMenu == menu && menu.isFor(this) && stillValid(player);
    }

    private boolean awakened(ServerPlayer player) {
        return CultivationService.craftingAptitudes(player).initialized()
                && CultivationService.getProfile(player).spiritualRoot().isPresent();
    }

    public boolean select(ServerPlayer player, AlchemyArrayMenu menu, int index) {
        return select(player, menu, 0, index);
    }

    boolean select(ServerPlayer player, AlchemyArrayMenu menu, int lane, int index) {
        var all = AlchemyRules.get().recipes();
        if (!validActor(player, menu) || active() || enabled || index < 0 || index >= all.size()) return false;
        if (!awakened(player)) {
            player.displayClientMessage(Component.literal("请先完成测灵与开局天赋确认，再使用丹炉阵。"), true);
            return false;
        }
        var recipe = all.get(index);
        if (!AlchemyKnowledge.knows(player, recipe.id())) return false;
        freshCheck();
        var required = recipe.minimumArray();
        if ((lane == 1 && !tier.supports(Tier.RETURN_FLAME))
                || !tier.supports(required)) {
            player.displayClientMessage(Component.literal("此方需要" + required.label() + "。"), true);
            return false;
        }
        int[] inputs = INPUT_SLOTS[lane];
        var payment = SpiritStoneSources.open(player);
        var plan = AlchemyAutofill.plan(payment.copies(), Arrays.stream(inputs).mapToObj(items::get).toList(),
                recipe.refillItems(), recipe.refillCounts(), 36);
        if (plan.isEmpty() || !payment.commit(plan.get().inventory())) return false;
        for (int i = 0; i < inputs.length; i++) items.set(inputs[i], plan.get().inputs().get(i));
        player.getInventory().setChanged();
        boolean changedRecipe = !recipes[lane].equals(recipe.id());
        recipes[lane] = recipe.id();
        if (lane == 1 && changedRecipe && quotas[1] == 0) quotas[1] = 1;
        if (changedRecipe) resetRotation();
        authorizer = null;
        authorizedModifier = CraftingQualityRules.Modifier.NORMAL;
        score = lastFailures = lastSuccess = progress = 0;
        changed(menu);
        return true;
    }

    boolean adjustQuota(ServerPlayer player, AlchemyArrayMenu menu, int lane, int delta) {
        if (!validActor(player, menu) || !awakened(player) || active() || enabled || golemFurnace.busy()) return false;
        freshCheck();
        if (!tier.supports(Tier.RETURN_FLAME) && !(lane == 1 && delta < 0)) return false;
        if (delta > 0 && (recipe(lane) == null || !tier.supports(requiredTier(lane)))) return false;
        int value = Math.clamp(quotas[lane] + delta, lane == 0 ? 1 : 0, MAX_BATCHES);
        if (value == quotas[lane]) return false;
        quotas[lane] = value;
        resetRotation();
        changed(menu);
        return true;
    }

    boolean cycleRoute(ServerPlayer player, AlchemyArrayMenu menu, int qualityIndex) {
        if (!validActor(player, menu) || !awakened(player)) return false;
        freshCheck();
        if (tier != Tier.CONDENSING) return false;
        routes[qualityIndex] = (routes[qualityIndex] + 1) % 3;
        changed(menu);
        return true;
    }

    public boolean enable(ServerPlayer player, AlchemyArrayMenu menu) {
        if (!validActor(player, menu) || !awakened(player) || active() || enabled || golemFurnace.busy()) return false;
        freshCheck();
        int aptitude = CultivationService.craftingAptitudes(player).alchemy();
        for (int i = 0; i <= (quotas[1] > 0 ? 1 : 0); i++) {
            var recipe = recipe(i);
            if (recipe == null || !tier.supports(requiredTier(i)) || !AlchemyKnowledge.knows(player, recipe.id())) return false;
            if (!recipe.eligible(aptitude)) {
                player.displayClientMessage(Component.literal("炼丹资质不足，此方要求 " + recipe.requiredAptitude() + " 点。"), true);
                return false;
            }
        }
        var recipe = recipe(lane);
        refillChamberFuel(recipe);
        if (!ingredients(recipe, lane) || !fuel(recipe)) return false;
        authorizer = player.getUUID();
        score = aptitude;
        authorizedModifier = CraftingTalents.modifier(player);
        enabled = true;
        beginBatch(recipe);
        changed(menu);
        return true;
    }

    public boolean stop(ServerPlayer player, AlchemyArrayMenu menu) {
        if (!validActor(player, menu)) return false;
        enabled = false;
        changed(menu);
        return true;
    }

    private void changed(AlchemyArrayMenu menu) {
        setChanged();
        menu.broadcastChanges();
    }

    private void resetRotation() {
        lane = 0;
        completed = 0;
    }

    private boolean ingredients(AlchemyRules.Recipe recipe, int lane) {
        if (recipe == null) return false;
        var stacks = List.of(items.get(herbSlot(lane, 0)), items.get(herbSlot(lane, 1)), items.get(herbSlot(lane, 2)));
        return recipe.matchesStacks(stacks) && stacks.get(0).getCount() >= recipe.count(0)
                && stacks.get(1).getCount() >= recipe.count(1);
    }

    private boolean fuel(AlchemyRules.Recipe recipe) {
        var stack = items.get(FUEL_SLOT);
        return SpiritStoneTags.isLowGrade(stack) && stack.getCount() >= recipe.fuelCount();
    }

    private static int reservedCount(AlchemyRules.Recipe recipe, int input) {
        return input == 2 ? recipe.fuelCount() : recipe.count(input == 3 ? 2 : input);
    }

    private void beginBatch(AlchemyRules.Recipe recipe) {
        batch = AlchemyBatch.create(authorizer, recipe, score, authorizedModifier, tier, level.random::nextGaussian);
        for (int i = 0; i < reserved.size(); i++)
            reserved.set(i, items.get(INPUT_SLOTS[lane][i]).copyWithCount(reservedCount(recipe, i)));
        progress = 0;
        duration = recipe.durationTicks();
        setChanged();
    }

    private boolean reservedPresent() {
        for (int i = 0; i < reserved.size(); i++) {
            var held = items.get(INPUT_SLOTS[lane][i]);
            var needed = reserved.get(i);
            if (needed.isEmpty()) {
                if (!held.isEmpty()) return false;
            } else if (!ItemStack.isSameItemSameComponents(held, needed) || held.getCount() < needed.getCount()) {
                return false;
            }
        }
        return true;
    }

    private int produce(AlchemyRules.Recipe recipe) {
        var results = AlchemyOutputs.of(recipe, batch);
        var plan = AlchemyArrayTransactions.outputPlan(items.subList(OUTPUT_START, OUTPUT_END), results, getMaxStackSize());
        if (plan == null) return 3;
        progress++;
        if (progress >= duration) {
            for (int i = 0; i < reserved.size(); i++) items.get(INPUT_SLOTS[lane][i]).shrink(reserved.get(i).getCount());
            for (int i = OUTPUT_START; i < OUTPUT_END; i++) items.set(i, plan.get(i - OUTPUT_START));
            var brewer = ((ServerLevel) level).getServer().getPlayerList().getPlayer(batch.brewer());
            lastSuccess = batch.successfulCount();
            lastFailures = batch.failures();
            if (lastSuccess > 0 && AptitudeRuntime.nearStation(brewer, level, worldPosition))
                AptitudeRuntime.alchemyCompleted(brewer, recipe, results.getLast());
            batch = null;
            reserved = NonNullList.withSize(4, ItemStack.EMPTY);
            progress = 0;
            if (quotas[1] > 0 && ++completed >= quotas[lane]) {
                completed = 0;
                lane = 1 - lane;
            }
        }
        setChanged();
        return enabled ? 4 : 7;
    }

    private int process(AlchemyRules.Recipe recipe) {
        if (!formed()) return 6;
        if (recipe == null) return 0;
        if (!tier.supports(requiredTier(lane))) return 8;
        if (active()) return recipe.acceptsBatch(batch) && reservedPresent() ? produce(recipe) : 1;
        if (!ingredients(recipe, lane)) return 1;
        if (!fuel(recipe)) return 2;
        if (!enabled || authorizer == null || !recipe.eligible(score)) return 5;
        beginBatch(recipe);
        return produce(recipe);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, AlchemyArrayBlockEntity array) {
        array.tick();
    }

    @Override public List<ChamberHost.Seat> chamberSeats(boolean validate) {
        if (validate) freshCheck();
        return AlchemyArrayPattern.chamberSeats(worldPosition, facing(), tier);
    }

    @Override public int chamberRoutes() { return tier == Tier.CONDENSING ? 2 : 0; }

    @Override public net.neoforged.neoforge.items.IItemHandler chamberItems(ChamberEntity.Mode mode, int route) {
        if (mode == ChamberEntity.Mode.OUTPUT)
            return new ChamberInventory(this, slot -> !outputForPort(slot, route, tier).isEmpty(), 3, 4, 5, 6);
        if (mode == ChamberEntity.Mode.INPUT)
            return tier == Tier.BRONZE ? new ChamberInventory(this, slot -> !locked(slot, active() ? lane : -1), 0, 1, 7)
                    : new ChamberInventory(this, slot -> !locked(slot, active() ? lane : -1), 0, 1, 7, 8, 9, 10);
        return null;
    }

    private void refillChamberFuel(AlchemyRules.Recipe recipe) {
        if (recipe == null || !tier.supports(requiredTier(lane)) || !ingredients(recipe, lane)) return;
        int need = recipe.fuelCount() - getItem(FUEL_SLOT).getCount();
        if (need <= 0) return;
        for (var chamber : spiritChambers()) {
            var stones = chamber.takeStone(2, need, true);
            if (stones.isEmpty()) continue;
            int accepted = stones.getCount() - insertPort(FUEL_SLOT, stones, true).getCount();
            if (accepted > 0) insertPort(FUEL_SLOT, chamber.takeStone(2, accepted, false), false);
            need -= accepted;
            if (need == 0) return;
        }
    }

    private void tick() {
        freshCheck();
        var port = GolemSocket.position(worldPosition, facing());
        int workTier = level.hasChunkAt(port) && GolemSocket.matches(level.getBlockState(port), facing()) ? tier.ordinal() : 0;
        boolean golemHeating = golemFurnace.advancing(workTier);
        if (golemHeating) { golemFurnace.tick(workTier); setChanged(); }
        var recipe = recipe(lane);
        duration = recipe == null ? 0 : recipe.durationTicks();
        if (!golemFurnace.busy() && level.getGameTime() % 5 == 0) refillChamberFuel(recipe);
        status = golemFurnace.busy() ? 7 : process(recipe);
        boolean lit = golemHeating || active() && (status == 4 || status == 7);
        BlockState state = getBlockState();
        if (state.getValue(AlchemyArrayBlock.LIT) != lit)
            level.setBlock(worldPosition, state.setValue(AlchemyArrayBlock.LIT, lit), Block.UPDATE_ALL);

    }

    static boolean accepts(AlchemyRules.Recipe recipe, int slot, ItemStack stack) {
        if (recipe == null || stack.isEmpty()) return false;
        if (slot == FUEL_SLOT) return SpiritStoneTags.isLowGrade(stack);
        int[] inputs = INPUT_SLOTS[herbLane(slot)];
        for (int i = 0; i < recipe.ingredients().size(); i++)
            if (slot == inputs[i == 2 ? 3 : i])
                return recipe.ingredients().get(i).equals(AlchemyFurnaceBlockEntity.id(stack));
        return false;
    }

    public boolean accepts(int slot, ItemStack stack) {
        if (slot < 0 || slot >= SLOT_COUNT || outputSlot(slot)) return false;
        int target = slot == FUEL_SLOT ? lane : herbLane(slot);
        if (!accepts(recipe(target), slot, stack)) return false;
        if (!locked(slot, active() ? lane : -1)) return true;
        for (int i = 0; i < reserved.size(); i++)
            if (INPUT_SLOTS[lane][i] == slot) return ItemStack.isSameItemSameComponents(reserved.get(i), stack);
        return false;
    }

    /** Port callers have already checked the live structure and controller identity. */
    ItemStack insertPort(int slot, ItemStack stack, boolean simulate) {
        if (!accepts(slot, stack)) return stack.copy();
        ItemStack current = items.get(slot);
        if (!current.isEmpty() && !ItemStack.isSameItemSameComponents(current, stack)) return stack.copy();
        int count = Math.min(stack.getCount(), Math.min(getMaxStackSize(), stack.getMaxStackSize()) - current.getCount());
        if (count <= 0) return stack.copy();
        ItemStack remainder = stack.copy();
        remainder.shrink(count);
        if (!simulate) {
            if (current.isEmpty()) items.set(slot, stack.copyWithCount(count));
            else current.grow(count);
            setChanged();
        }
        return remainder;
    }

    ItemStack outputForPort(int slot, int outlet, Tier liveTier) {
        ItemStack stack = items.get(slot);
        if (stack.isEmpty()) return ItemStack.EMPTY;
        int destination = liveTier == Tier.CONDENSING ? routes[PillQuality.get(stack) - 1] : 0;
        return destination == outlet ? stack : ItemStack.EMPTY;
    }

    ItemStack extractPort(int slot, int outlet, Tier liveTier, int amount, boolean simulate) {
        if (amount <= 0) return ItemStack.EMPTY;
        ItemStack current = outputForPort(slot, outlet, liveTier);
        if (current.isEmpty()) return ItemStack.EMPTY;
        ItemStack result = current.copyWithCount(Math.min(amount, current.getCount()));
        if (!simulate) {
            current.shrink(result.getCount());
            setChanged();
        }
        return result;
    }

    public SimpleContainer dropSnapshot() {
        var out = new SimpleContainer(SLOT_COUNT);
        for (int i = 0; i < SLOT_COUNT; i++) out.setItem(i, items.get(i).copy());
        return golemFurnace.withDrops(out);
    }

    @Override public int getContainerSize() { return SLOT_COUNT; }
    @Override public boolean isEmpty() { return items.stream().allMatch(ItemStack::isEmpty); }
    @Override public ItemStack getItem(int slot) { return slot >= 0 && slot < SLOT_COUNT ? items.get(slot) : ItemStack.EMPTY; }

    @Override public ItemStack removeItem(int slot, int count) {
        if (slot < 0 || slot >= SLOT_COUNT || locked(slot, active() ? lane : -1)) return ItemStack.EMPTY;
        ItemStack out = ContainerHelper.removeItem(items, slot, count);
        if (!out.isEmpty()) setChanged();
        return out;
    }

    @Override public ItemStack removeItemNoUpdate(int slot) { return removeItem(slot, Integer.MAX_VALUE); }

    @Override public void setItem(int slot, ItemStack stack) {
        if (slot < 0 || slot >= SLOT_COUNT || locked(slot, active() ? lane : -1)) return;
        stack.limitSize(Math.min(getMaxStackSize(), stack.getMaxStackSize()));
        items.set(slot, stack);
        setChanged();
    }

    @Override public boolean canPlaceItem(int slot, ItemStack stack) {
        return !locked(slot, active() ? lane : -1) && accepts(slot, stack);
    }

    // Keep the controller's menu inventory inaccessible through vanilla sided fallback.
    @Override public int[] getSlotsForFace(Direction side) { return NO_SLOTS; }
    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) { return false; }
    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) { return false; }
    @Override public boolean stillValid(Player player) { return Container.stillValidBlockEntity(this, player); }

    @Override public void clearContent() {
        items = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);
        reserved = NonNullList.withSize(4, ItemStack.EMPTY);
        batch = null;
        enabled = false;
        progress = 0;
        resetRotation();
        setChanged();
    }

    @Override public Component getDisplayName() { return Component.literal("丹炉阵"); }

    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new AlchemyArrayMenu(id, inventory, this, data);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries); golemFurnace.save(tag, registries);
        ContainerHelper.saveAllItems(tag, items, registries);
        tag.putInt("Version", 3);
        tag.putUUID("Identity", identity);
        tag.putString("SelectedRecipe", recipes[0]);
        tag.putString("SecondRecipe", recipes[1]);
        tag.putInt("FirstQuota", quotas[0]);
        tag.putInt("SecondQuota", quotas[1]);
        tag.putInt("Lane", lane);
        tag.putInt("Completed", completed);
        tag.putIntArray("Routes", routes.clone());
        tag.putBoolean("Enabled", enabled);
        tag.putDouble("MeanShift", authorizedModifier.meanShift());
        tag.putDouble("VarianceMultiplier", authorizedModifier.varianceMultiplier());
        tag.putInt("Score", score);
        tag.putInt("Failed", lastFailures);
        tag.putInt("Succeeded", lastSuccess);
        tag.putInt("Progress", progress);
        if (authorizer != null) tag.putUUID("Authorizer", authorizer);
        if (batch != null) {
            tag.put("Batch", batch.save());
            CompoundTag inputs = new CompoundTag();
            ContainerHelper.saveAllItems(inputs, reserved, registries);
            tag.put("Reserved", inputs);
        }
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries); golemFurnace.load(tag, registries);
        items = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, registries);
        batch = null;
        reserved = NonNullList.withSize(4, ItemStack.EMPTY);
        progress = score = lastFailures = lastSuccess = 0;
        enabled = false;
        authorizer = null;
        authorizedModifier = CraftingQualityRules.Modifier.NORMAL;
        identity = tag.hasUUID("Identity") ? tag.getUUID("Identity") : UUID.randomUUID();
        recipes[0] = tag.getString("SelectedRecipe");
        recipes[1] = tag.getString("SecondRecipe");
        for (int i = 0; i < recipes.length; i++) if (recipe(i) == null) recipes[i] = "";
        quotas[0] = Math.clamp(tag.getInt("FirstQuota"), 1, MAX_BATCHES);
        quotas[1] = recipes[1].isEmpty() ? 0 : Math.clamp(tag.getInt("SecondQuota"), 0, MAX_BATCHES);
        lane = quotas[1] > 0 && tag.getInt("Lane") == 1 ? 1 : 0;
        completed = Math.clamp(tag.getInt("Completed"), 0, Math.max(0, quotas[lane] - 1));
        var storedRoutes = tag.getIntArray("Routes");
        for (int i = 0; i < routes.length; i++)
            routes[i] = storedRoutes.length == routes.length ? Math.clamp(storedRoutes[i], 0, 2) : 0;

        var recipe = recipe(lane);
        duration = recipe == null ? 0 : recipe.durationTicks();
        if (recipe == null || tag.getInt("Version") != 3 || !validAuthorization(tag, recipe)) return;
        authorizer = tag.getUUID("Authorizer");
        score = tag.getInt("Score");
        enabled = tag.getBoolean("Enabled");
        authorizedModifier = new CraftingQualityRules.Modifier(tag.getDouble("MeanShift"), tag.getDouble("VarianceMultiplier"));
        lastFailures = Math.clamp(tag.getInt("Failed"), 0, 16);
        lastSuccess = Math.clamp(tag.getInt("Succeeded"), 0, 16);
        if (!tag.contains("Batch", Tag.TAG_COMPOUND)) return;
        var restored = AlchemyBatch.read(tag.getCompound("Batch")).orElse(null);
        ContainerHelper.loadAllItems(tag.getCompound("Reserved"), reserved, registries);
        int elapsed = tag.getInt("Progress");
        if (recipe.acceptsBatch(restored) && restored.brewer().equals(authorizer) && restored.score() == score
                && tag.contains("Progress", Tag.TAG_INT) && elapsed >= 0 && elapsed < duration
                && ingredients(recipe, lane) && fuel(recipe) && reservedPresent()) {
            boolean countsMatch = true;
            for (int i = 0; i < reserved.size(); i++) countsMatch &= reserved.get(i).getCount() == reservedCount(recipe, i);
            if (countsMatch) {
                batch = restored;
                progress = elapsed;
                return;
            }
        }
        enabled = false;
        reserved = NonNullList.withSize(4, ItemStack.EMPTY);
    }

    private boolean validAuthorization(CompoundTag tag, AlchemyRules.Recipe recipe) {
        return tag.hasUUID("Authorizer") && tag.contains("MeanShift", Tag.TAG_DOUBLE)
                && Double.isFinite(tag.getDouble("MeanShift")) && tag.contains("VarianceMultiplier", Tag.TAG_DOUBLE)
                && Double.isFinite(tag.getDouble("VarianceMultiplier")) && tag.getDouble("VarianceMultiplier") > 0
                && tag.contains("Score", Tag.TAG_INT) && tag.getInt("Score") >= 0
                && recipe.eligible(tag.getInt("Score"))
                && (quotas[1] == 0 || (recipe(0) != null && recipe(0).eligible(tag.getInt("Score"))
                                      && recipe(1) != null && recipe(1).eligible(tag.getInt("Score"))));
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        tag.putInt("Tier", tier.ordinal());
        tag.putInt("FittedBays", fittedBays);
        return tag;
    }

    @Override public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        Tier before = tier;
        tier = Tier.values()[Math.clamp(tag.getInt("Tier"), 0, Tier.CONDENSING.ordinal())];
        fittedBays = tag.getInt("FittedBays");
        if (before != tier) {
            refreshComponentMeshes(before);
            refreshComponentMeshes(tier);
        }
    }

    private void refreshComponentMeshes(Tier affected) {
        if (level == null || !level.isClientSide()) return;
        for (var cell : AlchemyArrayRules.get().cells(affected)) {
            if (cell.role() == Role.AIR) continue;
            BlockPos pos = AlchemyArrayPattern.worldPos(worldPosition, facing(), cell);
            if (!level.hasChunkAt(pos)) continue;
            BlockState state = level.getBlockState(pos);
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        }
    }

    private void resetPresentation() {
        Tier affected = tier;
        tier = Tier.NONE;
        fittedBays = 0;
        refreshComponentMeshes(affected);
    }

    @Override public void setRemoved() {
        if (level != null && level.isClientSide()) resetPresentation();
        super.setRemoved();
    }

    @Override public void onDataPacket(net.minecraft.network.Connection connection, ClientboundBlockEntityDataPacket packet,
                                       HolderLookup.Provider registries) {
        handleUpdateTag(packet.getTag(), registries);
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

    @Override public void onLoad() {
        super.onLoad();
        refreshComponentMeshes(tier);
        if (level != null && !level.isClientSide()) AlchemyArrayPattern.invalidatePorts(level, worldPosition, facing());
    }

    @Override public void onChunkUnloaded() {
        if (level != null) {
            if (level.isClientSide()) resetPresentation();
            else AlchemyArrayPattern.invalidatePorts(level, worldPosition, facing());
        }
        super.onChunkUnloaded();
    }
}
