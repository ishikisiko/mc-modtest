package com.example.yuanxian.story.craft;

import static com.example.yuanxian.story.craft.CraftHint.Step.*;

import com.example.yuanxian.alchemy.AlchemyKnowledge;
import com.example.yuanxian.block.entity.AlchemyFurnaceBlockEntity;
import com.example.yuanxian.block.entity.ForgingAnvilBlockEntity;
import com.example.yuanxian.block.entity.QuenchingTroughBlockEntity;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.fate.FateService;
import com.example.yuanxian.forging.AssemblyBlockEntity;
import com.example.yuanxian.forging.ForgeHeat;
import com.example.yuanxian.forging.FoundryBlockEntity;
import com.example.yuanxian.forging.FoundryMaterialItem;
import com.example.yuanxian.forging.FoundryRules;
import com.example.yuanxian.forging.HeatingKilnBlockEntity;
import com.example.yuanxian.forging.PreparationBlockEntity;
import com.example.yuanxian.forging.Workpiece;
import com.example.yuanxian.forging.WorkshopItems;
import com.example.yuanxian.forging.WorkshopRules;
import com.example.yuanxian.forging.array.ForgingArrayBlockEntity;
import com.example.yuanxian.item.ModDataComponents;
import com.example.yuanxian.item.ModItems;
import com.example.yuanxian.talisman.TalismanContent;
import com.example.yuanxian.talisman.TalismanDeskBlockEntity;
import com.example.yuanxian.talisman.TalismanForm;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/** A read-only view of what a player can do now. No parallel tutorial stages or timers. */
public final class CraftGuidance {
    private final ServerPlayer player;
    private final List<BlockEntity> nearby = new ArrayList<>();

    private CraftGuidance(ServerPlayer player) {
        this.player = player;
        var source = player.serverLevel().getChunkSource();
        var pos = player.blockPosition();
        // Only consider the immediate workshop. Never request a chunk or load its dormant entities.
        int range = 8;
        for (int x = (pos.getX() - range) >> 4; x <= (pos.getX() + range) >> 4; x++) {
            for (int z = (pos.getZ() - range) >> 4; z <= (pos.getZ() + range) >> 4; z++) {
                var chunk = source.getChunkNow(x, z);
                if (chunk == null) continue;
                for (var block : chunk.getBlockEntities().values()) {
                    if (block.isRemoved() || player.distanceToSqr(block.getBlockPos().getCenter()) > range * range) continue;
                    if (block instanceof AlchemyFurnaceBlockEntity || block instanceof TalismanDeskBlockEntity
                            || block instanceof FoundryBlockEntity || block instanceof ForgingAnvilBlockEntity
                            || block instanceof ForgingArrayBlockEntity) nearby.add(block);
                }
            }
        }
        nearby.sort(Comparator.comparingDouble(b -> player.distanceToSqr(b.getBlockPos().getCenter())));
    }

    static CraftHint next(ServerPlayer player, FirstCraft task) {
        if (task == null) return CraftHint.NONE;
        if (task != FirstCraft.PICKAXE) {
            if (!CultivationService.getProfile(player).awakened()) return cue(AWAKEN);
            if (!FateService.state(player).confirmed()) return cue(CONFIRM_FATE);
        }
        var guide = new CraftGuidance(player);
        return switch (task) {
            case PICKAXE -> guide.forge();
            case PILL -> guide.pill();
            case TALISMAN -> guide.talisman();
        };
    }

    private static CraftHint cue(CraftHint.Step step) { return new CraftHint(step, null); }
    private static CraftHint at(CraftHint.Step step, BlockEntity block) {
        return block == null ? cue(step) : new CraftHint(step, block.getBlockPos());
    }

    private <T extends BlockEntity> T closest(Class<T> type, Predicate<T> available) {
        for (var block : nearby)
            if (type.isInstance(block) && available.test(type.cast(block))) return type.cast(block);
        return null;
    }

    private boolean has(Item item) {
        return player.getInventory().items.stream().anyMatch(s -> s.is(item))
                || player.getOffhandItem().is(item) || player.containerMenu.getCarried().is(item);
    }

    private CraftHint pill() {
        var result = closest(AlchemyFurnaceBlockEntity.class, f ->
                FirstCraftOutput.owns(f, player.getUUID()) && !f.outputEmpty());
        if (result != null) return at(TAKE_PILL, result);
        if (closest(AlchemyFurnaceBlockEntity.class, f -> f.brewingFor(player, FirstCraft.FORMULA)) != null)
            return CraftHint.NONE;
        if (!AlchemyKnowledge.knows(player, FirstCraft.FORMULA))
            return cue(has(ModItems.FORMULA_HUILING.get()) ? LEARN : FORMULA);
        return at(FURNACE, closest(AlchemyFurnaceBlockEntity.class, f -> !f.active()));
    }

    private CraftHint talisman() {
        var result = closest(TalismanDeskBlockEntity.class, d ->
                FirstCraftOutput.owns(d, player.getUUID()) && FirstCraft.TALISMAN.matches(d.getItem(2)));
        if (result != null) return at(TAKE_SHEET, result);
        var draft = closest(TalismanDeskBlockEntity.class, d ->
                d.hasDraft(player.getUUID()) && d.data.get(0) == TalismanForm.SNARE.ordinal());
        if (draft != null) return at(RESUME, draft);
        var desk = closest(TalismanDeskBlockEntity.class, d -> !d.active());
        if (!has(TalismanContent.PAPER.get()) && (desk == null || desk.getItem(0).isEmpty())) return cue(PAPER);
        if (!has(TalismanContent.INK.get()) && (desk == null || desk.getItem(1).isEmpty())) return cue(INK);
        return at(DESK, desk);
    }

    public static Workpiece pickaxe(ItemStack stack) {
        if (!WorkshopItems.valid(stack)) return null;
        var piece = stack.get(ModDataComponents.WORKPIECE.get());
        return FirstCraft.PICKAXE.id.equals(piece.recipe()) ? piece : null;
    }

    private CraftHint forge() {
        for (var block : nearby) {
            if (block instanceof FoundryBlockEntity station && FirstCraft.PICKAXE.matches(station.getItem(2))
                    && FirstCraftOutput.owns(station, player.getUUID())) return at(TAKE_PICKAXE, station);
            if (block instanceof ForgingArrayBlockEntity array && FirstCraft.PICKAXE.matches(array.getItem(1))
                    && FirstCraftOutput.owns(array, player.getUUID())) return at(TAKE_PICKAXE, array);
        }
        var held = player.getMainHandItem();
        if (pickaxe(held) != null) return carried(held);
        for (var block : nearby) {
            if (block instanceof ForgingAnvilBlockEntity anvil && pickaxe(anvil.input()) != null) return onAnvil(anvil);
            if (!(block instanceof FoundryBlockEntity station) || pickaxe(station.getItem(0)) == null) continue;
            if (station.active()) return CraftHint.NONE;
            if (station instanceof HeatingKilnBlockEntity kiln) return inKiln(kiln);
            if (station instanceof AssemblyBlockEntity table) return assembly(table);
            return at(TAKE_BLANK, station);
        }
        for (var stack : player.getInventory().items) if (pickaxe(stack) != null) return carried(stack);
        return at(DING, closest(PreparationBlockEntity.class, d -> !d.active()));
    }

    private CraftHint carried(ItemStack stack) {
        var piece = pickaxe(stack);
        if (piece.stage() == 4) return assembly(closest(AssemblyBlockEntity.class, a -> !a.active()));
        if (piece.stage() == 2 || piece.stage() < 2 && ForgeHeat.get(stack, player.level().getGameTime()) < requiredHeat(piece))
            return at(KILN, closest(HeatingKilnBlockEntity.class, k -> k.getItem(0).isEmpty()));
        return at(PLACE, closest(ForgingAnvilBlockEntity.class, CraftGuidance::freeAnvil));
    }

    private CraftHint assembly(AssemblyBlockEntity table) {
        if ((table == null || table.getItem(1).isEmpty()) && player.getInventory().items.stream()
                .noneMatch(s -> s.getItem() instanceof FoundryMaterialItem handle && !handle.flame()))
            return cue(HANDLE);
        return at(ASSEMBLE, table);
    }

    private static boolean freeAnvil(ForgingAnvilBlockEntity anvil) {
        return anvil.available() && anvil.input().isEmpty() && anvil.output().isEmpty();
    }

    private static <T extends BlockEntity> T adjacent(BlockEntity station, Class<T> type, Predicate<T> accepts) {
        var level = station.getLevel();
        for (var direction : Direction.Plane.HORIZONTAL) {
            var pos = station.getBlockPos().relative(direction);
            if (!level.hasChunkAt(pos)) continue;
            var adjacent = level.getBlockEntity(pos);
            if (type.isInstance(adjacent) && accepts.test(type.cast(adjacent))) return type.cast(adjacent);
        }
        return null;
    }

    private static CraftHint inKiln(HeatingKilnBlockEntity kiln) {
        var piece = pickaxe(kiln.getItem(0));
        if (piece.stage() == 4) return at(LIFT, kiln);
        boolean burning = kiln.fuel() > 0 || HeatingKilnBlockEntity.isFuel(kiln.getItem(1));
        if (piece.stage() == 2) return at(burning ? TEMPERING : FUEL, kiln);
        var heat = FoundryRules.get().heat();
        if (burning && kiln.heat() < heat.ideal()) return at(HEATING, kiln);
        if (kiln.heat() < heat.minimum()) return at(piece.stage() == 3 ? LIFT : FUEL, kiln);
        var anvil = adjacent(kiln, ForgingAnvilBlockEntity.class, CraftGuidance::freeAnvil);
        if (anvil == null) return at(LIFT, kiln);
        return at(piece.stage() == 3 ? MOVE_BACK : TRANSFER, anvil);
    }

    /** The shaped model appears halfway through forming. Only full points allow quenching. */
    public static boolean needsStrikes(Workpiece piece) {
        return piece.stage() < 2 && piece.points() < WorkshopRules.get().formingPoints(piece.recipe());
    }

    public static int requiredHeat(Workpiece piece) {
        return needsStrikes(piece) ? FoundryRules.get().heat().minimum() : 1;
    }

    private static CraftHint onAnvil(ForgingAnvilBlockEntity anvil) {
        var piece = pickaxe(anvil.input());
        if (piece.stage() == 4) return at(REMOVE, anvil);
        if (piece.stage() == 3) return at(WORKSHOP, anvil);
        if (piece.stage() == 2 || anvil.heat() < requiredHeat(piece)) {
            var kiln = adjacent(anvil, HeatingKilnBlockEntity.class, k -> k.getItem(0).isEmpty());
            if (kiln == null) return at(REMOVE, anvil);
            return at(piece.stage() == 2 ? TEMPER : REHEAT, kiln);
        }
        if (needsStrikes(piece)) return at(STRIKE, anvil);
        var filled = adjacent(anvil, QuenchingTroughBlockEntity.class, t -> t.filled() && t.available());
        if (filled != null) return at(WORKSHOP, anvil);
        var empty = adjacent(anvil, QuenchingTroughBlockEntity.class, t -> !t.filled());
        return empty == null ? at(TROUGH, anvil) : at(FILL, empty);
    }
}
