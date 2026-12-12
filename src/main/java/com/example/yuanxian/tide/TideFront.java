package com.example.yuanxian.tide;

import com.example.yuanxian.estate.EstateRuntime;
import com.example.yuanxian.citygate.WinchEntity;
import com.example.yuanxian.housing.HousingRuntime;
import com.example.yuanxian.worldplan.capital.CapitalCity;
import com.example.yuanxian.worldplan.runtime.CapitalGamePlacement;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Front and retreat lane use the city's authored entrance. Damage only touches matching public template cells. */
final class TideFront {
    private TideFront() {}

    static void locate(TideSavedData.Battle battle, CapitalCity city) {
        var plan = TideRules.get().approach().fronts().get(city.regionId());
        if (plan != null) {
            var gate = city.bundle().gates.get(plan.gate());
            if (gate == null) throw new IllegalStateException("蓝图缺少兽潮陆门：" + plan.gate());
            var door = gate.door();
            BlockPos center = new BlockPos(city.x() + door.x(), city.originY() + door.y(), city.z() + door.z());
            battle.gate = center.asLong();
            battle.outward = door.facing();
            battle.assault = new TideAssault(city, gate, plan, center, outward(battle));
            return;
        }
        if (!city.bundle().gates.isEmpty()) throw new IllegalStateException("州城缺少兽潮防线：" + city.cityId());
        var entry = city.bundle().entrance();
        var at = city.entrance();
        BlockPos gate = new BlockPos(at.x(), at.y(), at.z());
        Direction outward = Direction.byName(entry.facing());
        if (outward == null || !outward.getAxis().isHorizontal()) outward = Direction.NORTH;
        double towardCentre = (city.x() + city.bundle().width * .5 - gate.getX()) * outward.getStepX()
                + (city.z() + city.bundle().depth * .5 - gate.getZ()) * outward.getStepZ();
        if (towardCentre > 0) outward = outward.getOpposite();
        battle.gate = gate.asLong();
        battle.outward = outward.getName();
    }

    static boolean bindGate(ServerLevel level, TideSavedData.Battle battle) {
        if (battle.assault == null) return true;
        var at = battle.assault.controller;
        return level.isPositionEntityTicking(at)
                && level.getBlockEntity(at) instanceof WinchEntity winch
                && winch.door().asLong() == battle.gate && winch.front() == outward(battle);
    }

    static Direction outward(TideSavedData.Battle battle) { return Direction.byName(battle.outward); }

    static double outsideDistance(TideSavedData.Battle battle, Vec3 point) {
        var centre = Vec3.atCenterOf(BlockPos.of(battle.gate));
        var direction = outward(battle);
        return (point.x - centre.x) * direction.getStepX() + (point.z - centre.z) * direction.getStepZ();
    }

    static boolean outside(TideSavedData.Battle battle, Vec3 point) {
        return outsideDistance(battle, point) >= .5;
    }

    /** Clamp inward travel at the outer face, including attack lunges and knockback. */
    static Vec3 limitMovement(TideSavedData.Battle battle, Vec3 point, double width, Vec3 travel) {
        Direction direction = outward(battle);
        double inward = -(travel.x * direction.getStepX() + travel.z * direction.getStepZ());
        double room = Math.max(0, outsideDistance(battle, point) - .5 - width * .5);
        if (inward <= room) return travel;
        double rejected = inward - room;
        return travel.add(rejected * direction.getStepX(), 0, rejected * direction.getStepZ());
    }

    static boolean near(TideSavedData.Battle battle, Vec3 at) {
        Vec3 centre = Vec3.atBottomCenterOf(BlockPos.of(battle.gate));
        int radius = TideRules.get().fieldRadius();
        return centre.distanceToSqr(at) <= (double)radius * radius;
    }

    static BlockPos ground(ServerLevel level, BlockPos horizontal, int offset) {
        if (!level.isPositionEntityTicking(horizontal)) return null;
        for (int probe = 0; probe <= offset * 2; probe++) {
            int delta = (probe + 1) / 2;
            BlockPos at = horizontal.above((probe & 1) == 0 ? delta : -delta);
            if (level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP)
                    && level.getFluidState(at).isEmpty() && level.getBlockState(at).getCollisionShape(level, at).isEmpty()
                    && level.getBlockState(at.above()).getCollisionShape(level, at.above()).isEmpty()) return at;
        }
        return null;
    }

    static void damage(ServerLevel level, CapitalCity city, TideSavedData data, BlockPos impact, long day) {
        var battle = data.battle;
        Direction width = outward(battle).getClockWise();
        List<BlockPos> positions = new ArrayList<>();
        for (int side : new int[]{-2, 2, -3, 3, -1, 1}) {
            positions.add(impact.relative(width, side));
            positions.add(impact.relative(width, side).below());
            positions.add(impact.relative(width, side < 0 ? side - 3 : side + 3).above());
        }
        var authored = CapitalGamePlacement.authoredStates(level, city, positions);
        int damaged = 0;
        for (BlockPos pos : positions) {
            if (!level.isPositionEntityTicking(pos) || protectedLand(level, pos)) continue;
            var state = level.getBlockState(pos);
            var replacement = Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
            if (authored.get(pos) != state || state.isAir() || state.hasBlockEntity() || state == replacement
                    || state.is(com.example.yuanxian.citygate.CityGateContent.PASSAGE.get())
                    || !state.getFluidState().isEmpty() || !state.isCollisionShapeFullBlock(level, pos)
                    || data.damage.stream().anyMatch(edit -> edit.getLong("pos") == pos.asLong())) continue;
            var snapshot = new CompoundTag();
            snapshot.putLong("pos", pos.asLong());
            snapshot.putString("city", city.cityId());
            snapshot.putLong("day", day + (long)TideRules.get().repairDays() * (damaged + 1) / 2);
            snapshot.put("state", NbtUtils.writeBlockState(state));
            snapshot.put("after", NbtUtils.writeBlockState(replacement));
            if (!level.setBlock(pos, replacement, Block.UPDATE_ALL)) continue;
            data.damage.add(snapshot);
            data.setDirty();
            if (++damaged == 2) break;
        }
    }

    private static boolean protectedLand(ServerLevel level, BlockPos pos) {
        for (var estate : EstateRuntime.sites(level))
            if (estate.bounds().overlaps(pos.getX() + .5, pos.getZ() + .5, .5)) return true;
        for (var site : HousingRuntime.sites(level)) {
            BlockPos origin = site.origin();
            int x = pos.getX() - origin.getX(), z = pos.getZ() - origin.getZ();
            if (x >= 0 && z >= 0 && x < site.plot().width() && z < site.plot().depth()) return true;
        }
        return false;
    }

    static void repair(ServerLevel level, TideSavedData data, long day) {
        var edits = data.damage.iterator();
        while (edits.hasNext()) {
            CompoundTag edit = edits.next();
            BlockPos pos = BlockPos.of(edit.getLong("pos"));
            if (edit.getLong("day") > day || !level.isPositionEntityTicking(pos)) continue;
            var blocks = level.registryAccess().lookupOrThrow(Registries.BLOCK);
            if (level.getBlockState(pos) == NbtUtils.readBlockState(blocks, edit.getCompound("after"))) {
                var state = NbtUtils.readBlockState(blocks, edit.getCompound("state"));
                level.setBlock(pos, state, Block.UPDATE_ALL);
            }
            edits.remove();
            data.setDirty();
        }
    }
}
