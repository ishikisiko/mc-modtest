package com.example.yuanxian.sim.runtime.player;

import com.example.yuanxian.combat.SkillBindingRules;
import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.art.MentorshipSwordArt;
import com.example.yuanxian.combat.definition.AttackMoveDefinition;
import com.example.yuanxian.combat.definition.CombatStyles;
import com.example.yuanxian.combat.elemental.ElementalRules;
import com.example.yuanxian.combat.runtime.AirMovementRules;
import com.example.yuanxian.combat.session.CombatSession;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.resources.ResourceLocation;

/**
 * 只推进外部招式的动作时间轴。会话没有实体主人，不加入 CombatSessionManager，
 * 不查询命中、不创建伤害来源，也不向实战的技能、领域、冷却或熟练度账簿登记。
 */
final class MentorTrialAction {
    private final List<AttackMoveDefinition> moves;
    private final CombatSession session;
    private final ResourceLocation weapon;
    private final ResourceLocation dimension;
    private final float yaw;
    private final int ticks;
    private int nextMove;

    MentorTrialAction(ResourceLocation id, TechniqueDefinition definition, MentorTrial.Rules rules, ResourceLocation dimension, float yaw) {
        this.dimension = dimension;
        this.yaw = yaw;
        var styles = CombatStyles.bundled();
        var growth = TechniqueCombatGrowth.fromProgress(null, id, definition);
        if (SkillBindingRules.kind(id, definition) == SkillBindingRules.Kind.ART) {
            var art = ArtDefinition.find(id).orElseThrow();
            moves = IntStream.range(0, art.phases().size()).mapToObj(i -> art.move(i, growth)).toList();
            var first = moves.getFirst();
            session = new CombatSession(styles.move(first.id()).orElseThrow().style());
            weapon = styles.weapons().stream().filter(w -> w.family().filter(art.family()::equals).isPresent())
                    .map(w -> w.item()).findFirst().orElse(ResourceLocation.withDefaultNamespace("air"));
            int duration = moves.stream().mapToInt(AttackMoveDefinition::totalTicks).sum();
            var sword = MentorshipSwordArt.find(id).orElse(null);
            if (sword != null) duration = Math.max(duration, first.activeStartTick() + sword.durationTicks());
            var aura = art.elemental().filter(spell -> spell.role().equals("aura"));
            if (aura.isPresent()) duration = aura.get().windup() + ElementalRules.integer("fire_ring_ticks", 1, 1200);
            ticks = duration;
        } else {
            moves = List.of();
            session = null;
            weapon = null;
            if (AirMovementRules.isManual(id)) {
                ticks = id.equals(AirMovementRules.STEP) ? rules.airStep() : rules.flight();
                return;
            }
            var effects = definition.effects().orElseThrow();
            if (effects.active().isPresent()) {
                var wave = growth.wave(styles.skill(effects.active().get().skill()).orElseThrow(), id);
                int full = wave.chargeLevel(wave.chargeTicks());
                ticks = wave.chargeTicks() + wave.releaseDelay(full) + wave.travelTicks(full);
            } else if (effects.movement().isPresent()) {
                ticks = rules.dodgeRecovery() + growth.dodge(effects.movement().get()).invulnerableTicks();
            } else {
                ticks = rules.guard();
            }
        }
    }

    int ticks() { return ticks; }

    /** 动作收招后，调用方还要等待离身剑气或剑阵演完。 */
    boolean advance(long now) {
        if (session == null) return true;
        session.tick(now);
        if (!session.hasActiveAction() && nextMove < moves.size()) {
            session.startExternal(moves.get(nextMove++), now, weapon, dimension, yaw);
        }
        return !session.hasActiveAction();
    }
}
