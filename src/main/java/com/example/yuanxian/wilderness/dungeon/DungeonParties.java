package com.example.yuanxian.wilderness.dungeon;

import com.example.yuanxian.command.ModCommands;
import com.example.yuanxian.wilderness.dungeon.DungeonLayout.Site;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Parties last for one expedition. Only actual, earned room credits are permanent. */
final class DungeonParties {
    private record Invite(UUID leader, String site, long expires) {}
    private static final class Party {
        final String site;
        final UUID leader;
        final Set<UUID> members = new HashSet<>();
        final Set<UUID> active = new HashSet<>();
        final Map<UUID,Set<String>> pending = new HashMap<>();
        long lastPresent;

        Party(UUID leader, String site, long now) {
            this.leader = leader;
            this.site = site;
            members.add(leader);
            lastPresent = now;
        }
    }
    private final Map<UUID,Invite> invitations = new HashMap<>();
    private final Map<UUID,Party> parties = new HashMap<>();

    boolean allied(UUID first, UUID second, String site) {
        var party = parties.get(first);
        return party != null && party.site.equals(site) && party.members.contains(second);
    }

    static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(ModCommands.root().then(Commands.literal("dungeon")
                .executes(c -> DungeonRuntime.status(c.getSource().getPlayerOrException()))
                .then(Commands.literal("invite").then(Commands.argument("player", EntityArgument.player()).executes(c -> {
                    var player = c.getSource().getPlayerOrException();
                    parties(player).invite(player,EntityArgument.getPlayer(c,"player"));
                    return 1;
                })))
                .then(Commands.literal("accept").executes(c -> {
                    var player = c.getSource().getPlayerOrException();
                    parties(player).accept(player);
                    return 1;
                }))
                .then(Commands.literal("leave").executes(c -> {
                    var player = c.getSource().getPlayerOrException();
                    parties(player).leave(player);
                    return 1;
                }))));
    }

    private static DungeonParties parties(ServerPlayer player) {
        return DungeonData.get(player.serverLevel().getServer().overworld()).parties;
    }

    private static boolean together(ServerPlayer player, ServerPlayer other, Site site) {
        if (other == null || player == other || player.level() != other.level() || site == null
                || !DungeonRuntime.playing(player) || !DungeonRuntime.playing(other)
                || DungeonRuntime.site(other) != site) return false;
        double range = DungeonRuntime.layout(player.serverLevel()).rules().combat().inviteRange();
        return player.distanceToSqr(other) <= range * range;
    }

    private void invite(ServerPlayer player, ServerPlayer other) {
        var site = DungeonRuntime.site(player);
        if (!together(player,other,site)) {
            player.sendSystemMessage(Component.literal("请在同一座古迹内邀请附近的生存或冒险玩家。"));
            return;
        }
        var rules = DungeonRuntime.layout(player.serverLevel()).rules().combat();
        Party party = parties.get(player.getUUID());
        if (parties.containsKey(other.getUUID()) || party != null && (!party.leader.equals(player.getUUID())
                || !site.id().equals(party.site) || party.members.size() >= rules.partyLimit())) {
            player.sendSystemMessage(Component.literal("请检查对方是否已入队，以及本队是否还有空位。只有队长可以邀请。"));
            return;
        }
        invitations.put(other.getUUID(),new Invite(player.getUUID(),site.id(),player.level().getGameTime()+rules.inviteTicks()));
        other.sendSystemMessage(Component.literal(player.getGameProfile().getName()+" 邀你一起探索"+site.form().title()+"。")
                .append(Component.literal("[加入]").withStyle(style -> style.withColor(0x83C9AE)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,"/yuanxian dungeon accept")))));
        player.sendSystemMessage(Component.literal("已邀请 "+other.getGameProfile().getName()+"。"));
    }

    private void accept(ServerPlayer player) {
        UUID id = player.getUUID();
        var invite = invitations.remove(id);
        var level = player.serverLevel();
        var owner = invite == null ? null : level.getServer().getPlayerList().getPlayer(invite.leader());
        var site = DungeonRuntime.site(player);
        if (!together(player,owner,site)
                || !site.id().equals(invite.site()) || invite.expires() <= level.getGameTime() || parties.containsKey(id)) {
            player.sendSystemMessage(Component.literal("邀请已失效，请在发起人附近重新邀请。"));
            return;
        }
        Party party = parties.computeIfAbsent(invite.leader(),uid -> new Party(uid,site.id(),level.getGameTime()));
        if (!party.leader.equals(invite.leader()) || !site.id().equals(party.site)
                || party.members.size() >= DungeonRuntime.layout(level).rules().combat().partyLimit()) {
            player.sendSystemMessage(Component.literal("原队伍已变更或人数已满。"));
            return;
        }
        party.members.add(id);
        parties.put(id,party);
        inform(level,party,player.getGameProfile().getName()+" 已加入同行。每人至少参加一场，首领战要亲自参加。");
    }

    private void leave(ServerPlayer player) {
        UUID id = player.getUUID();
        invitations.remove(id);
        invitations.values().removeIf(invite -> invite.leader().equals(id));
        var party = parties.remove(id);
        if (party == null) {
            player.sendSystemMessage(Component.literal("你目前没有同行队伍。"));
            return;
        }
        party.members.remove(id);
        party.active.remove(id);
        party.pending.remove(id);
        player.sendSystemMessage(Component.literal("已退出同行。"));
        if (party.leader.equals(id) || party.members.size() == 1) disband(player.serverLevel(),party);
        else inform(player.serverLevel(),party,player.getGameProfile().getName()+" 已退出同行。");
    }

    private void disband(ServerLevel level, Party party) {
        party.members.forEach(id -> parties.remove(id,party));
        inform(level,party,"同行已结束，已经取得的战果保留。");
    }

    private static void inform(ServerLevel level, Party party, String message) {
        for (UUID id : party.members) {
            var p = level.getServer().getPlayerList().getPlayer(id);
            if (p != null) p.sendSystemMessage(Component.literal(message));
        }
    }

    void tick(ServerLevel level, DungeonLayout layout) {
        long now = level.getGameTime();
        invitations.values().removeIf(invite -> now >= invite.expires());
        for (Party party : new HashSet<>(parties.values())) {
            if (level.players().stream().anyMatch(p -> party.members.contains(p.getUUID()) && present(p,party.site)))
                party.lastPresent = now;
            else if (now-party.lastPresent >= layout.rules().combat().partyTimeout()) disband(level,party);
        }
    }

    private static boolean present(ServerPlayer player, String siteId) {
        Site site = DungeonRuntime.site(player);
        return DungeonRuntime.playing(player) && site != null && siteId.equals(site.id());
    }

    void credit(ServerLevel level, Site site, DungeonProgress progress, DungeonProgress.Fight fight) {
        for (UUID id : fight.participants) {
            Party party = parties.get(id);
            if (party == null || !party.site.equals(site.id())) continue;
            party.active.add(id);
            var pending = party.pending.remove(id);
            if (pending != null) progress.visitor(id).victories.addAll(pending);
            if (fight.room.equals("boss")) continue;
            for (ServerPlayer player : level.players()) {
                UUID member = player.getUUID();
                if (id.equals(member) || !party.members.contains(member) || !present(player,site.id())) continue;
                if (party.active.contains(member)) progress.visitor(member).victories.add(fight.room);
                else party.pending.computeIfAbsent(member,ignored -> new HashSet<>()).add(fight.room);
            }
        }
    }
}
