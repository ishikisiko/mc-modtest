package com.example.yuanxian.forging;

import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.CultivationService;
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

    private enum Status { READY, COMPLETE, TAKE_RESULT, NEED_REALM, NEED_ARRAY, BUSY, MISSING, NEED_TIER }

    private final Inventory inventory;
    private final BlockEntity station;
    private final SimpleContainer result = new SimpleContainer(1);
    private final DataSlot status = DataSlot.standalone();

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
        for (int i = 0; i < 27; i++) {
            addSlot(new Slot(inventory, i + 9, INVENTORY_X + i % 9 * 18, INVENTORY_Y + i / 9 * 18));
        }
        for (int i = 0; i < 9; i++) {
            addSlot(new Slot(inventory, i, INVENTORY_X + i * 18, INVENTORY_Y + 58));
        }
        addDataSlot(status);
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
    public int status() { return status.get(); }

    @Override
    public boolean stillValid(Player player) {
        return player == inventory.player && (station == null || usable(station, player));
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        if (!(player instanceof ServerPlayer server) || station == null || player.containerMenu != this
                || !stillValid(player)) return false;
        var recipes = IngotRecipes.all();
        if (button < 0 || button >= recipes.size()) return false;
        if (!output().isEmpty()) return finish(Status.TAKE_RESULT);
        var recipe = recipes.get(button);
        if (station instanceof ForgingArrayBlockEntity array) {
            var check = array.freshCheck();
            if (!check.formed()) return finish(Status.NEED_ARRAY);
            if (!check.tier().atLeast(recipe.minimumTier())) return finish(Status.NEED_TIER);
            if (array.locked()) return finish(Status.BUSY);
        } else if (station instanceof PreparationBlockEntity ding) {
            if (recipe.minimumTier() != Tier.NONE) return finish(Status.NEED_TIER);
            if (ding.active()) return finish(Status.BUSY);
        } else {
            return false;
        }
        if (!reachedRealm(server, recipe)) return finish(Status.NEED_REALM);
        var forged = recipe.result();
        var source = SpiritStoneSources.open(player);
        var payment = ForgingCosts.plan(source.copies(), recipe.costs());
        if (payment.isEmpty() || !source.commit(payment.get())) return finish(Status.MISSING);
        result.setItem(0, forged);
        return finish(Status.COMPLETE);
    }

    private static boolean reachedRealm(ServerPlayer player, IngotRecipes.Recipe recipe) {
        ResourceLocation required = recipe.realm().orElse(null);
        if (required == null) return true;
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
        boolean moved = index == 0 ? moveItemStackTo(stack, 1, slots.size(), true)
                : index <= 27 ? moveItemStackTo(stack, 28, slots.size(), false)
                : moveItemStackTo(stack, 1, 28, false);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return original;
    }
}
