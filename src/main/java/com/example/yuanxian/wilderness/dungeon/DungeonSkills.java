package com.example.yuanxian.wilderness.dungeon;

import com.example.yuanxian.combat.runtime.CombatActors;
import com.example.yuanxian.entity.beast.TombCorpseKingEntity;
import com.example.yuanxian.entity.beast.TombCorpseKingEntity.Charge;
import com.example.yuanxian.entity.npc.RidgeReaverEntity;
import com.example.yuanxian.entity.beast.BeastEntity;
import com.example.yuanxian.entity.tactics.Footwork;
import com.example.yuanxian.entity.tactics.CombatRoute;
import com.example.yuanxian.entity.tactics.MotionCue;
import com.example.yuanxian.entity.tactics.TacticalRules;
import com.example.yuanxian.combat.runtime.CombatReactionService;
import com.example.yuanxian.combat.session.CombatSessionManager;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import com.example.yuanxian.wilderness.dungeon.DungeonLayout.Site;
import com.example.yuanxian.wilderness.dungeon.DungeonProgress.Fight;
import com.example.yuanxian.wilderness.dungeon.DungeonProgress.Slot;
import com.example.yuanxian.wilderness.dungeon.DungeonRules.Combat;
import com.example.yuanxian.wilderness.dungeon.DungeonRules.Rank;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Telegraphs are transient. Restoring an encounter never lands an attack whose warning was missed. */
final class DungeonSkills {
    private enum Move { FAN, LINE, ECHO, DASH, CHARGE, GUARD }
    private static final class Cast {
        final Move move;
        final Vec3 start, direction, target;
        final Set<UUID> hit = new HashSet<>();
        final List<Vec3> path = new java.util.ArrayList<>();
        boolean stopped;
        int age;
        int stagger;
        Cast(Move move, Mob mob, ServerPlayer target) {
            this.move = move;
            this.start = mob.position();
            this.target = target.position();
            this.direction = this.target.subtract(start).multiply(1,0,1).normalize();
        }
    }
    private final Map<UUID,Cast> casts = new HashMap<>();
    private final Map<UUID,Cast> dashes = new HashMap<>();
    private final Map<UUID,Cast> lastRush = new HashMap<>();
    private final Map<UUID,CombatRoute> shifts = new HashMap<>();
    private final Map<UUID,SideWatch> closeSides = new HashMap<>();
    private record SideWatch(UUID target, Vec3 forward, int side, int ticks) {}

    void forget(Fight fight) {
        for (Slot slot : fight.slots) {
            casts.remove(slot.id);
            dashes.remove(slot.id);
            lastRush.remove(slot.id);
            shifts.remove(slot.id);
            closeSides.remove(slot.id);
        }
    }

    void disengage(ServerLevel level, Fight fight) {
        forget(fight);
        for (Slot slot : fight.slots) {
            if (slot.spawned && !slot.dead && level.getEntity(slot.id) instanceof Mob mob && mob.isAlive()) {
                if (mob.getTarget() == null && mob.isNoAi()) Footwork.takeOver(mob);
                if (mob instanceof TombCorpseKingEntity king) king.encounter(Charge.NONE, List.of());
                if (mob.isNoAi()) release(mob);
                if (mob.getTarget() != null) returnHome(level,mob,slot);
            }
        }
    }

    private static void release(Mob mob) {
        if (mob instanceof RidgeReaverEntity reaver) reaver.guard(false,1);
        mob.setNoAi(false);
    }

    void tick(ServerLevel level, Site site, DungeonProgress progress, Fight fight, Combat rules, List<ServerPlayer> players) {
        var room = site.form().room(fight.room);
        for (Slot slot : fight.slots) {
            if (!slot.spawned || slot.dead || !(level.getEntity(slot.id) instanceof Mob mob) || !mob.isAlive()) continue;
            var local = site.local(mob.blockPosition());
            if (!room.contains(local,rules.leash())) {
                casts.remove(slot.id);
                dashes.remove(slot.id);
                lastRush.remove(slot.id);
                shifts.remove(slot.id);
                closeSides.remove(slot.id);
                if (mob instanceof TombCorpseKingEntity king) king.encounter(Charge.NONE, List.of());
                if (mob.isNoAi()) release(mob);
                returnHome(level,mob,slot);
                continue;
            }
            if (mob.getTarget() != null && !players.contains(mob.getTarget())) mob.setTarget(null);
            if (slot.guard.rank() == Rank.REGULAR) continue;
            ServerPlayer target = players.stream().filter(p -> mob.hasLineOfSight(p))
                    .min(Comparator.comparingDouble(p -> mob.distanceToSqr(p))).orElse(null);
            boolean boss = slot.guard.rank() == Rank.BOSS;
            if (CombatReactionService.isFrozen(mob)) continue;
            if (CombatReactionService.isStunned(mob)
                    && (!casts.containsKey(slot.id) || casts.get(slot.id).stagger == 0)) {
                shifts.remove(slot.id);
                closeSides.remove(slot.id);
                if (dashes.remove(slot.id) != null || casts.containsKey(slot.id)) {
                    casts.remove(slot.id);
                    if (mob instanceof TombCorpseKingEntity king) king.encounter(Charge.NONE, List.of());
                }
                if (mob.isNoAi()) release(mob);
                continue;
            }
            if (boss && shiftBeforeCast(site, fight, mob, target, rules)) {
                mob.setNoAi(true);
                continue;
            }
            boolean locked = switch (site.form().id()) {
                case "pagoda" -> pagoda(site,progress,fight,slot,level,mob,target,rules,players,boss);
                case "tomb" -> {
                    if (!boss && !site.hasLamp(fight.room)) yield false;
                    Charge phase = charge(level,fight,mob,target,rules,players);
                    if (mob instanceof TombCorpseKingEntity king) king.encounter(phase, players);
                    yield phase != Charge.NONE;
                }
                case "fort" -> boss && guardCombo(level,fight,mob,target,rules,players);
                default -> false;
            };
            if (locked) mob.getNavigation().stop();
            if (!mob.isNoAi() && locked) {
                Footwork.takeOver(mob);
                mob.setNoAi(true);
            }
            else if (mob.isNoAi() && !locked) release(mob);
        }
    }

    private boolean shiftBeforeCast(Site site, Fight fight, Mob mob, ServerPlayer target, Combat rules) {
        UUID id = mob.getUUID();
        CombatRoute route = shifts.get(id);
        if (route != null) {
            int period = mob instanceof TombCorpseKingEntity ? rules.tomb().period() : rules.fort().period();
            if (target == null || fight.time % period == 1 || !route.advance()) {
                shifts.remove(id);
                if (mob instanceof BeastEntity beast) beast.showMotion(MotionCue.NONE, 0, 0);
                return false;
            }
            Footwork.face(mob, target.position());
            if (route.done()) {
                shifts.remove(id);
                if (mob instanceof BeastEntity beast) beast.showMotion(MotionCue.NONE, 0, 0);
            }
            return true;
        }
        if (target == null || casts.containsKey(id) || !Footwork.movable(mob)) {
            closeSides.remove(id);
            return false;
        }
        int ticks;
        int side = 1;
        double shift;
        Vec3 axis;
        if (mob instanceof TombCorpseKingEntity king) {
            var rule = rules.tomb();
            var previous = lastRush.get(id);
            if (previous == null || king.isMoveRunning() || (fight.time + rule.shiftTicks()) % rule.period() != 1)
                return false;
            axis = Footwork.left(previous.direction);
            double across = target.position().subtract(previous.start).dot(axis);
            if (Math.abs(across) > rule.lineWidth()) return false;
            side = across > 0 ? -1 : 1;
            ticks = rule.shiftTicks();
            shift = rule.shiftDistance();
        } else if (mob instanceof RidgeReaverEntity reaver && site.form().id().equals("fort")) {
            var rule = rules.fort();
            SideWatch previous = closeSides.get(id);
            if (previous != null && !previous.target().equals(target.getUUID())) previous = null;
            Vec3 forward = previous == null ? Vec3.directionFromRotation(0, mob.getYRot()) : previous.forward();
            Vec3 delta = target.position().subtract(mob.position());
            if (delta.horizontalDistance() > TacticalRules.get().close()
                    || Footwork.direction(mob.position(), target.position()).dot(forward) >= Math.cos(Math.toRadians(rule.arc() / 2))) {
                closeSides.remove(id);
                return false;
            }
            axis = Footwork.left(forward);
            side = delta.dot(axis) < 0 ? -1 : 1;
            int duration = previous != null && previous.side() == side ? previous.ticks() + 1 : 1;
            closeSides.put(id, new SideWatch(target.getUUID(), forward, side, duration));
            if (duration < TacticalRules.get().motionTicks() || CombatSessionManager.busy(reaver)
                    || (fight.time + rule.shiftTicks()) % rule.period() != 1) return false;
            ticks = rule.shiftTicks();
            shift = rule.shiftDistance();
        } else return false;
        for (int sign : new int[]{side, -side}) {
            var end = mob.position().add(axis.scale(sign * shift));
            var candidate = new CombatRoute(mob).line(end, ticks, Footwork.Medium.GROUND);
            if (!candidate.valid()) continue;
            Footwork.takeOver(mob);
            if (!candidate.advance()) return false;
            Footwork.face(mob, target.position());
            if (mob instanceof BeastEntity beast) beast.showMotion(MotionCue.STEP, ticks, sign);
            if (!candidate.done()) shifts.put(id, candidate);
            return true;
        }
        return false;
    }

    private static void returnHome(ServerLevel level, Mob mob, Slot slot) {
        Footwork.takeOver(mob);
        BlockPos pos = BlockPos.of(slot.position);
        mob.setTarget(null);
        mob.getNavigation().stop();
        if (!level.isPositionEntityTicking(pos)) return;
        Vec3 home = Vec3.atBottomCenterOf(pos);
        if (level.noCollision(mob,mob.getBoundingBox().move(home.subtract(mob.position()))))
            mob.teleportTo(home.x,home.y,home.z);
    }

    private boolean pagoda(Site site, DungeonProgress progress, Fight fight, Slot slot, ServerLevel level,
                           Mob mob, ServerPlayer target, Combat rules, List<ServerPlayer> players, boolean boss) {
        var pattern = rules.pagoda();
        int tick = (fight.time-1) % pattern.period();
        int index = pattern.cast().indexOf(tick);
        if (!boss) index = tick == 0 ? site.objectives().indexOf(fight.room) : -1;
        if (target != null && index >= 0) {
            String key = site.objectives().get(index);
            boolean enabled = !boss || !(fight.replay ? progress.earned(fight.starter,key) : progress.cleared.contains(key));
            if (enabled) {
                var move = switch (index) {
                    case 0 -> Move.FAN;
                    case 1 -> Move.LINE;
                    default -> Move.ECHO;
                };
                casts.put(slot.id,new Cast(move,mob,target));
            }
        }
        Cast cast = casts.get(slot.id);
        if (cast != null) {
            int age = cast.age++;
            if (age < rules.skillWarning()) {
                if (age % 5 == 0) telegraph(level,cast,pattern);
            } else {
                boolean returning = cast.move == Move.LINE && age == rules.skillWarning()+pattern.returnDelay();
                if (age == rules.skillWarning() || returning) {
                    for (ServerPlayer p : players) {
                        boolean inside = switch (cast.move) {
                            case FAN -> fan(cast.start,cast.direction,p.position(),pattern.reach(),pattern.arc());
                            case LINE -> strip(cast,p.position(),pattern.reach(),pattern.width());
                            case ECHO -> cast.target.distanceToSqr(p.position()) <= pattern.echoRadius()*pattern.echoRadius();
                            default -> false;
                        };
                        if (inside) hit(mob,p,rules);
                    }
                    if (cast.move != Move.LINE || returning) casts.remove(slot.id);
                }
            }
        }
        if (!boss) return false;
        if (target != null && fight.time % pattern.dashPeriod() == pattern.dashPeriod()/2 - pattern.dashWarning()) {
            Cast announced = new Cast(Move.DASH, mob, target);
            announced.age = -pattern.dashWarning();
            dashes.put(slot.id, announced);
        }
        var dash = dashes.get(slot.id);
        if (dash == null) return false;
        int age = dash.age++;
        if (age < 0) {
            face(mob, dash.direction);
            if (age % 2 == 0) trace(level, dash.start, dash.direction, pattern.dash() * pattern.dashSpeed());
        } else if (age < pattern.dash()) {
            if (!dash.stopped && Footwork.movable(mob)) {
                Vec3 before = mob.position();
                Vec3 end = before.add(dash.direction.scale(pattern.dashSpeed()));
                face(mob, dash.direction);
                if (!Footwork.advance(mob, end, Footwork.Medium.AIR)) dash.stopped = true;
                if (mob.position().distanceToSqr(before) > 1e-6) {
                    dash.path.add(before);
                    touch(dash,mob,players,pattern.echoRadius(),rules);
                }
            }
        } else if (age < pattern.dash()*2) {
            if (age == pattern.dash()) {
                dash.hit.clear();
                warn(level, mob.position());
            }
            if (!dash.path.isEmpty()) {
                Vec3 to = dash.path.removeLast();
                face(mob, to.subtract(mob.position()));
                if (mob.distanceToSqr(to) <= pattern.dashSpeed() * pattern.dashSpeed() + 1e-5
                        && Footwork.advance(mob, to, Footwork.Medium.AIR))
                    touch(dash,mob,players,pattern.echoRadius(),rules);
                else dash.path.clear();
            }
        } else if (age >= pattern.dash()*2+pattern.pause()) {
            dashes.remove(slot.id);
            return false;
        }
        return true;
    }

    static boolean fan(Vec3 origin, Vec3 direction, Vec3 point, double reach, double arc) {
        var delta = point.subtract(origin);
        return delta.lengthSqr() <= reach*reach && delta.multiply(1,0,1).normalize().dot(direction)
                >= Math.cos(Math.toRadians(arc/2));
    }

    private static boolean strip(Cast cast, Vec3 point, double reach, double width) {
        var delta = point.subtract(cast.start);
        double along = delta.dot(cast.direction);
        return along >= 0 && along <= reach && delta.subtract(cast.direction.scale(along)).lengthSqr() <= width*width;
    }

    private static void telegraph(ServerLevel level, Cast cast, DungeonRules.Pagoda pattern) {
        for (int i=0; i<=16; i++) {
            double fraction = i/16.0;
            switch (cast.move) {
                case FAN -> {
                    var dir = cast.direction.yRot((float)Math.toRadians(pattern.arc()*(fraction-.5)));
                    warn(level,cast.start.add(dir.scale(pattern.reach())));
                    if (i == 0 || i == 16) trace(level,cast.start,dir,pattern.reach());
                }
                case LINE -> {
                    var side = cast.direction.yRot((float)Math.PI/2).scale(pattern.width());
                    var center = cast.start.add(cast.direction.scale(pattern.reach()*fraction));
                    warn(level,center.add(side));
                    warn(level,center.subtract(side));
                }
                case ECHO -> warn(level,cast.target.add(Math.sin(fraction*Math.PI*2)*pattern.echoRadius(),
                        0,Math.cos(fraction*Math.PI*2)*pattern.echoRadius()));
                default -> { }
            }
        }
    }

    private Charge charge(ServerLevel level, Fight fight, Mob mob, ServerPlayer target,
                          Combat rules, List<ServerPlayer> players) {
        var spec = rules.tomb();
        UUID id = mob.getUUID();
        if (target != null && fight.time % spec.period() == 1) {
            lastRush.remove(id);
            casts.put(id,new Cast(Move.CHARGE,mob,target));
        }
        var cast = casts.get(id);
        if (cast == null) return Charge.NONE;
        if (cast.stagger > 0) {
            if (--cast.stagger == 0) casts.remove(id);
            return Charge.CRASH;
        }
        int age = cast.age++;
        if (age < spec.warning()) {
            if (age%5 == 0) trace(level,cast.start,cast.direction,spec.charge()*spec.chargeSpeed());
            face(mob,cast.direction);
            return Charge.BRACE;
        } else if (age < spec.warning()+spec.charge()) {
            Vec3 before = mob.position();
            Vec3 intended = before.add(cast.direction.scale(spec.chargeSpeed()));
            boolean within = Footwork.movable(mob) && Footwork.inBounds(mob, intended)
                    && Footwork.loaded(mob, mob.getBoundingBox().expandTowards(intended.subtract(before)));
            if (within) advance(mob,cast.direction,spec.chargeSpeed());
            touch(cast,mob,players,spec.chargeReach(),rules);
            if (!within || mob.horizontalCollision || mob.position().subtract(intended).horizontalDistanceSqr() > 1e-5) {
                cast.stagger = spec.stun();
                for (var p : players) DungeonRuntime.hint(p,mob.getName().getString()+"撞停了。");
                return Charge.CRASH;
            }
        } else {
            if (mob instanceof TombCorpseKingEntity) lastRush.put(id, cast);
            for (var player : players) if (player.distanceToSqr(mob) <= spec.shockRadius()*spec.shockRadius())
                hit(mob,player,rules);
            level.sendParticles(ParticleTypes.CLOUD,mob.getX(),mob.getY()+.2,mob.getZ(),36,2,.1,2,.05);
            casts.remove(id);
        }
        return Charge.RUSH;
    }

    private boolean guardCombo(ServerLevel level, Fight fight, Mob mob, ServerPlayer target,
                               Combat rules, List<ServerPlayer> players) {
        var spec = rules.fort();
        UUID id = mob.getUUID();
        if (target != null && fight.time % spec.period() == 1) casts.put(id,new Cast(Move.GUARD,mob,target));
        var cast = casts.get(id);
        if (cast == null) return false;
        face(mob,cast.direction);
        int age = cast.age++;
        if (mob instanceof RidgeReaverEntity reaver) reaver.guard(age < spec.guard(),spec.guardRatio());
        if (age < spec.guard()) {
            if (age%5 == 0) trace(level,cast.start,cast.direction,spec.reach());
        } else if ((age-spec.guard()) % spec.strikeDelay() == 0) {
            mob.swing(InteractionHand.MAIN_HAND);
            for (var p : players) if (fan(mob.position(),cast.direction,p.position(),spec.reach(),spec.arc())) hit(mob,p,rules);
            if (age >= spec.guard()+(spec.strikes()-1)*spec.strikeDelay()) casts.remove(id);
        }
        return true;
    }

    static void guard(LivingIncomingDamageEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel level) || !DungeonRuntime.tagged(event.getEntity())
                || !(event.getSource().getEntity() instanceof LivingEntity attacker)
                || event.getSource().is(DamageTypeTags.BYPASSES_SHIELD)) return;
        var mob = event.getEntity();
        Cast cast = DungeonData.get(level).skills.casts.get(mob.getUUID());
        if (cast == null || cast.stagger != 0 || attacker.position().subtract(mob.position()).dot(cast.direction) <= 0) return;
        var config = DungeonRuntime.layout(level).rules().combat();
        if (cast.move == Move.CHARGE && cast.age <= config.tomb().warning()
                && !mob.getPersistentData().getString(DungeonGuards.ROOM).equals("boss"))
            event.setAmount((float)(event.getAmount()*config.tomb().guardRatio()));
    }

    private static void face(Mob mob, Vec3 heading) {
        float angle = (float)Math.toDegrees(Math.atan2(-heading.x,heading.z));
        mob.setYRot(angle);
        mob.setYHeadRot(angle);
        mob.setYBodyRot(angle);
    }

    private static void advance(Mob mob, Vec3 direction, double speed) {
        face(mob,direction);
        mob.move(MoverType.SELF,direction.scale(speed));
    }

    private static void touch(Cast cast, Mob mob, List<ServerPlayer> players, double reach, Combat rules) {
        for (var player : players) if (player.distanceToSqr(mob) <= reach*reach && cast.hit.add(player.getUUID()))
            hit(mob,player,rules);
    }

    private static void hit(Mob mob, ServerPlayer player, Combat rules) {
        if (!CombatActors.mayHarm(mob,player) || !mob.hasLineOfSight(player)) return;
        float damage = StatsRuntime.outgoing(mob,mob.getAttributeValue(Attributes.ATTACK_DAMAGE),rules.attackFactor());
        StatsRuntime.hurt(mob,player,mob.damageSources().mobAttack(mob),damage);
    }

    private static void trace(ServerLevel level, Vec3 start, Vec3 direction, double reach) {
        for (int i=1; i<=reach; i++) warn(level,start.add(direction.scale(i)));
    }

    private static void warn(ServerLevel level, Vec3 pos) {
        level.sendParticles(ParticleTypes.FLAME,pos.x,pos.y+.18,pos.z,1,.04,.01,.04,0);
    }
}
