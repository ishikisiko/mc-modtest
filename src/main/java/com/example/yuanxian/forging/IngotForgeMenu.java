package com.example.yuanxian.forging;

import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.entity.flight.SwordRefinement;
import com.example.yuanxian.entity.flight.SwordRefinement.Line;
import com.example.yuanxian.entity.flight.SwordTier;
import com.example.yuanxian.forging.array.ForgingArrayBlockEntity;
import com.example.yuanxian.forging.array.ForgingArrayRules.Tier;
import com.example.yuanxian.spiritstone.SpiritStoneSources;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class IngotForgeMenu extends AbstractContainerMenu {
    public static final int OPEN_BUTTON = 6;
    public static final int WIDTH = 316, HEIGHT = 238;
    public static final int OUTPUT_X = 275, OUTPUT_Y = 126, INVENTORY_X = 77, INVENTORY_Y = 159;
    public static final String TEXT = "screen.yuanxian.ingot_forge.";
    public static final int UPGRADE_VIEW = 2000, RECAST_BUTTON = 2001, REFINE_BUTTON = 2002, REGRADE_BUTTON = 2003;
    public static final int SWORD_UPGRADE = 2010, SWORD_REFINE = 2011;
    private static final int WEAPON_SLOT = 1, PLAYER_START = 2;

    private enum Status { READY, COMPLETE, TAKE_RESULT, NEED_REALM, NEED_ARRAY, BUSY, MISSING, NEED_TIER,
        TAKE_WEAPON, NO_UPGRADE, NEED_EXPERIENCE }

    private final Inventory inventory;
    private final BlockEntity station;
    private final SimpleContainer result = new SimpleContainer(2);
    private final DataSlot status = DataSlot.standalone();
    private final DataSlot upgradeView = DataSlot.standalone();
    private final DataSlot remaining = DataSlot.standalone();
    private ItemStack working = ItemStack.EMPTY;
    private long finishAt;
    private static final String ENERGY = "YuanxianForgeCredit";

    public IngotForgeMenu(int id, Inventory inventory) {
        this(id, inventory, null);
    }

    private IngotForgeMenu(int id, Inventory inventory, BlockEntity station) {
        super(ForgingMenus.INGOTS.get(), id);
        this.inventory = inventory;
        this.station = station;
        addSlot(new Slot(result, 0, OUTPUT_X, OUTPUT_Y) {
            @Override public boolean mayPlace(ItemStack stack) { return false; }
        });
        addSlot(new Slot(result, WEAPON_SLOT, 35, 64) {
            @Override public boolean isActive() { return upgrades(); }
            @Override public boolean mayPlace(ItemStack stack) { return upgrades() && upgradeable(stack); }
            @Override public int getMaxStackSize() { return 1; }
            @Override public void setChanged() { super.setChanged(); status.set(Status.READY.ordinal()); }
        });
        for (int i = 0; i < 27; i++) {
            addSlot(new Slot(inventory, i + 9, INVENTORY_X + i % 9 * 18, INVENTORY_Y + i / 9 * 18));
        }
        for (int i = 0; i < 9; i++) {
            addSlot(new Slot(inventory, i, INVENTORY_X + i * 18, INVENTORY_Y + 58));
        }
        addDataSlot(status);
        addDataSlot(upgradeView);
        addDataSlot(remaining);
    }

    public static boolean open(ServerPlayer player, BlockEntity station) {
        if (!(station instanceof PreparationBlockEntity || station instanceof ForgingArrayBlockEntity)
                || !usable(station, player)) return false;
        return player.openMenu(new SimpleMenuProvider((id, inventory, ignored) ->
                new IngotForgeMenu(id, inventory, station), Component.translatable(TEXT + "title"))).isPresent();
    }

    private static boolean usable(BlockEntity station, Player player) {
        return player.isAlive() && !player.isSpectator() && station.getLevel() == player.level()
                && !station.isRemoved() && Container.stillValidBlockEntity(station, player);
    }

    public ItemStack output() { return result.getItem(0); }
    public ItemStack weapon() { return result.getItem(WEAPON_SLOT); }
    public boolean upgrades() { return upgradeView.get() != 0; }
    public int status() { return status.get(); }

    @Override
    public boolean stillValid(Player player) {
        return player == inventory.player && (station == null || usable(station, player));
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        if (!(player instanceof ServerPlayer server) || station == null || player.containerMenu != this
                || !stillValid(player)) return false;
        if (!working.isEmpty()) return false;
        if (button == UPGRADE_VIEW) {
            if (!weapon().isEmpty()) return finish(Status.TAKE_WEAPON);
            if (!output().isEmpty()) return finish(Status.TAKE_RESULT);
            upgradeView.set(upgrades() ? 0 : 1);
            return finish(Status.READY);
        }
        if (upgrades()) {
            return switch (button) {
                case REGRADE_BUTTON -> beginRegrade(server);
                case RECAST_BUTTON -> upgrade(server, WeaponUpgrade.RECAST);
                case REFINE_BUTTON -> upgrade(server, WeaponUpgrade.REFINE);
                case SWORD_UPGRADE -> upgradeSword(server);
                default -> button >= SWORD_REFINE && button < SWORD_REFINE + Line.values().length
                        && refineSword(server, Line.values()[button - SWORD_REFINE]);
            };
        }
        var recipes = IngotRecipes.all();
        if (button < 0 || button >= recipes.size()) return false;
        if (!output().isEmpty()) return finish(Status.TAKE_RESULT);
        var recipe = recipes.get(button);
        var blocked = stationStatus(recipe.minimumTier());
        if (blocked != Status.READY) return finish(blocked);
        if (!reachedRealm(server, recipe)) return finish(Status.NEED_REALM);
        var forged = recipe.result();
        if (!pay(server, recipe.costs())) return finish(Status.MISSING);
        recipe.returns().forEach((key, count) ->
                server.getInventory().placeItemBackInInventory(com.example.yuanxian.industry.IndustryRules.stack(key, count)));
        result.setItem(0, forged);
        return finish(Status.COMPLETE);
    }

    private static boolean upgradeable(ItemStack stack) {
        return MaterialGrades.piece(stack) != null || WeaponUpgrade.supported(stack) || SwordTier.of(stack) != null;
    }

    private boolean upgradeSword(ServerPlayer player) {
        if (!output().isEmpty()) return finish(Status.TAKE_RESULT);
        var next = SwordForge.next(weapon());
        if (next == null) return finish(Status.NO_UPGRADE);
        var blocked = stationStatus(SwordForge.station(next));
        if (blocked != Status.READY) return finish(blocked);
        if (!reachedRealm(player, next.realm())) return finish(Status.NEED_REALM);
        var upgraded = SwordForge.upgrade(weapon());
        if (!pay(player, SwordForge.upgradeCosts(next))) return finish(Status.MISSING);
        result.setItem(WEAPON_SLOT, ItemStack.EMPTY);
        result.setItem(0, upgraded);
        return finish(Status.COMPLETE);
    }

    /** 祭炼一次只加一层，剑留在原处，方便接着炼。 */
    private boolean refineSword(ServerPlayer player, Line line) {
        if (!SwordForge.canRefine(weapon(), line)) return finish(Status.NO_UPGRADE);
        var blocked = stationStatus(Tier.NONE);
        if (blocked != Status.READY) return finish(blocked);
        var tier = SwordTier.of(weapon());
        var refined = SwordForge.refine(weapon(), line);
        var prime = SwordRefinement.prime(tier, line);
        if (!pay(player, SwordRefinement.costs(tier, line)) && (prime == null || !pay(player, prime)))
            return finish(Status.MISSING);
        result.setItem(WEAPON_SLOT, refined);
        player.level().playSound(null, station.getBlockPos(), net.minecraft.sounds.SoundEvents.ANVIL_USE,
                net.minecraft.sounds.SoundSource.BLOCKS, .5F, 1.2F);
        return finish(Status.READY);
    }

    public int remaining() { return remaining.get(); }

    private Status checkGrade(ServerPlayer player, boolean complete) {
        if (!output().isEmpty()) return Status.TAKE_RESULT;
        var grade = MaterialGrades.current(weapon());
        if (grade == null || grade.next() == null || weapon().getCount() != 1) return Status.NO_UPGRADE;
        var recipe = IngotRecipes.metal(grade.metal());
        var blocked = stationStatus(recipe.minimumTier());
        if (blocked != Status.READY) return blocked;
        if (!reachedRealm(player, recipe)) return Status.NEED_REALM;
        var costs = new java.util.LinkedHashMap<String, Integer>();
        costs.put(grade.next().component(), MaterialGrades.piece(weapon()).cost());
        int credit = Math.max(0, station.getPersistentData().getInt(ENERGY));
        int required = grade.watts() * MaterialGrades.seconds();
        int perStone = com.example.yuanxian.industry.IndustryRules.config().energyPerStone();
        int stones = Math.max(0, Math.ceilDiv(required - credit, perStone));
        if (stones > 0) costs.put("#c:spirit_stones/low_grade", stones);
        var source = SpiritStoneSources.open(player);
        var paid = ForgingCosts.plan(source.copies(), costs);
        if (paid.isEmpty()) return Status.MISSING;
        if (!complete) return Status.READY;
        var upgraded = MaterialGrades.advance(weapon());
        if (!source.commit(paid.get())) return Status.MISSING;
        station.getPersistentData().putInt(ENERGY, credit + stones * perStone - required);
        station.setChanged();
        result.setItem(WEAPON_SLOT, ItemStack.EMPTY);
        result.setItem(0, upgraded);
        return Status.COMPLETE;
    }

    private boolean beginRegrade(ServerPlayer player) {
        var state = checkGrade(player, false);
        if (state != Status.READY) return finish(state);
        working = weapon().copy();
        finishAt = player.level().getGameTime() + MaterialGrades.seconds() * 20L;
        return finish(Status.READY);
    }

    @Override public void broadcastChanges() {
        if (!working.isEmpty() && inventory.player instanceof ServerPlayer player) {
            long left = finishAt - player.level().getGameTime();
            if (!stillValid(player) || !ItemStack.matches(working, weapon())) {
                working = ItemStack.EMPTY;
            } else if (left <= 0) {
                working = ItemStack.EMPTY;
                status.set(checkGrade(player, true).ordinal());
            }
            remaining.set(working.isEmpty() ? 0 : (int) Math.ceilDiv(left, 20));
        }
        super.broadcastChanges();
    }

    private boolean upgrade(ServerPlayer player, int action) {
        if (!output().isEmpty()) return finish(Status.TAKE_RESULT);
        if (!WeaponUpgrade.supported(weapon())) return finish(Status.NO_UPGRADE);
        var offer = WeaponUpgrade.offer(weapon(), action);
        if (offer == null) return finish(Status.NO_UPGRADE);
        var blocked = stationStatus(offer.metal().minimumTier());
        if (blocked != Status.READY) return finish(blocked);
        if (!reachedRealm(player, offer.metal())) return finish(Status.NEED_REALM);
        if (action == WeaponUpgrade.RECAST && WeaponUpgrade.lifetimeExperience(weapon()) < WeaponUpgrade.requiredExperience())
            return finish(Status.NEED_EXPERIENCE);
        var upgraded = WeaponUpgrade.apply(weapon(), action);
        if (!pay(player, java.util.Map.of(offer.metal().output().toString(), offer.count()))) return finish(Status.MISSING);
        result.setItem(WEAPON_SLOT, ItemStack.EMPTY);
        result.setItem(0, upgraded);
        return finish(Status.COMPLETE);
    }

    private Status stationStatus(Tier required) {
        if (station instanceof ForgingArrayBlockEntity array) {
            var check = array.freshCheck();
            if (!check.formed()) return Status.NEED_ARRAY;
            if (!check.tier().atLeast(required)) return Status.NEED_TIER;
            if (array.locked()) return Status.BUSY;
        } else if (station instanceof PreparationBlockEntity ding) {
            if (required != Tier.NONE) return Status.NEED_TIER;
            if (ding.active()) return Status.BUSY;
        } else {
            return Status.NEED_ARRAY;
        }
        return Status.READY;
    }

    private static boolean pay(ServerPlayer player, java.util.Map<String, Integer> costs) {
        var source = SpiritStoneSources.open(player);
        return ForgingCosts.plan(source.copies(), costs).filter(source::commit).isPresent();
    }

    public static boolean reachedRealm(ServerPlayer player, IngotRecipes.Recipe recipe) {
        return recipe.realm().map(required -> reachedRealm(player, required)).orElse(true);
    }

    private static boolean reachedRealm(ServerPlayer player, ResourceLocation required) {
        var realms = player.registryAccess().registry(ModCultivationRegistries.REALMS).orElse(null);
        if (realms == null) return false;
        var profile = CultivationService.getProfile(player);
        var current = realms.get(profile.realmId());
        var minimum = realms.get(required);
        return current != null && minimum != null && current.containsStage(profile.stageId())
                && (profile.realmId().equals(required) || current.sortOrder() > minimum.sortOrder());
    }

    private boolean finish(Status state) {
        status.set(state.ordinal());
        broadcastChanges();
        return true;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (!player.level().isClientSide()) clearContainer(player, result);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (!stillValid(player) || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        var slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var original = stack.copy();
        boolean moved;
        if (index < PLAYER_START) moved = moveItemStackTo(stack, PLAYER_START, slots.size(), true);
        else if (upgrades() && weapon().isEmpty() && upgradeable(stack))
            moved = moveItemStackTo(stack, WEAPON_SLOT, WEAPON_SLOT + 1, false);
        else if (index < PLAYER_START + 27) moved = moveItemStackTo(stack, PLAYER_START + 27, slots.size(), false);
        else moved = moveItemStackTo(stack, PLAYER_START, PLAYER_START + 27, false);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return original;
    }
}
