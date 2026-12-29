package com.example.yuanxian.wilderness.habitat;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.server.level.ServerLevel;
import java.util.EnumSet;

/** 巡猎、留守与有实际去向的撤退；战斗招式仍由原实体执行。 */
final class HabitatGoal extends Goal {
    private final Mob mob;
    private long nextMove;
    HabitatGoal(Mob mob){this.mob=mob;setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
    @Override public boolean canUse(){
        var context=HabitatRuntime.member(mob);if(context==null)return false;
        double distance=Math.hypot(mob.getX()-context.site().x(),mob.getZ()-context.site().z());
        return mob.getTarget()==null || retreating(context, distance);
    }
    @Override public boolean canContinueToUse(){return canUse();}
    @Override public void tick(){
        var c=HabitatRuntime.member(mob);if(c==null)return;
        long now=mob.level().getGameTime();
        double distance=Math.hypot(mob.getX()-c.site().x(),mob.getZ()-c.site().z());
        boolean retreat = retreating(c, distance);
        if (retreat) {
            if (mob instanceof com.example.yuanxian.entity.npc.NpcEntity npc && npc.getTarget()!=null)
                com.example.yuanxian.entity.npc.NpcCombatRuntime.disengage(npc);
            else {
                if (mob instanceof com.example.yuanxian.entity.beast.BeastEntity beast && beast.isMoveRunning())
                    beast.stopForScript();
                mob.setTarget(null);
            }
        }
        if(now<nextMove)return;nextMove=now+c.rules().integer("navigation_interval_ticks");
        boolean guard = c.guard() || (c.kind().nightHunt() && !mob.level().isNight());
        int radius=retreat||guard?c.rules().integer("guard_radius"):c.rules().integer("patrol_radius");
        double angle=(now/(double)c.rules().integer("route_step_ticks")+Math.floorMod(mob.getUUID().hashCode(),4))*Math.PI/2;
        int x=c.site().x()+(int)Math.round(Math.cos(angle)*radius),z=c.site().z()+(int)Math.round(Math.sin(angle)*radius);
        var destination=HabitatRuntime.ground((ServerLevel)mob.level(),x,z,mob);
        if(destination!=null)mob.getNavigation().moveTo(destination.getX()+.5,destination.getY(),destination.getZ()+.5,c.rules().number("navigation_speed"));
    }
    private boolean retreating(HabitatRuntime.Context context, double distance) {
        double fraction = context.rules().number(context.leader() ? "leader_retreat_fraction" : "retreat_health_fraction");
        // 伤重时退回据点，到了据点就守着还手。
        return mob.getHealth() < mob.getMaxHealth()*fraction && distance > context.rules().integer("site_radius") || distance > context.rules().integer("pursuit_radius");
    }
    @Override public void stop(){mob.getNavigation().stop();}
}
