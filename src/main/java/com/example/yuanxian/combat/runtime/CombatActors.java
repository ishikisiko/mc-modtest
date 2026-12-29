package com.example.yuanxian.combat.runtime;

import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.sim.runtime.WorldSimRuntime;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

/** Body/source adapter and shared damage permission. AI choices never override this policy. */
public final class CombatActors {
    private CombatActors() {}

    public static DamageSource source(LivingEntity actor) {
        return actor instanceof Player player ? actor.damageSources().playerAttack(player)
                : actor.damageSources().mobAttack(actor);
    }

    public static boolean mayHarm(LivingEntity actor, Entity target) {
        if (com.example.yuanxian.cultivation.fate.PhoenixRuntime.active(actor)) return false;
        if (actor == target || actor.level() != target.level() || !actor.isAlive() || !target.isAlive()
                || target.isSpectator()) return false;
        if (target instanceof Player player && player.isCreative()) return false;
        Boolean tournament = com.example.yuanxian.sim.runtime.player.SectTournamentRuntime.combatPermission(actor, target);
        if (tournament != null) return tournament;
        if (allied(actor, target)) return false;
        if (actor instanceof Player player && target instanceof Player other && !player.canHarmPlayer(other)) return false;
        Boolean arranged = com.example.yuanxian.item.TestUnitRuntime.relation(actor, target);
        return arranged != null ? arranged : !truce(actor, target);
    }

    /** 玩家与普通修士、普通修士彼此默认互不伤害。玩家在交谈里选了「动手」的那一位除外。 */
    private static boolean truce(LivingEntity actor, Entity target) {
        NpcEntity first = civil(actor), second = civil(target);
        if (first != null && second != null) return true;
        if (first != null) return target instanceof Player player && !first.quarrelsWith(player);
        return second != null && actor instanceof Player player && !second.quarrelsWith(player);
    }

    /** 邪修和劫匪属于 Enemy，不在休战之列。 */
    private static NpcEntity civil(Entity entity) {
        return entity instanceof NpcEntity npc && !(npc instanceof Enemy) ? npc : null;
    }

    public static boolean allied(LivingEntity actor, Entity target) {
        if (actor == target || actor.isAlliedTo(target) || target.isAlliedTo(actor)
                || com.example.yuanxian.tide.BeastTideRuntime.allied(actor, target)
                || com.example.yuanxian.wilderness.dungeon.DungeonRuntime.allied(actor, target)) return true;
        var sim = WorldSimRuntime.sim().orElse(null);
        if (sim == null) return false;
        int sourceSect = sect(actor, sim);
        return sourceSect >= 0 && sourceSect == sect(target, sim);
    }

    public static boolean sameSect(LivingEntity actor, Entity target) {
        var sim = WorldSimRuntime.sim().orElse(null);
        int own = sim == null ? -1 : sect(actor, sim);
        return own >= 0 && own == sect(target, sim);
    }

    private static int sect(Entity entity, com.example.yuanxian.sim.WorldSim sim) {
        if (entity instanceof NpcEntity npc && npc.isLedgerAvatar())
            return sim.person(npc.ledgerPersonId()).map(p -> p.sectId()).orElse(-1);
        if (entity instanceof ServerPlayer player)
            return sim.actor(com.example.yuanxian.sim.social.ActorRef.player(player.getUUID().toString()))
                    .map(a -> a.sectId()).orElse(-1);
        return -1;
    }
}
