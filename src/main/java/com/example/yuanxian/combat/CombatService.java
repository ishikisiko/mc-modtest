package com.example.yuanxian.combat;

import com.example.yuanxian.combat.network.CombatModeSnapshotPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Objects;
import java.util.UUID;

public final class CombatService {
    private CombatService() {
    }

    public static CombatPreference getPreference(ServerPlayer player) {
        Objects.requireNonNull(player, "player");
        return player.getData(CombatAttachments.PREFERENCE.get());
    }

    public static CombatMode getMode(ServerPlayer player) {
        return getPreference(player).combatMode();
    }

    public static void syncToClient(ServerPlayer player) {
        com.example.yuanxian.combat.runtime.SkillBindingService.sync(player);
        PacketDistributor.sendToPlayer(player, new CombatModeSnapshotPayload(getMode(player), 0));
    }

    public static void onPlayerRemoved(UUID playerId) {
        com.example.yuanxian.combat.runtime.CombatTargetLock.forget(playerId);
        com.example.yuanxian.combat.runtime.SkillBindingService.forget(playerId);
    }

    public static void clearRuntime() {
        com.example.yuanxian.combat.runtime.SkillBindingService.clear();
    }
}
