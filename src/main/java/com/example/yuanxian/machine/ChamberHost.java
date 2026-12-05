package com.example.yuanxian.machine;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

public interface ChamberHost extends MenuProvider {
    int CHAMBER_BUTTON = 20000;
    record Seat(BlockPos pos, Direction face, Direction second) {
        public Seat(BlockPos pos, Direction face) { this(pos, face, null); }

        public boolean faces(Direction direction) {
            return direction == face || second != null && direction == second;
        }
    }

    List<Seat> chamberSeats(boolean validate);
    IItemHandler chamberItems(ChamberEntity.Mode mode, int route);
    default int chamberRoutes() { return 0; }

    default List<ChamberEntity> spiritChambers() {
        if (!(this instanceof BlockEntity root) || root.getLevel() == null) return List.of();
        var level = root.getLevel();
        var result = new ArrayList<ChamberEntity>();
        for (var seat : chamberSeats(false)) {
            if (level.hasChunkAt(seat.pos()) && level.getBlockEntity(seat.pos()) instanceof ChamberEntity chamber
                    && chamber.mode() == ChamberEntity.Mode.SPIRIT && seat.faces(chamber.outward())
                    && chamber.owner() == this) result.add(chamber);
        }
        return result;
    }

    /** Returns the exact stacks removed. An incomplete payment moves nothing. */
    default List<ItemStack> payChambers(int grade, int count) {
        record Debit(ChamberEntity source, int count) {}
        var debits = new ArrayList<Debit>();
        int remaining = count;
        for (var chamber : spiritChambers()) {
            int amount = chamber.takeStone(grade, remaining, true).getCount();
            if (amount != 0) debits.add(new Debit(chamber, amount));
            remaining -= amount;
            if (remaining == 0) break;
        }
        if (remaining != 0) return List.of();
        return debits.stream().map(debit -> debit.source().takeStone(grade, debit.count(), false)).toList();
    }

    default boolean openChamber(ServerPlayer player, int index) {
        var seats = chamberSeats(true);
        if (index < 0 || index >= seats.size()) return false;
        var pos = seats.get(index).pos();
        if (!player.level().hasChunkAt(pos) || !(player.level().getBlockEntity(pos) instanceof ChamberEntity chamber)
                || chamber.owner() != this) return false;
        chamber.open(player, this);
        return true;
    }
}
