package com.example.yuanxian.tide;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

final class TideReports {
    record Result(UUID event, String city, long muster, boolean won, int wall, int wallMax,
                  long repairUntil, int reputation, List<UUID> rewarded) {
        Result { rewarded = List.copyOf(rewarded); }
    }

    private TideReports() {}

    static BlockPos muster(TideSavedData.Battle battle) {
        return BlockPos.of(battle.gate).relative(TideFront.outward(battle), TideRules.get().approach().musterDistance());
    }

    static int wallMax(TideSavedData.Battle battle) {
        return Math.max(TideRules.get().wallHealth(), Math.max(battle.wall, battle.wallMax));
    }

    static TideViewFrame live(TideSavedData.Battle battle, String city, long day, boolean open) {
        var rules = TideRules.get();
        int remaining = 0;
        for (var enemy : battle.enemies) {
            if (enemy.wave() == battle.wave && battle.results.getOrDefault(enemy.id(), 0) < 2) remaining++;
        }
        return new TideViewFrame(battle.id, battle.started ? TideViewFrame.Phase.BATTLE : TideViewFrame.Phase.WARNING,
                city, muster(battle), battle.trial, open,
                battle.trial ? 0 : (int)Math.max(0, battle.warningEnds - day),
                battle.wave, rules.waves().size(), rules.leaderWave(), remaining,
                battle.wall, wallMax(battle), battle.guards.size(), rules.maxGuards(), 0, 0);
    }

    static TideViewFrame result(Result result, String cityName, long day, int rank, UUID viewer, boolean open) {
        var phase = result.won() ? TideViewFrame.Phase.WON : TideViewFrame.Phase.LOST;
        int reputation = result.rewarded().contains(viewer) ? result.reputation() : 0;
        return new TideViewFrame(result.event(), phase, cityName, BlockPos.of(result.muster()), false, open,
                (int)Math.max(0, result.repairUntil() - day), 0, 0, 0, 0,
                result.wall(), result.wallMax(), 0, 0, rank, reputation);
    }

    static TideViewFrame endFrame(TideSavedData.Battle battle, String city, TideViewFrame.Phase phase) {
        return new TideViewFrame(battle.id, phase, city, muster(battle), battle.trial, false,
                0, 0, 0, 0, 0, battle.wall, wallMax(battle), 0, 0, 0, 0);
    }

    static void send(ServerPlayer player, TideViewFrame frame) {
        PacketDistributor.sendToPlayer(player, frame);
    }
}
