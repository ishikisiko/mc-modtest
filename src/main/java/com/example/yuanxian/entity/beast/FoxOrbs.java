package com.example.yuanxian.entity.beast;

import com.example.yuanxian.combat.runtime.CombatDodgeService;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import static com.example.yuanxian.entity.beast.FoxArena.ease;

/** 真身、幻身复用九个可被击碎的部位。一个槽位只在它自己的凝火时刻生成一次。 */
final class FoxOrbs {
    private static final FoxRules RULES = FoxRules.get();
    private static final class Fire {
        private Vec3 at;
        private Vec3 start;
        private LivingEntity target;
        private double power;

        private Fire(Vec3 at) { this.at = at; }
    }

    private final NineTailedFoxEntity fox;
    private final FoxCombat battle;
    private final FoxArena space;
    private final Fire[] pending = new Fire[FoxRules.TAILS];
    private List<LivingEntity> choices = List.of();

    FoxOrbs(NineTailedFoxEntity fox, FoxCombat battle, FoxArena space) {
        this.fox = fox;
        this.battle = battle;
        this.space = space;
    }

    void clear() {
        Arrays.fill(pending, null);
        choices = List.of();
    }

    boolean shatter(int slot) {
        var fire = pending[slot];
        if (fire == null) return false;
        pending[slot] = null;
        battle.impact("shatter", fire.at);
        fox.playSound(SoundEvents.AMETHYST_CLUSTER_BREAK, 1.25F, 1.46F);
        return true;
    }

    List<FoxFrame.Orb> state() {
        var flames = new ArrayList<FoxFrame.Orb>(pending.length);
        for (int i = 0; i < pending.length; i++) {
            var fire = pending[i];
            if (fire != null) flames.add(new FoxFrame.Orb(i, fire.at, fire.power));
        }
        return flames;
    }

    void tick(FoxPose caster, int tick, Vec3 focus, boolean illusion) {
        var move = fox.art("sparks");
        var copies = RULES.mirage();
        int gather = illusion ? copies.orbs() : move.activeTicks().first();
        int launch = illusion ? copies.launch() : RULES.orbitTicks();
        if (tick < gather) return;
        if (tick == launch) {
            double limit = move.hit().far();
            var center = caster.chest();
            choices = space.targets(new AABB(center, center).inflate(limit)).stream()
                    .filter(actor -> actor.distanceToSqr(center) <= limit * limit
                            && space.clear(center, actor.getBoundingBox().getCenter()))
                    .sorted(Comparator.comparingDouble(actor -> actor == fox.getTarget() ? -1 : actor.distanceToSqr(center)))
                    .limit(pending.length).toList();
            fox.playSound(SoundEvents.BLAZE_SHOOT, 1.6F, 1.3F);
        }
        for (int i = 0; i < pending.length; i++) {
            int birth = gather + i;
            int fly = launch + (int) Math.round(i * (illusion ? copies.interval() : RULES.orbInterval()));
            if (tick == birth) pending[i] = new Fire(caster.tip(i));
            var fire = pending[i];
            if (fire == null) continue;
            fire.power = ease(tick, birth, birth + (illusion ? 5 : 9));
            double angle = Math.TAU * i / pending.length;
            if (tick <= fly) {
                double lift = ease(tick, illusion ? birth : launch - 20 + i, Math.min(fly, launch - 4 + i));
                Vec3 orbit = illusion
                        ? caster.far().add(caster.side().scale(Math.cos(angle) * 1.28)).add(0, 1.1 + Math.sin(angle), 0)
                        : caster.point(.56 + 1.79 * Math.cos(angle), 4.92 + 1.41 * Math.sin(angle), 2.33 * Math.cos(angle + .8));
                fire.at = caster.tip(i).lerp(orbit, lift);
                if (tick == fly) {
                    fire.start = fire.at;
                    fire.target = choices.isEmpty() ? null : choices.get(i % choices.size());
                }
                continue;
            }
            Vec3 end = space.legal(fire.target) ? fire.target.getBoundingBox().getCenter() : focus;
            Vec3 delta = FoxArena.bounded(end.subtract(fire.start), move.hit().far());
            double t = Math.clamp((tick - fly) / (double) RULES.orbFlight(), 0, 1);
            Vec3 side = caster.side().scale(illusion ? 4.1 + Math.cos(angle) * 1.7 : 4.1 * Math.cos(angle));
            Vec3 path = fire.start.add(delta.scale(t)).add(side.add(0, 3.48 * Math.sin(angle), 0).scale(Math.sin(t * Math.PI)));
            Vec3 next = fire.at.add(FoxArena.bounded(path.subtract(fire.at), move.hit().far() * 1.65 / RULES.orbFlight()));
            var stop = space.trace(fire.at, next);
            boolean struck = collide(move, fire.at, stop.at());
            if (struck || stop.blocked() || t >= 1) {
                if (!struck) battle.impact("spark", stop.at(), stop.normal());
                pending[i] = null;
            } else {
                fire.at = next;
            }
        }
    }

    private boolean collide(BeastMoveDefinition move, Vec3 start, Vec3 end) {
        double r = move.hit().halfWidth();
        CombatDodgeService.shadows(fox, start, (actor, box) -> space.legal(actor) && FoxArena.sweep(box, start, end, r));
        double first = Double.POSITIVE_INFINITY;
        LivingEntity selected = null;
        Vec3 contact = end;
        for (var victim : space.targets(new AABB(start, end).inflate(r))) {
            var box = victim.getBoundingBox().inflate(r);
            Vec3 at = box.contains(start) ? start : box.clip(start, end).orElse(null);
            if (at == null || start.distanceToSqr(at) >= first || !space.clear(start, victim.getBoundingBox().getCenter())) continue;
            first = start.distanceToSqr(at);
            selected = victim;
            contact = at;
        }
        if (selected == null) return false;
        space.damage(move, selected, start, true, true);
        battle.impact("spark", contact);
        return true;
    }
}
