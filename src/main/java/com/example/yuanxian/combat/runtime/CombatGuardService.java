package com.example.yuanxian.combat.runtime;

import com.example.yuanxian.combat.foundation.ControlService;
import com.example.yuanxian.combat.CombatService;
import com.example.yuanxian.combat.SkillBindings;
import com.example.yuanxian.combat.definition.CombatStyles;
import com.example.yuanxian.combat.elemental.ElementalActions;
import com.example.yuanxian.combat.elemental.ElementalEffects;
import com.example.yuanxian.combat.elemental.ElementalRules;
import com.example.yuanxian.combat.foundation.HealingRuntime;
import com.example.yuanxian.combat.session.CombatSessionManager;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.TechniqueCategory;
import com.example.yuanxian.cultivation.data.TechniqueEffects;
import com.example.yuanxian.cultivation.fate.PhoenixRuntime;
import com.example.yuanxian.cultivation.fate.FistFates;
import com.example.yuanxian.cultivation.fate.MartialFate;
import com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth;
import com.example.yuanxian.cultivation.meditation.MeditationManager;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.entity.npc.NpcSkillRuntime;
import com.example.yuanxian.stats.DamageType;
import com.example.yuanxian.stats.runtime.RealmArmorRuntime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/** 按住只改变姿态。除不坏身外，按实际挡下的量结算灵力。 */
public final class CombatGuardService {
    public static final int INPUT_LEASE = 15;
    private static final ResourceLocation SPEED = ResourceLocation.parse("yuanxian:guard_speed");
    private static final Map<UUID, Hold> HOLDS = new HashMap<>();
    record Receipt(double poiseScale, ResourceLocation technique) {}
    private static final Map<DamageContainer, Receipt> RECEIPTS = new WeakHashMap<>();

    private CombatGuardService() {}

    public record Choice(ResourceLocation id, int grade, TechniqueEffects.Guard effect, DamageType element) {
        public boolean usable(LivingEntity actor) {
            return effect.weapon().isEmpty() || CombatStyles.bundled().weapon(actor.getMainHandItem())
                    .flatMap(w -> w.family()).filter(effect.weapon()::equals).isPresent();
        }
        boolean named(String name) { return id.getPath().equals(name); }
    }

    private static final class Hold {
        final LivingEntity actor;
        final Choice choice;
        final long since;
        long until;
        long bodyEnds;
        boolean active;

        Hold(LivingEntity actor, Choice choice, long now) {
            this.actor = actor;
            this.choice = choice;
            this.since = now;
            this.until = now + INPUT_LEASE;
        }
    }

    public static Optional<Choice> currentChoice(LivingEntity actor) {
        ResourceLocation chosen = actor instanceof ServerPlayer player ? CombatService.getPreference(player).guard() : SkillBindings.AUTO;
        if (chosen.equals(SkillBindings.EMPTY)) return Optional.empty();
        var profile = CombatCaster.profile(actor);
        var ids = actor instanceof NpcEntity npc ? NpcSkillRuntime.get(npc).automatic().stream()
                .map(row -> ResourceLocation.parse(row.id())).toList() : profile.learnedTechniques().keySet();
        Choice best = null;
        for (var id : ids) {
            if (!chosen.equals(SkillBindings.AUTO) && !chosen.equals(id)) continue;
            var definition = ModCultivationRegistries.technique(actor.registryAccess(), id).orElse(null);
            if (definition == null || definition.category() != TechniqueCategory.MOVEMENT) continue;
            var effect = definition.effects().flatMap(TechniqueEffects::guard).orElse(null);
            if (effect == null || !CombatCaster.eligible(actor, profile, definition)) continue;
            var element = definition.elements().isEmpty() ? null : DamageType.fromId(definition.elements().getFirst().getPath());
            var choice = new Choice(id, definition.grade(), effect, element);
            if (!chosen.equals(SkillBindings.AUTO)) return Optional.of(choice);
            if (!choice.usable(actor)) continue;
            if (actor instanceof NpcEntity) return Optional.of(choice);
            if (best == null || priority(choice) > priority(best)
                    || priority(choice) == priority(best) && id.compareTo(best.id()) < 0) best = choice;
        }
        return Optional.ofNullable(best);
    }

    private static int priority(Choice choice) {
        int match = !choice.effect().weapon().isEmpty() ? 2 : choice.element() != null ? 1 : 0;
        return choice.grade() * 3 + match;
    }

    private static boolean available(LivingEntity actor) {
        return CombatCaster.active(actor) && !AirMovement.busy(actor)
                && !actor.isUsingItem() && !actor.isPassenger() && !actor.isSleeping()
                && !PhoenixRuntime.active(actor) && CombatCaster.inventoryFree(actor)
                && !CombatReactionService.isStunned(actor)
                && (!(actor instanceof ServerPlayer player) || !MeditationManager.status(player).state().active());
    }

    public static boolean press(LivingEntity actor) {
        if (!available(actor)) return false;
        long now = actor.level().getGameTime();
        if (renew(actor)) return true;
        Choice choice = currentChoice(actor).orElse(null);
        if (choice == null || !choice.usable(actor)) {
            CombatCaster.message(actor, Component.literal(choice == null ? "尚未装备可用的护身" : "手持兵器与护身不符"));
            return false;
        }
        Hold hold = new Hold(actor, choice, now);
        if (!CombatDodgeService.isDodging(actor) && !activate(hold, now)) return false;
        HOLDS.put(actor.getUUID(), hold);
        return true;
    }

    public static boolean renew(LivingEntity actor) {
        var hold = HOLDS.get(actor.getUUID());
        if (hold == null || hold.actor != actor) return false;
        hold.until = actor.level().getGameTime() + INPUT_LEASE;
        return true;
    }

    private static boolean activate(Hold hold, long now) {
        LivingEntity actor = hold.actor;
        var choice = hold.choice;
        if (choice.named("buhuai_shen")) {
            if (hold.bodyEnds == 0) {
                if (!DefenseRules.trigger(actor, choice.id())) {
                    CombatCaster.message(actor, Component.literal(DefenseRules.remaining(actor, choice.id()) > 0
                            ? "不坏身还在冷却" : "灵力不足，无法施展不坏身"));
                    return false;
                }
                hold.bodyEnds = now + DefenseRules.get().bodyTicks();
            }
            if (now >= hold.bodyEnds) return false;
        }
        if (!choice.effect().casting()) CombatSessionManager.cancelForDefense(actor);
        hold.active = true;
        var speed = actor.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && choice.effect().speed() < 1)
            speed.addOrUpdateTransientModifier(new AttributeModifier(SPEED, choice.effect().speed() - 1,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        CombatFeedbackService.guard(actor, choice.id(), true);
        return true;
    }

    public static boolean held(LivingEntity actor) {
        var hold = HOLDS.get(actor.getUUID());
        return hold != null && hold.actor == actor;
    }

    public static boolean blocksAttack(LivingEntity actor) {
        var hold = HOLDS.get(actor.getUUID());
        return hold != null && hold.actor == actor && hold.active && !hold.choice.effect().casting();
    }

    public static void suspend(LivingEntity actor) {
        var hold = HOLDS.get(actor.getUUID());
        if (hold != null && hold.actor == actor) suspend(hold);
    }

    private static void suspend(Hold hold) {
        if (!hold.active) return;
        hold.active = false;
        var speed = hold.actor.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(SPEED);
        if (!hold.actor.isRemoved()) CombatFeedbackService.guard(hold.actor, hold.choice.id(), false);
    }

    public static void clear(UUID id) {
        Hold hold = HOLDS.remove(id);
        if (hold != null) suspend(hold);
    }

    static void clearAll() {
        HOLDS.values().forEach(CombatGuardService::suspend);
        HOLDS.clear();
        RECEIPTS.clear();
    }

    public static void tick(MinecraftServer server) {
        long now = server.overworld().getGameTime();
        long entering = now + 1;
        for (var hold : List.copyOf(HOLDS.values())) {
            LivingEntity actor = hold.actor;
            if (entering >= hold.until || hold.bodyEnds > 0 && entering >= hold.bodyEnds || !available(actor)
                    || !hold.choice.usable(actor) || currentChoice(actor).filter(hold.choice::equals).isEmpty()) {
                clear(actor.getUUID());
            } else if (CombatDodgeService.dodgingAt(actor, entering)) {
                suspend(hold);
            } else if (!hold.active && !activate(hold, entering)) {
                clear(actor.getUUID());
            } else if (now % INPUT_LEASE == 0) {
                CombatFeedbackService.guard(actor, hold.choice.id(), true);
            }
        }
    }

    /** 架守只改这一击的削韧，保留同时生效的护身功法及其治疗或限伤。 */
    public static void preventPoiseLoss(DamageContainer container, ResourceLocation source) {
        RECEIPTS.compute(container, (key, prior) -> new Receipt(0, prior == null ? source : prior.technique()));
    }

    static Receipt takeReceipt(DamageContainer container) {
        return container == null ? null : RECEIPTS.remove(container);
    }

    /** 护身后还可能有符印等易伤修饰。不坏身对本次实际扣血也有上限。 */
    public static float limitHealthLoss(LivingEntity actor, DamageContainer container, float amount) {
        if (RECEIPTS.isEmpty()) return amount;
        var receipt = RECEIPTS.get(container);
        if (receipt == null || !receipt.technique().getPath().equals("buhuai_shen")) return amount;
        return Math.min(amount, (float) (actor.getMaxHealth() * DefenseRules.get().bodyDamageLimit()));
    }

    /** 同一笔来伤只结算一次。满血时也要先受伤，青木衣才能恢复这次损失的生命。 */
    public static double settle(LivingEntity actor) {
        if (RECEIPTS.isEmpty()) return 1;
        var receipt = takeReceipt(RealmArmorRuntime.currentContainer(actor));
        if (receipt == null) return 1;
        if (receipt.technique().getPath().equals("qingmu_yi"))
            HealingRuntime.healCapped(actor, (float) DefenseRules.get().guardHeal(), receipt.technique());
        return receipt.poiseScale();
    }

    static boolean frontal(LivingEntity actor, DamageSource source, LivingEntity enemy) {
        Vec3 origin = source instanceof CombatImpact.RangedMob impact ? impact.origin() : enemy.position();
        if (source instanceof CombatImpact.SpiritSword sword) origin = sword.getSourcePosition();
        Vec3 toward = origin.subtract(actor.position());
        if (source.getDirectEntity() instanceof Projectile shot && shot.getDeltaMovement().horizontalDistanceSqr() > 1e-6)
            toward = shot.getDeltaMovement().scale(-1);
        return toward.horizontalDistanceSqr() < 1e-8 || toward.dot(Vec3.directionFromRotation(0, actor.getYRot())) >= 0;
    }

    record Block(double prevented, int cost, double poiseScale) {}

    static Block resolve(TechniqueEffects.Guard guard, double damage, double health, double cap,
                         boolean melee, boolean parry, boolean body, boolean rooted, double costFactor) {
        var rules = DefenseRules.get();
        double rate = parry ? 1 : melee ? guard.reduction() : guard.ranged();
        double prevented = Math.min(damage, cap) * rate;
        if (body) prevented = damage - Math.min(health * rules.bodyDamageLimit(), damage * (1 - rate));
        int cost = body ? 0 : (int) Math.ceil(prevented * guard.costScale() * costFactor / rules.absorbedPerQi());
        double poise = damage > cap && !body ? 1 : rooted || parry ? 0 : rules.guardPoise();
        return new Block(prevented, cost, poise);
    }

    private static double guardCap(LivingEntity actor, Choice choice) {
        var rules = DefenseRules.get();
        if (choice == null) return rules.guardCap();
        int charges = choice.element() == null ? 0 : ElementalEffects.charges(actor, choice.element());
        return TechniqueCombatGrowth.of(actor, choice.id()).guardCap(rules.guardCap()) + rules.capPerCharge() * charges;
    }

    public static void incoming(LivingIncomingDamageEvent event) {
        var actor = event.getEntity();
        var source = event.getSource();
        if (actor.level().isClientSide() || !(actor instanceof ServerPlayer || actor instanceof NpcEntity)
                || !(event.getAmount() > 0) || !Float.isFinite(event.getAmount()) || !available(actor)
                || CombatDodgeService.isDodging(actor) || !CombatImpact.direct(actor, source)
                || source.is(DamageTypeTags.BYPASSES_SHIELD)
                || !(source.getEntity() instanceof LivingEntity enemy) || !CombatImpact.enemy(actor, enemy)) return;
        if (!(source instanceof CombatImpact.SpiritSword) && CombatImpact.melee(actor, source) && frontal(actor, source, enemy)
                && FistFates.counter(event, enemy, () -> guardCap(actor, currentChoice(actor)
                        .filter(choice -> choice.usable(actor)).orElse(null)))) {
            if (!event.isCanceled()) RECEIPTS.put(event.getContainer(), new Receipt(0, MartialFate.COURAGE.id));
            CombatDisciplines.gainFromArt(actor, "fist");
            CombatFeedbackService.block(actor, MartialFate.COURAGE.id, true);
            return;
        }
        var hold = HOLDS.get(actor.getUUID());
        if (hold == null) {
            var passive = currentChoice(actor).orElse(null);
            if (passive != null && passive.named("jinchan_shen") && DefenseRules.trigger(actor, passive.id())) {
                event.setCanceled(true);
                DefenseRules.award(actor, passive.id());
                CombatFeedbackService.block(actor, passive.id(), true);
            }
            return;
        }
        Choice choice = hold.choice;
        if (hold.actor != actor || !hold.active || !choice.usable(actor)
                || !choice.effect().allAround() && !frontal(actor, source, enemy)) return;
        long now = actor.level().getGameTime();
        var rules = DefenseRules.get();
        boolean melee = CombatImpact.melee(actor, source);
        boolean parry = melee && choice.named("jiefeng_shi") && now - hold.since < rules.parryTicks()
                && DefenseRules.remaining(actor, choice.id()) == 0;
        var growth = TechniqueCombatGrowth.of(actor, choice.id());
        double cap = guardCap(actor, choice);
        var block = resolve(choice.effect(), event.getAmount(), actor.getMaxHealth(), cap, melee, parry,
                choice.named("buhuai_shen"), choice.named("chenyue_shen"), growth.guardCost());
        if (block.prevented() <= 0 || block.cost() > 0 && !CombatCaster.spend(actor, block.cost())) {
            CombatCaster.message(actor, Component.literal("灵力不足，护身未能挡下这一击"));
            return;
        }
        if (parry) DefenseRules.trigger(actor, choice.id());
        double left = event.getAmount() - block.prevented();
        if (left <= 0) event.setCanceled(true);
        else {
            event.setAmount((float) left);
            RECEIPTS.put(event.getContainer(), new Receipt(block.poiseScale(), choice.id()));
        }
        if (choice.element() != null) ElementalEffects.storeWard(actor, choice.element(), choice.effect().reserveTicks());
        DefenseRules.award(actor, choice.id());
        CombatFeedbackService.block(actor, choice.id(), parry);
        if (source instanceof CombatImpact.SpiritSword sword) {
            if (parry || left <= 0) sword.deflect();
            if (parry) CombatDisciplines.gainFromArt(actor, "sword");
            return;
        }
        react(actor, enemy, choice, melee, parry);
    }

    private static void react(LivingEntity actor, LivingEntity enemy, Choice choice, boolean melee, boolean parry) {
        var rules = DefenseRules.get();
        if (!melee) return;
        switch (choice.id().getPath()) {
            case "jiefeng_shi" -> {
                if (parry) {
                    CombatDisciplines.gainFromArt(actor, "sword");
                    CombatReactionService.parry(enemy, actor, rules.parryPoise());
                }
            }
            case "baoshan_shi" -> CombatDisciplines.gainFromArt(actor, "fist");
            case "lanmen_shi" -> pushToTip(actor, enemy);
            case "jingang_zhang" -> {
                if (enemy.distanceTo(actor) <= ElementalRules.number("metal_retort_range", .1, 8))
                    ElementalActions.push(actor, enemy, actor.position(), ElementalRules.number("metal_retort_push", .01, 2));
            }
            case "huiyan_zhang" -> {
                double radius = rules.fireRadius();
                for (var target : actor.level().getEntitiesOfClass(LivingEntity.class, actor.getBoundingBox().inflate(radius),
                        e -> e.distanceToSqr(actor) <= radius * radius && CombatActors.mayHarm(actor, e) && actor.hasLineOfSight(e)))
                    ElementalActions.push(actor, target, actor.position(), rules.firePush());
            }
        }
    }

    private static void pushToTip(LivingEntity actor, LivingEntity enemy) {
        var rules = DisciplineRules.get();
        double gap = Math.sqrt(enemy.getBoundingBox().distanceToSqr(actor.position()));
        if (gap >= rules.spearMin() || !enemy.onGround() || StaggerResistant.resists(enemy)
                || !ControlService.canControl(actor, enemy)) return;
        Vec3 away = enemy.position().subtract(actor.position()).multiply(1, 0, 1).normalize();
        if (away.lengthSqr() < 1e-6) away = Vec3.directionFromRotation(0, actor.getYRot());
        double distance = CombatStepService.supportedGroundDistance(enemy, away,
                (rules.spearMin() + rules.spearMax()) / 2 - gap, 1);
        if (distance > 0) {
            Vec3 impulse = away.scale(CombatStepService.impulseForDistance(distance));
            if (!CombatReactionService.holdAdditionalImpulse(enemy, impulse)) CombatDamageService.applyImpulse(enemy, impulse);
        }
    }
}
