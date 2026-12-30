package com.example.yuanxian.combat.runtime;

import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.network.DamageNumber;
import com.example.yuanxian.entity.beast.FinalBossEntity;
import net.neoforged.neoforge.network.PacketDistributor;
import com.example.yuanxian.combat.definition.AttackMoveDefinition;
import com.example.yuanxian.combat.foundation.HealingRuntime;
import com.example.yuanxian.combat.session.CombatSession;
import com.example.yuanxian.stats.runtime.RealmArmorRuntime;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.damagesource.DamageContainer;

public final class CombatDamageService {
    private static final ThreadLocal<Entity> PERIODIC_ELEMENTAL = new ThreadLocal<>();
    /** The target whose {@code hurt} call is one of our hits, so its vanilla knockback is dropped. */
    private static final ThreadLocal<Entity> RESOLVING_TARGET = new ThreadLocal<>();
    /** External sword-qi actions share this service but are not melee attacks. */
    private static final ThreadLocal<Entity> RESOLVING_SKILL_TARGET = new ThreadLocal<>();
    /** 元素法术在施法时冻结亲和加成，主命中和后续侵蚀共用该基数。 */
    private static final ThreadLocal<Entity> ELEMENTAL_AFFINITY_TARGET = new ThreadLocal<>();

    private static final ThreadLocal<Entity> DERIVED_TARGET = new ThreadLocal<>();
    private static final ThreadLocal<PrimaryAttribution> PRIMARY = new ThreadLocal<>();
    private record Contact(ServerPlayer attacker, Entity target) {}
    private static final ThreadLocal<Contact> CHECKING = new ThreadLocal<>();

    /** 已经出手的剑气仍要经过原版和其他模组的攻击许可，不能被当作新的普攻按键。 */
    public static boolean checkingContact(Player player, Entity target) {
        var contact = CHECKING.get();
        return contact != null && contact.attacker() == player && contact.target() == target;
    }

    private static boolean permitted(ServerPlayer player, Entity target) {
        var previous = CHECKING.get();
        CHECKING.set(new Contact(player, target));
        try {
            return CommonHooks.onPlayerAttackTarget(player, target);
        } finally {
            if (previous == null) CHECKING.remove(); else CHECKING.set(previous);
        }
    }

    static final class PrimaryAttribution {
        private final Entity target;
        private final DamageSource source;
        private final String weaponFamily;
        private final HealingRuntime.PrimaryReceipt healing;
        private final CombatSession.HeartContact cast;
        private final AttackMoveDefinition move;
        private final boolean external;
        private final int depth;
        private final int freeze;
        boolean brokePoise;
        private double fraction = 1;
        private PrimaryAttribution(Entity target, DamageSource source, boolean derived, String weaponFamily,
                                   CombatSession session, AttackMoveDefinition move, int freeze) {
            this.target = target;
            this.source = source;
            this.weaponFamily = weaponFamily;
            this.move = move;
            this.cast = session.heartContact();
            this.external = session.isExternal();
            this.freeze = freeze;
            this.depth = target instanceof LivingEntity living ? RealmArmorRuntime.containerDepth(living) + 1 : 0;
            this.healing = !derived && depth > 0 ? new HealingRuntime.PrimaryReceipt(target, source, depth) : null;
        }

        int freeze() { return freeze; }
        boolean external() { return external; }
        boolean closeCombat() {
            if (cast == null || cast.technique() == null || source instanceof WaveSource) return false;
            return CombatTargetingRules.phase(cast.technique(), 0).geometry() == CombatTargetingRules.Geometry.MELEE
                    || ArtDefinition.find(cast.technique()).filter(art -> art.slot() >= 0).isPresent();
        }

        double poise(PoiseRules rules) {
            if (cast == null) return rules.projectile();
            double points = !external ? rules.basic(move.reaction().hitstunTicks())
                    : cast.technique() == null ? cast.handPoise()
                    : rules.techniques().getOrDefault(cast.technique().getPath(), rules.projectile());
            return cast.claimPoise(target.getId(), points,
                    cast.technique() == null ? points : rules.castLimit(points));
        }
    }

    static PrimaryAttribution primary(LivingEntity target, DamageSource source) {
        var hit = PRIMARY.get();
        return hit != null && hit.target == target && hit.source == source
                && hit.depth == RealmArmorRuntime.containerDepth(target) ? hit : null;
    }

    private CombatDamageService() {
    }

    /** 只读与伤害容器配对的生命差值，避免把护盾吸收或溢出的伤害报给玩家。 */
    public static void showLoss(ServerPlayer player, LivingEntity target, Entity contact, DamageSource source, float loss) {
        if (target == player || target.level() != player.level() || target.isInvisibleTo(player)
                || !(loss > 0) || !Float.isFinite(loss)) return;
        var hit = primary(target, source);
        boolean art = hit != null && hit.external && hit.cast != null && hit.cast.technique() != null;
        boolean periodic = isPeriodicElementalHit(target) || isDerivedHit(target) && hit == null;
        boolean opening = target instanceof FinalBossEntity boss && boss.opening();
        Vec3 point = contact.getBoundingBox().getCenter();
        if (target instanceof FinalBossEntity boss) point = boss.contactPoint(source, point);
        PacketDistributor.sendToPlayer(player, new DamageNumber(target.getId(), point, loss, opening, art, periodic));
    }

    /** 伤害和附魔取出剑时的快照。耐久只记在原剑上，后续换入的物品不参与这次命中。 */
    public record WaveWeapon(ItemStack original, ItemStack snapshot, float attack, float knockback,
                             StatsRuntime.AttackModifiers modifiers) {
        public static WaveWeapon capture(LivingEntity owner) {
            var sword = owner.getMainHandItem();
            return new WaveWeapon(sword, sword.copy(), (float) owner.getAttributeValue(Attributes.ATTACK_DAMAGE),
                    (float) owner.getAttributeValue(Attributes.ATTACK_KNOCKBACK), StatsRuntime.attackModifiers(owner));
        }
    }

    private static final class WaveSource extends DamageSource {
        private final ItemStack sword;

        WaveSource(LivingEntity actor, ItemStack sword) {
            super(CombatActors.source(actor).typeHolder(), actor);
            this.sword = sword;
        }

        @Override public ItemStack getWeaponItem() { return sword; }
    }

    public static ItemStack weaponForHit(LivingEntity actor, DamageSource source) {
        return source instanceof WaveSource wave && wave.getEntity() == actor ? wave.sword : actor.getMainHandItem();
    }

    public static DamageResult apply(
            LivingEntity attacker,
            Entity target,
            AttackMoveDefinition move,
            CombatSession session) {
        return apply(attacker, target, move, session, session.facingYaw(), false);
    }

    public static DamageResult applyDerived(LivingEntity attacker, Entity target,
            AttackMoveDefinition move, CombatSession session) {
        return apply(attacker, target, move, session, session.facingYaw(), true);
    }

    /** Area arts radiate reactions while retaining the single authoritative damage pipeline. */
    public static DamageResult apply(LivingEntity attacker, Entity target, AttackMoveDefinition move,
            CombatSession session, float reactionYaw) {
        return apply(attacker, target, move, session, reactionYaw, false);
    }

    private static DamageResult apply(LivingEntity attacker, Entity target,
            AttackMoveDefinition move, CombatSession session, float reactionYaw, boolean derived) {
        return apply(attacker,target,move,session,reactionYaw,derived,1);
    }

    /** Dodge tail scales the complete outgoing hit, before vanilla mitigation runs exactly once. */
    public static DamageResult applyMitigated(LivingEntity attacker, Entity target,
            AttackMoveDefinition move, CombatSession session, double fraction) {
        if (!Double.isFinite(fraction) || fraction<=0 || fraction>1) throw new IllegalArgumentException("Damage fraction");
        return apply(attacker,target,move,session,session.facingYaw(),false,fraction);
    }

    private static DamageResult apply(LivingEntity attacker, Entity target,
            AttackMoveDefinition move, CombatSession session, float reactionYaw, boolean derived, double fraction) {
        return apply(attacker,target,move,session,reactionYaw,derived,fraction,null,0,true,false,null);
    }

    /** Typed spell hits retain multipart routing and the one vanilla mitigation path, without weapon bonuses. */
    public static DamageResult applyElemental(LivingEntity attacker,Entity target,AttackMoveDefinition move,
            CombatSession session,DamageSource source,double base) {
        return apply(attacker,target,move,session,session.facingYaw(),false,1,source,base,true,false,null);
    }

    /** Realm arts provide their own spacing multipliers and uses the existing damage transaction. */
    public static DamageResult applyRealmArt(LivingEntity attacker, Entity target, AttackMoveDefinition move,
            CombatSession session, double fraction, DamageSource source, double base) {
        return apply(attacker, target, move, session, session.facingYaw(), false, fraction, source, base, false,false,null);
    }

    public static DamageResult applyMasteryVariant(LivingEntity attacker, Entity target, AttackMoveDefinition move,
            CombatSession session, double fraction, DamageSource source, double base) {
        return apply(attacker, target, move, session, session.facingYaw(), true, fraction, source, base, false, true, null);
    }

    public static DamageResult applyWave(LivingEntity attacker, Entity target, AttackMoveDefinition move,
                                         CombatSession session, WaveWeapon sword, boolean extra) {
        return apply(attacker, target, move, session, session.facingYaw(), extra, 1, null, 0, false, extra, sword);
    }

    private static DamageResult apply(LivingEntity attacker, Entity target,
            AttackMoveDefinition move, CombatSession session, float reactionYaw, boolean derived, double fraction,
            DamageSource elementalSource, double elementalBase, boolean automaticSpearTip, boolean masteryVariant,
            WaveWeapon sword) {
        boolean elemental=elementalSource!=null;
        if (!Float.isFinite(reactionYaw)) throw new IllegalArgumentException("Non-finite reaction yaw");
        Entity owner = CombatTargets.owner(target);
        if (!CombatTargets.physicalTarget(target)
                || (!derived && attacker instanceof ServerPlayer player && !permitted(player, target))
                || !CombatActors.mayHarm(attacker, owner)
                || !target.isAttackable()
                || target.skipAttackInteraction(attacker)) {
            return DamageResult.rejected();
        }

        boolean spearTip = automaticSpearTip && !elemental && !derived && CombatDisciplines.spearTip(attacker, target);
        if (spearTip) move = CombatDisciplines.scale(move, DisciplineRules.get().spearDamage(), DisciplineRules.get().spearStun());
        ServerLevel level = (ServerLevel) attacker.level();
        ItemStack weapon = sword == null ? attacker.getMainHandItem() : sword.snapshot();
        DamageSource source = elemental ? elementalSource : sword == null ? CombatActors.source(attacker) : new WaveSource(attacker, weapon);
        float attributeDamage = sword != null ? sword.attack()
                : (float) (elemental ? elementalBase : attacker.getAttributeValue(Attributes.ATTACK_DAMAGE));
        double streak = !elemental && !derived
                ? com.example.yuanxian.cultivation.fate.SwordObsessionRuntime.multiplier(attacker, session) : 1;
        double expedition = !derived && !elemental && attacker instanceof ServerPlayer p ? com.example.yuanxian.wilderness.ExpeditionCombat.meleeMultiplier(p, session) : 1;
        String aptitudeFamily = com.example.yuanxian.combat.definition.CombatStyles.bundled().weapon(weapon)
                .flatMap(definition -> definition.family()).orElse("");
        double heartBonus = !elemental && !derived
                ? com.example.yuanxian.cultivation.technique.HeartTechniques.attackExtra(attacker, aptitudeFamily, null,
                        session.isExternal(), session.paidArt()) : 0;
        var heartLink = derived ? null : HeartCombatLinks.prepare(attacker, target, elemental ? "" : aptitudeFamily,
                elemental ? StatsRuntime.mappedType(source).orElse(null) : null, session);
        double aptitudeMultiplier = elemental ? 1 : com.example.yuanxian.aptitude.AptitudeRuntime.weaponMultiplier(attacker, aptitudeFamily);
        var contact = session.heartContact();
        double armorSetMultiplier = !derived && session.isExternal()
                ? com.example.yuanxian.equipment.immortal.ArmorSetCombat.retaliationMultiplier(attacker, owner, contact) : 1;
        double multiplier = move.damageMultiplier() * aptitudeMultiplier * streak * expedition * armorSetMultiplier
                * (!derived && attacker instanceof ServerPlayer p ? com.example.yuanxian.forging.FoundryHandleRuntime.multiplier(p, session) : 1);
        float damage = StatsRuntime.outgoing(attacker, attributeDamage + heartBonus, multiplier,
                sword == null ? StatsRuntime.attackModifiers(attacker) : sword.modifiers());
        if (!derived && !elemental) {
            damage += weapon.getItem().getAttackDamageBonus(target, attributeDamage, source);
            damage = EnchantmentHelper.modifyDamage(level, weapon, target, source, damage);
        }
        damage *= (float) (fraction * (heartLink == null ? 1 : heartLink.multiplier()));
        if (!(damage > 0.0F) || (target.isInvulnerableTo(source) || owner.isInvulnerableTo(source))) {
            return DamageResult.rejected();
        }

        float healthBefore = owner instanceof LivingEntity living ? living.getHealth() : 0.0F;
        boolean dragonDyingBefore = dragonDying(owner);
        // Invulnerability frames: our scheduled combo hits always land in full (target freeze
        // pauses the i-frame countdown, and chained hits can be 7 ticks apart), so the timer is
        // cleared for this call only. Afterwards the target keeps the larger of its previous
        // timer and the fresh one our hit set (vanilla sets 20), so every other damage source
        // still meets vanilla i-frames, including right after our hit. A rejected hurt restores
        // the previous timer unchanged.
        int previousInvulnerableTime = owner.invulnerableTime;
        owner.invulnerableTime = 0;
        Entity previousTarget = RESOLVING_TARGET.get();
        Entity previousSkillTarget = RESOLVING_SKILL_TARGET.get();
        Entity previousAffinityTarget = ELEMENTAL_AFFINITY_TARGET.get();
        Entity previousDerived = DERIVED_TARGET.get();
        PrimaryAttribution previousAttribution = PRIMARY.get();
        var hitWeapon = session.weaponId();
        String hitFamily = hitWeapon == null ? aptitudeFamily : com.example.yuanxian.combat.definition.CombatStyles
                .bundled().weapon(hitWeapon).flatMap(definition -> definition.family()).orElse(aptitudeFamily);
        PrimaryAttribution attribution = new PrimaryAttribution(owner, source, derived, hitFamily, session, move,
                elemental || masteryVariant || target != owner ? 0 : feedbackFreezeTicks(move));
        PRIMARY.set(attribution);
        if (derived) DERIVED_TARGET.set(owner); else DERIVED_TARGET.remove();
        RESOLVING_TARGET.set(owner);
        if (elemental) ELEMENTAL_AFFINITY_TARGET.set(owner); else ELEMENTAL_AFFINITY_TARGET.remove();
        if (session.isExternal()) RESOLVING_SKILL_TARGET.set(owner);
        else RESOLVING_SKILL_TARGET.remove();
        boolean hurt;
        if (heartLink != null) heartLink.contact().begin();
        try (var scope = com.example.yuanxian.wilderness.ExpeditionCombat.scope(attacker, session, !derived && !elemental);
             var adaptation = com.example.yuanxian.cultivation.fate.JingangRuntime.attack(attacker, session)) {
            hurt = StatsRuntime.hurt(attacker, target, source, damage);
        } finally {
            if (heartLink != null) heartLink.contact().end();
            if (previousAttribution == null) PRIMARY.remove(); else PRIMARY.set(previousAttribution);
            if (previousAffinityTarget == null) ELEMENTAL_AFFINITY_TARGET.remove(); else ELEMENTAL_AFFINITY_TARGET.set(previousAffinityTarget);
            if (previousDerived == null) DERIVED_TARGET.remove(); else DERIVED_TARGET.set(previousDerived);
            if (previousTarget == null) RESOLVING_TARGET.remove();
            else RESOLVING_TARGET.set(previousTarget);
            if (previousSkillTarget == null) RESOLVING_SKILL_TARGET.remove();
            else RESOLVING_SKILL_TARGET.set(previousSkillTarget);
            owner.invulnerableTime = Math.max(previousInvulnerableTime, owner.invulnerableTime);
        }
        // EnderDragon.hurt(part, ...) can return true for a rejected internal living hurt (e.g.
        // invulnerable phase). Require owner HP loss or this hit's real transition into the
        // vanilla death flight: a dragon already at 1 HP is restored to 1 HP when that starts.
        // This accepts the transition once without inventing health loss for damage/fate receipts.
        boolean enteredDragonDeath = !dragonDyingBefore && dragonDying(owner);
        if (!hurt || (owner != target && owner instanceof LivingEntity living
                && living.getHealth() >= healthBefore && !enteredDragonDeath)) {
            return DamageResult.rejected();
        }

        if (!derived && attacker instanceof ServerPlayer aptitudePlayer) {
            String topic = elemental ? com.example.yuanxian.stats.runtime.StatsRuntime.mappedType(source).map(type -> type.id()).orElse("") : aptitudeFamily;
            com.example.yuanxian.aptitude.AptitudeRuntime.practice(aptitudePlayer, topic,
                    com.example.yuanxian.aptitude.AptitudeRules.get().growth("practice_hit"));
        }

        // Freeze the primary receipt before enchantment post-effects can cause nested damage.
        double primaryActualDamage = owner instanceof LivingEntity living
                ? Math.min((double) healthBefore, Math.max(0, (double) healthBefore - Math.max(0, living.getHealth()))) : 0;
        if (primaryActualDamage > 0 && heartLink != null) heartLink.accepted();
        if (!derived && primaryActualDamage > 0) {
            com.example.yuanxian.equipment.immortal.ArmorSetCombat.accepted(attacker, owner, !elemental,
                    elemental ? StatsRuntime.mappedType(source).orElse(null) : null, contact, armorSetMultiplier > 1);
        }

        // 吸血单独消费精确容器在 Post 冻结的收据；hurt 返回前图腾可能已恢复生命。
        // 保留上面的旧生命差供剑势／流派／火灵体使用，不因吸血修复重调它们的基数。
        if (!derived && owner instanceof LivingEntity living)
            HealingRuntime.primaryHit(attacker, living, attribution.healing.consume());

        if (masteryVariant) return new DamageResult(true, damage, (float) primaryActualDamage);

        // Vanilla sources (ATTACK_KNOCKBACK attribute, Knockback enchantments) keep contributing
        // in vanilla units: knockback strength k moves a target at k * 0.5 blocks per tick.
        float knockback = sword != null ? sword.knockback() : elemental ? 0 : (float) attacker.getAttributeValue(Attributes.ATTACK_KNOCKBACK);
        if(!elemental) knockback = EnchantmentHelper.modifyKnockback(level, weapon, target, source, knockback);
        double resistance = target instanceof LivingEntity living
                ? living.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE)
                : 0.0;
        Vec3 impulse = CombatReactionMath.impulse(
                move.reaction(), reactionYaw, Math.max(0.0F, knockback) * 0.5, resistance);
        if (target instanceof LivingEntity living && impulse.horizontalDistanceSqr() > 0) {
            double factor = com.example.yuanxian.equipment.traits.InnateGearCombat.incomingKnockback(living, source, (float) primaryActualDamage);
            impulse = impulse.multiply(factor, 1, factor);
        }
        boolean launched = !elemental && !derived && primaryActualDamage > 0 && hitFamily.equals("fist")
                && com.example.yuanxian.cultivation.fate.FistFates.basicHit(attacker, target, session, source);
        // A multipart box is not an independently movable body. Keep the part's true contact
        // receipt, but never move/freeze its parent to imitate an ordinary mob reaction.
        if (!elemental && target instanceof LivingEntity living) {
            CombatReactionService.onHit(living, attribution.freeze(), impulse, source, !launched && attribution.brokePoise);
        } else if (!elemental && owner == target && target.isPushable() && impulse.horizontalDistanceSqr() > 0.0) {
            target.push(impulse.x, Math.max(0.1, impulse.y), impulse.z);
        }
        if (!derived && !elemental) EnchantmentHelper.doPostAttackEffectsWithItemSource(level, target, source, weapon);

        var original = sword == null ? weapon : sword.original();
        if (!derived && !elemental && owner instanceof LivingEntity living && session.markDurabilityCharged() && !original.isEmpty()) {
            if (attacker instanceof ServerPlayer player) {
                if (original.hurtEnemy(living, player)) original.postHurtEnemy(living, player);
            } else {
                original.hurtAndBreak(1, attacker, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
            }
        }

        float actualDamage = owner instanceof LivingEntity living
                ? Math.max(0.0F, healthBefore - living.getHealth())
                : damage;
        if (!derived && session.markBookkeepingApplied()) {
            attacker.setLastHurtMob(owner);
            if (attacker instanceof ServerPlayer player) {
                player.awardStat(Stats.DAMAGE_DEALT, Math.round(actualDamage * 10.0F));
                player.causeFoodExhaustion(0.1F);
            }
        }
        if (!derived && !elemental) {
            CombatDisciplines.meleeAccepted(attacker, session, primaryActualDamage);
            if (owner instanceof LivingEntity living && attacker instanceof ServerPlayer player) com.example.yuanxian.wilderness.ExpeditionCombat.meleeAccepted(player, session, living, primaryActualDamage);
            if (spearTip && primaryActualDamage > 0) CombatDisciplines.tipAccepted(attacker, target, session.revision());
        }
        if (!derived && !elemental) {
            com.example.yuanxian.cultivation.fate.SwordObsessionRuntime.accepted(attacker,session);
            if(owner instanceof LivingEntity living)com.example.yuanxian.cultivation.fate.FireSpiritRuntime.directHit(
                    attacker,living,primaryActualDamage*attribution.fraction,attributeDamage);
        }
        if (!derived && primaryActualDamage > 0 && attacker instanceof ServerPlayer player
                && original == player.getMainHandItem()) com.example.yuanxian.forging.FoundryHandleRuntime.accepted(player, session);
        return new DamageResult(true, damage, actualDamage);
    }

    private static boolean dragonDying(Entity owner) {
        return owner instanceof EnderDragon dragon
                && dragon.getPhaseManager().getCurrentPhase().getPhase() == EnderDragonPhase.DYING;
    }

    /** The authorized strike's weapon at damage time, scoped to the exact source and victim. */
    public static java.util.Optional<String> weaponFamilyForHit(Entity target, DamageSource source) {
        var hit = PRIMARY.get();
        return hit != null && hit.target == target && hit.source == source
                ? java.util.Optional.of(hit.weaponFamily) : java.util.Optional.empty();
    }

    /** A bonus-damage listener annotates only the exact synchronous primary hit. */
    public static void primaryFraction(Entity target, double fraction) {
        var attribution = PRIMARY.get();
        if (attribution != null && attribution.target == target && Double.isFinite(fraction))
            attribution.fraction = Math.clamp(fraction, 0, 1);
    }

    /** Bind only the primary hurt's source, target and stack depth, never a nested container. */
    public static boolean beginPrimaryHealingReceipt(LivingEntity target, DamageSource source, DamageContainer container) {
        var attribution = PRIMARY.get();
        return attribution != null && attribution.healing != null && !isDerivedHit(target)
                && attribution.healing.begin(target, source, container, RealmArmorRuntime.containerDepth(target), target.getHealth());
    }

    /** Custom Post records only; apply consumes after hurt, so vanilla fallback must not heal here. */
    public static boolean freezePrimaryHealingReceipt(LivingEntity target, DamageSource source,
            DamageContainer container, double finalDamage, double primaryFraction) {
        var attribution = PRIMARY.get();
        return attribution != null && attribution.healing != null && !isDerivedHit(target)
                && attribution.healing.freeze(target, source, container, target.getHealth(), finalDamage, primaryFraction);
    }

    /** Owned elemental periodic hits use true part geometry and never trigger offensive proc chains. */
    public static boolean hurtElementalTick(LivingEntity attacker,Entity target,DamageSource source,float damage) {
        Entity owner=CombatTargets.owner(target);
        if(!CombatTargets.physicalTarget(target) || !attacker.isAlive() || attacker.isRemoved() || target.level()!=attacker.level()
                || !target.isAlive() || target.isRemoved() || owner==attacker || !target.isAttackable()
                || attacker.isAlliedTo(owner) || owner.isAlliedTo(attacker) || !CombatActors.mayHarm(attacker,owner)
                || !Float.isFinite(damage) || damage<=0 || target.isInvulnerableTo(source) || owner.isInvulnerableTo(source))return false;
        Entity previousDerived=DERIVED_TARGET.get(),previousSkill=RESOLVING_SKILL_TARGET.get(),previousTarget=RESOLVING_TARGET.get();
        int previousTime=owner.invulnerableTime;DERIVED_TARGET.set(owner);RESOLVING_SKILL_TARGET.set(owner);RESOLVING_TARGET.set(owner);owner.invulnerableTime=0;
        Entity previousPeriodic = PERIODIC_ELEMENTAL.get();
        PERIODIC_ELEMENTAL.set(owner);
        try {return StatsRuntime.hurt(attacker,target,source,damage);}
        finally {
            if(previousDerived==null)DERIVED_TARGET.remove();else DERIVED_TARGET.set(previousDerived);
            if(previousSkill==null)RESOLVING_SKILL_TARGET.remove();else RESOLVING_SKILL_TARGET.set(previousSkill);
            if(previousTarget==null)RESOLVING_TARGET.remove();else RESOLVING_TARGET.set(previousTarget);
            if (previousPeriodic == null) PERIODIC_ELEMENTAL.remove(); else PERIODIC_ELEMENTAL.set(previousPeriodic);
            owner.invulnerableTime=Math.max(previousTime,owner.invulnerableTime);
        }
    }

    /** Attributed secondary damage shares all mitigation, but cannot cause offensive fate procs. */
    public static boolean hurtDerived(LivingEntity attacker, LivingEntity target, DamageSource source, float damage) {
        return hurtSecondary(attacker, target, target, source, damage);
    }

    /** 额外一击仍从真正命中的部位进入。击退由招式控制，避开原版 hurt 的第二份冲量。 */
    public static boolean martialHit(LivingEntity attacker, Entity contact, float damage) {
        return martialHit(attacker, contact, CombatActors.source(attacker), damage);
    }

    public static boolean spiritHit(ServerPlayer player, Entity contact, CombatImpact.SpiritSword sword,
                                    double attack, double multiplier) {
        if (!CombatHitResolver.legalTarget(player, contact, null) || !permitted(player, contact)) return false;
        if (CombatTargets.owner(contact) instanceof LivingEntity target && target.isDamageSourceBlocked(sword))
            sword.deflect();
        return martialHit(player, contact, sword, StatsRuntime.outgoing(player, attack, multiplier));
    }

    private static boolean martialHit(LivingEntity attacker, Entity contact, DamageSource source, float damage) {
        if (!(CombatTargets.owner(contact) instanceof LivingEntity owner)) return false;
        Entity previous = RESOLVING_TARGET.get();
        RESOLVING_TARGET.set(owner);
        try {
            return hurtSecondary(attacker, contact, owner, source, damage);
        } finally {
            if (previous == null) RESOLVING_TARGET.remove(); else RESOLVING_TARGET.set(previous);
        }
    }

    private static boolean hurtSecondary(LivingEntity attacker, Entity contact, LivingEntity target, DamageSource source, float damage) {
        if (!attacker.isAlive() || attacker.isRemoved() || target.level() != attacker.level()
                || !target.isAlive() || target.isRemoved() || target == attacker
                || attacker.isAlliedTo(target) || target.isAlliedTo(attacker)
                || !CombatActors.mayHarm(attacker, target)
                || !Float.isFinite(damage) || damage <= 0 || target.isInvulnerableTo(source)) return false;
        Entity previousDerived = DERIVED_TARGET.get();
        Entity previousSkill = RESOLVING_SKILL_TARGET.get();
        int previousInvulnerableTime = target.invulnerableTime;
        DERIVED_TARGET.set(target);
        RESOLVING_SKILL_TARGET.set(target);
        target.invulnerableTime = 0;
        try {
            return StatsRuntime.hurt(attacker, contact, source, damage);
        } finally {
            if (previousDerived == null) DERIVED_TARGET.remove(); else DERIVED_TARGET.set(previousDerived);
            if (previousSkill == null) RESOLVING_SKILL_TARGET.remove(); else RESOLVING_SKILL_TARGET.set(previousSkill);
            target.invulnerableTime = Math.max(previousInvulnerableTime, target.invulnerableTime);
        }
    }

    /**
     * True while {@code entity} is the target of one of our {@code hurt} calls. The
     * LivingKnockBackEvent listener cancels vanilla's hurt knockback (0.4 toward the attacker
     * plus a forced hop) for exactly that entity; our reaction impulse replaces it.
     */
    public static boolean isPeriodicElementalHit(Entity entity) { return PERIODIC_ELEMENTAL.get() == entity; }

    public static boolean isDerivedHit(Entity entity) { return DERIVED_TARGET.get() == entity; }

    public static boolean isResolvingHit(Entity entity) {
        Entity target = RESOLVING_TARGET.get();
        return target != null && target == entity;
    }
    public static boolean isResolvingElementalAffinity(Entity entity) {
        return ELEMENTAL_AFFINITY_TARGET.get() == entity;
    }

    /** Only the exact target of the current external-skill hurt call is excluded from melee fates. */
    public static boolean isResolvingSkillHit(Entity entity) {
        return RESOLVING_SKILL_TARGET.get() == entity;
    }

    /**
     * Applies a reaction impulse: x/z replace the horizontal motion, a positive y lifts the
     * target (0 keeps its own vertical motion). Mobs sync through {@code hurtMarked}; a player
     * target gets the motion packet directly, as vanilla melee does, because its movement is
     * client-driven.
     */
    static void applyImpulse(Entity target, Vec3 impulse) {
        // A killing blow still launches the body, so only removed entities are skipped.
        if (target.isRemoved()) {
            return;
        }
        Vec3 current = target.getDeltaMovement();
        Vec3 motion = new Vec3(
                impulse.x,
                impulse.y > 0.0 ? Math.max(current.y, impulse.y) : current.y,
                impulse.z);
        if (target instanceof ServerPlayer targetPlayer) {
            targetPlayer.setDeltaMovement(motion);
            targetPlayer.hasImpulse = true;
            targetPlayer.connection.send(new ClientboundSetEntityMotionPacket(targetPlayer));
            targetPlayer.hurtMarked = false;
            targetPlayer.setDeltaMovement(current);
            return;
        }
        target.setDeltaMovement(motion);
        target.hasImpulse = true;
        target.hurtMarked = true;
    }

    private static int feedbackFreezeTicks(AttackMoveDefinition move) {
        return CombatReactionMath.freezeTicks(move.feedback().hitStopTicks());
    }

    public record DamageResult(boolean successful, float requestedDamage, float actualDamage) {
        private static DamageResult rejected() {
            return new DamageResult(false, 0.0F, 0.0F);
        }
    }
}
