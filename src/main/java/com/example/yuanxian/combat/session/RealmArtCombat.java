package com.example.yuanxian.combat.session;

import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.art.GoldenCoreArt;
import com.example.yuanxian.combat.elemental.ElementalEffects;
import com.example.yuanxian.combat.elemental.ElementalRules;
import com.example.yuanxian.combat.foundation.ControlService;
import com.example.yuanxian.combat.runtime.CombatDamageService;
import com.example.yuanxian.combat.runtime.CombatCaster;
import com.example.yuanxian.combat.runtime.CombatDisciplines;
import com.example.yuanxian.combat.runtime.CombatDodgeService;
import com.example.yuanxian.combat.runtime.CombatFeedbackService;
import com.example.yuanxian.combat.runtime.CombatHitResolver;
import com.example.yuanxian.combat.runtime.CombatTargets;
import com.example.yuanxian.combat.runtime.StaggerResistant;
import com.example.yuanxian.combat.runtime.TechniqueContactTraits;
import com.example.yuanxian.cultivation.technique.HeartTechniques;
import com.example.yuanxian.stats.DamageType;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;

public final class RealmArtCombat {
    private RealmArtCombat() {}

    static double base(LivingEntity caster, DamageType element, boolean paid) {
        return ElementalEffects.base(caster, element) + StatsRuntime.heartAttackAddition(caster)
                + HeartTechniques.attackExtra(caster, "", element, true, paid);
    }

    static double pvpDamage(LivingEntity caster, Entity target) {
        return caster instanceof ServerPlayer && CombatTargets.owner(target) instanceof ServerPlayer
                ? GoldenCoreArt.rules().pvpDamage() : 1;
    }

    static float hit(LivingEntity caster, Entity target, ArtDefinition art,
                       CombatSession session, double multiplier, double base, boolean firstHit) {
        var traits = TechniqueContactTraits.prepare(caster, target, art.id(), firstHit);
        var template = art.move(0, 1);
        var move = CombatDisciplines.scale(template, multiplier * traits.multiplier() / template.damageMultiplier(), 0);
        var source = art.elementType().map(element -> ElementalRules.source(caster, element)).orElse(null);
        var held = caster.getMainHandItem();
        long revision = session.revision();
        double pvp = pvpDamage(caster, target);
        var result = CombatDamageService.applyRealmArt(caster, target, move, session, pvp, source, base);
        if (result.actualDamage() > 0 && session.hasActiveAction() && session.revision() == revision
                && caster.getMainHandItem() == held && CombatCaster.active(caster))
            traits.accepted(caster, target, base * pvp);
        if (result.successful()) {
            var contact = new CombatHitResolver.TargetContact(target, target.distanceToSqr(caster), GoldenCoreGeometry.point(target));
            CombatFeedbackService.hit(caster, move, session.revision(), List.of(contact));
        }
        return result.actualDamage();
    }

    public static boolean canDisplace(LivingEntity caster, LivingEntity target) {
        return CombatTargets.owner(target) == target && target.isAlive() && !CombatDodgeService.isDodging(target) && !ControlService.isRooted(target)
                && !StaggerResistant.resists(target) && ControlService.canControl(caster, target);
    }

    public static double displacementFactor(LivingEntity caster, LivingEntity target) {
        double pvp = caster instanceof ServerPlayer && target instanceof ServerPlayer ? GoldenCoreArt.rules().pvpDisplacement() : 1;
        return pvp * (1 - Math.clamp(target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0, 1))
                * AscendantWards.knockbackFactor(target);
    }
}
