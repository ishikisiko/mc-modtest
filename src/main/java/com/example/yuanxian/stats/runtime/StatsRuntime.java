package com.example.yuanxian.stats.runtime;

import com.example.yuanxian.cultivation.data.HeartMethod.DefenseAttributes;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.technique.HeartTechniques;
import com.example.yuanxian.combat.runtime.CombatTargets;
import com.example.yuanxian.combat.runtime.CombatDamageService;
import com.example.yuanxian.entity.beast.BeastEntity;
import com.example.yuanxian.entity.beast.EliteGuard;
import com.example.yuanxian.entity.beast.FinalBossEntity;
import com.example.yuanxian.entity.beast.SkyBattleRules;
import com.example.yuanxian.entity.beast.NascentRules;
import com.example.yuanxian.exploration.boss.BossRuntime;
import com.example.yuanxian.enchanting.SealCombat;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.stats.DamageMath;
import com.example.yuanxian.stats.BodyDefense;
import com.example.yuanxian.stats.CultivationStatsRules;
import com.example.yuanxian.stats.DamageType;
import com.example.yuanxian.stats.MonsterGrowthRules;
import com.example.yuanxian.equipment.traits.InnateGearCombat;
import com.example.yuanxian.stats.RealmKey;
import com.example.yuanxian.stats.RealmStats;
import com.example.yuanxian.stats.StatsRules;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.function.ToDoubleFunction;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Server-only numerical adapter. Vanilla still owns hurt, armor, effects and absorption. */
public final class StatsRuntime {
    public static final ResourceLocation REALM_HEALTH = id("stats.realm_health");
    public static final ResourceLocation REALM_ATTACK = id("stats.realm_attack");
    public static final ResourceLocation REALM_DEFENSE = id("stats.realm_defense");
    private static final ResourceLocation HEART_HEALTH = id("stats.heart_health");
    private static final ResourceLocation HEART_ATTACK = id("stats.heart_attack");
    private static final ResourceLocation HEART_DEFENSE = id("stats.heart_defense");
    private static final ResourceLocation HEART_FLAT_PENETRATION = id("stats.heart_flat_penetration");
    private static final ResourceLocation HEART_ARMOR = id("stats.heart_armor");
    private static final ResourceLocation HEART_ARMOR_TOUGHNESS = id("stats.heart_armor_toughness");
    private static final ResourceLocation HEART_KNOCKBACK_RESISTANCE = id("stats.heart_knockback_resistance");
    private static final ResourceLocation HEART_PHYSICAL_RESISTANCE = id("stats.heart_physical_resistance");
    private static final ResourceLocation BODY_TEMPERING = id("stats.body_tempering");
    private static final ResourceLocation FOUNDATION_HEALTH=id("stats.foundation_health"), FOUNDATION_ATTACK=id("stats.foundation_attack");
    private static final String REALM_TAG = "yuanxian:stats_realm";
    private static final Logger LOGGER = LoggerFactory.getLogger(StatsRuntime.class);
    // One last trace and one unconsumed calculation per entity; weak keys do not retain worlds.
    private static final Map<LivingEntity, DamageTrace> LAST_DAMAGE = new WeakHashMap<>();
    private static final Map<LivingEntity, Outgoing> OUTGOING = new WeakHashMap<>();
    private static final ThreadLocal<Scope> ACTIVE = new ThreadLocal<>();
    private static final Map<DamageContainer, DamageTrace> INCOMING = new WeakHashMap<>();
    private static final Map<DamageContainer, DefenseTrace> BODY = new WeakHashMap<>();

    private StatsRuntime() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(StatsRuntime::onServerStarted);
        NeoForge.EVENT_BUS.addListener(StatsRuntime::onServerStopping);
        // Run resistance after other pre modifiers, then sample the actual health delta
        // before unrelated post-hit effects can heal or further hurt the entity.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, StatsRuntime::bodyDefense);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, StatsRuntime::beforeDamage);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, StatsRuntime::afterDamage);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, StatsRuntime::onPlayerClone);
    }

    private static void onPlayerClone(PlayerEvent.Clone event) {
        if (!event.isWasDeath() && event.getEntity() instanceof ServerPlayer player) {
            // Vanilla restoreFrom copies bases, then clamps the copied Health before this
            // event. Read the original body, after NeoForge has copied the profile attachment.
            float originalHealth = event.getOriginal().getHealth();
            float originalMaximum = event.getOriginal().getMaxHealth();
            refreshPlayer(player);
            player.setHealth(RealmHealthPolicy.respawned(
                    originalHealth, originalMaximum, player.getMaxHealth(), true));
        }
    }

    private static void onServerStarted(ServerStartedEvent event) {
        StatsRules rules = StatsRules.bundled();
        var realms = event.getServer().registryAccess().registryOrThrow(ModCultivationRegistries.REALMS);
        for (var realmId : realms.keySet()) {
            for (var stage : realms.get(realmId).stages()) {
                rules.playerKey(realmId.toString(), stage.id().toString());
            }
        }
        LOGGER.info("Realm stats loaded: rules={}", rules.ruleHash());
    }

    private static void onServerStopping(ServerStoppingEvent event) {
        LAST_DAMAGE.clear();
        OUTGOING.clear();
        ACTIVE.remove();
        INCOMING.clear();
        BODY.clear();
        RealmArmorRuntime.clear();
    }

    public static void refreshPlayer(ServerPlayer player) {
        com.example.yuanxian.cultivation.fate.FateRuntime.refresh(player);
        var profile = CultivationService.getProfile(player);
        try {
            RealmKey key = StatsRules.bundled().playerKey(
                    profile.realmId().toString(), profile.stageId().toString());
            applyRealm(player, key.realmId(), key.stage());
        } catch (IllegalArgumentException exception) {
            // A legacy datapack profile remains intact. Only our own contributions disappear.
            clearRealm(player);
            LOGGER.warn("Stats unavailable for {} realm={} stage={}: {}",
                    player.getUUID(), profile.realmId(), profile.stageId(), exception.getMessage());
        }
    }

    /** Saved modifiers restore max health before vanilla reads current Health from entity NBT. */
    public static void applyRealm(LivingEntity entity, String canonicalRealm, int zeroBasedStage) {
        applyRealm(entity, canonicalRealm, zeroBasedStage, false);
    }

    public static Optional<RealmKey> assignedRealm(LivingEntity entity) {
        CompoundTag value = entity.getPersistentData().getCompound(REALM_TAG);
        return value.isEmpty() ? Optional.empty() : Optional.of(StatsRules.bundled().realmKey(value.getString("realm"), value.getInt("stage")));
    }

    public static void applyNpcRealm(com.example.yuanxian.entity.npc.NpcEntity npc, com.example.yuanxian.sim.PersonView person) {
        com.example.yuanxian.entity.npc.NpcCultivationRuntime.project(npc, person);
        applyRealm(npc, person.realmId(), person.stage());
    }

    /** Native base attributes can exceed the authored beast envelope; effective caps still apply. */
    public static void applyVanillaRealm(LivingEntity entity, String canonicalRealm, int zeroBasedStage) {
        applyRealm(entity, canonicalRealm, zeroBasedStage, true);
    }

    private static void applyRealm(LivingEntity entity, String canonicalRealm, int zeroBasedStage, boolean vanilla) {
        requireServer(entity);
        StatsRules rules = StatsRules.bundled();
        RealmKey key = rules.realmKey(canonicalRealm, zeroBasedStage);
        AttributeInstance health = entity.getAttribute(Attributes.MAX_HEALTH);
        AttributeInstance attack = entity.getAttribute(Attributes.ATTACK_DAMAGE);
        if (health == null) {
            throw new IllegalArgumentException("Entity has no max health attribute");
        }
        double baseHealth = health.getBaseValue(), baseAttack = attack == null ? 0 : attack.getBaseValue();
        boolean eliteGuard = entity instanceof BeastEntity beast && EliteGuard.isElite(beast);
        var growth = MonsterGrowthRules.growth(EntityType.getKey(entity.getType()).toString(), key, eliteGuard);
        RealmStats.Derived derived = SkyBattleRules.applies(entity)
                ? SkyBattleRules.get().derived(growth.orElseThrow(), baseHealth, baseAttack)
                : growth.isPresent()
                ? RealmStats.monster(rules, growth.get(), baseHealth, baseAttack)
                : (vanilla || baseHealth > rules.limits().maxBaseHealth() || baseAttack > rules.limits().maxBaseAttack())
                ? RealmStats.vanillaDerived(rules, key, baseHealth, baseAttack)
                : RealmStats.derived(rules, key, baseHealth, baseAttack);
        if (entity instanceof com.example.yuanxian.entity.npc.NpcEntity npc) {
            com.example.yuanxian.entity.npc.NpcCultivationRuntime.prepare(npc, key);
            derived = RealmStats.derived(rules, key, baseHealth, baseAttack, npc.foundationQuality(), npc.goldenCoreQuality());
        }
        double healthAddition = (NascentRules.fixedHealth(entity) ? NascentRules.get().fighter(entity).health() : derived.health()) - baseHealth;
        double attackAddition = derived.attack() - baseAttack;
        double defenseAddition = derived.defense();
        if (entity instanceof ServerPlayer player) {
            var body = com.example.yuanxian.cultivation.CultivationStats.base(CultivationService.getProfile(player));
            var reference = com.example.yuanxian.stats.CultivationStatsRules.bundled().reference();
            healthAddition = body.health() - reference.health();
            attackAddition = body.attack() - reference.attack();
            defenseAddition = body.defense();
            applyTempering(player);
        }
        float oldMax = entity.getMaxHealth();
        float oldHealth = entity.getHealth();
        remove(health, FOUNDATION_HEALTH); remove(attack, FOUNDATION_ATTACK);
        // 专属首领修饰让两端和存档读取都采用现有的首领生命上限。
        RealmAttributeModifiers.replace(health, SkyBattleRules.applies(entity) || NascentRules.fixedHealth(entity) ? BossRuntime.HEALTH : REALM_HEALTH, healthAddition);
        RealmAttributeModifiers.replace(attack, REALM_ATTACK, attackAddition);
        AttributeInstance defense = entity.getAttribute(ModStatsAttributes.BODY_DEFENSE);
        RealmAttributeModifiers.replace(defense, REALM_DEFENSE, defenseAddition);
        CompoundTag assignment = new CompoundTag();
        assignment.putString("realm", key.realmId());
        assignment.putInt("stage", key.stage());
        entity.getPersistentData().put(REALM_TAG, assignment);
        if (HeartTechniques.supports(entity)) applyHeartModifiers(entity);
        float current = RealmHealthPolicy.refreshed(oldHealth, oldMax, entity.getMaxHealth());
        if (current != oldHealth) {
            entity.setHealth(current);
        }
        if(entity instanceof com.example.yuanxian.entity.npc.NpcEntity npc)
            com.example.yuanxian.cultivation.fate.FateRuntime.refresh(npc);
    }

    /** 淬体的五行抗性和生命上限。 */
    private static void applyTempering(ServerPlayer player) {
        var body = com.example.yuanxian.tempering.BodyTempering.of(player);
        RealmAttributeModifiers.replace(player.getAttribute(Attributes.MAX_HEALTH), BODY_TEMPERING, body.health());
        for (var resistance : List.of(ModStatsAttributes.METAL_RESISTANCE, ModStatsAttributes.WOOD_RESISTANCE,
                ModStatsAttributes.WATER_RESISTANCE, ModStatsAttributes.FIRE_RESISTANCE, ModStatsAttributes.EARTH_RESISTANCE))
            RealmAttributeModifiers.replace(player.getAttribute(resistance), BODY_TEMPERING, body.resistance());
    }

    public static void applyHeartModifiers(LivingEntity entity) {
        requireServer(entity);
        var profile = com.example.yuanxian.combat.runtime.CombatCaster.profile(entity);
        if (entity instanceof com.example.yuanxian.entity.npc.NpcEntity npc)
            com.example.yuanxian.entity.npc.NpcSkillRuntime.defenseRefreshed(npc,
                    profile.equippedHeart(com.example.yuanxian.cultivation.data.HeartMethod.Slot.DEFENSE));
        var heart = HeartTechniques.baseCombat(entity, profile);
        RealmAttributeModifiers.replace(entity.getAttribute(Attributes.MAX_HEALTH), HEART_HEALTH, heart.maxHealth());
        RealmAttributeModifiers.replace(entity.getAttribute(Attributes.ATTACK_DAMAGE), HEART_ATTACK, heart.attack());
        RealmAttributeModifiers.replace(entity.getAttribute(ModStatsAttributes.FLAT_DEFENSE_PENETRATION),
                HEART_FLAT_PENETRATION, heart.flatPenetration());
        RealmAttributeModifiers.replace(entity.getAttribute(ModStatsAttributes.BODY_DEFENSE), HEART_DEFENSE, heart.defense());
        applyHeartDefenseAttributes(entity, heart.defenseAttributes());
        if (entity.getHealth() > entity.getMaxHealth()) entity.setHealth(entity.getMaxHealth());
    }

    public static void clearRealm(LivingEntity entity) {
        requireServer(entity);
        float oldMaximum = entity.getMaxHealth();
        float health = entity.getHealth();
        remove(entity.getAttribute(Attributes.MAX_HEALTH), FOUNDATION_HEALTH);
        remove(entity.getAttribute(Attributes.ATTACK_DAMAGE), FOUNDATION_ATTACK);
        remove(entity.getAttribute(Attributes.MAX_HEALTH), SkyBattleRules.applies(entity) || NascentRules.fixedHealth(entity) ? BossRuntime.HEALTH : REALM_HEALTH);
        remove(entity.getAttribute(Attributes.ATTACK_DAMAGE), REALM_ATTACK);
        remove(entity.getAttribute(ModStatsAttributes.BODY_DEFENSE), REALM_DEFENSE);
        remove(entity.getAttribute(Attributes.MAX_HEALTH), HEART_HEALTH);
        remove(entity.getAttribute(Attributes.ATTACK_DAMAGE), HEART_ATTACK);
        remove(entity.getAttribute(ModStatsAttributes.BODY_DEFENSE), HEART_DEFENSE);
        remove(entity.getAttribute(ModStatsAttributes.FLAT_DEFENSE_PENETRATION), HEART_FLAT_PENETRATION);
        applyHeartDefenseAttributes(entity, DefenseAttributes.NONE);
        entity.getPersistentData().remove(REALM_TAG);
        float next = RealmHealthPolicy.refreshed(health, oldMaximum, entity.getMaxHealth());
        if (next != health) {
            entity.setHealth(next);
        }
    }

    private static void remove(AttributeInstance attribute, ResourceLocation id) {
        if (attribute != null) {
            attribute.removeModifier(id);
        }
    }

    private static void applyHeartDefenseAttributes(LivingEntity entity, DefenseAttributes attributes) {
        RealmAttributeModifiers.replace(entity.getAttribute(Attributes.ARMOR), HEART_ARMOR, attributes.armor());
        RealmAttributeModifiers.replace(entity.getAttribute(Attributes.ARMOR_TOUGHNESS),
                HEART_ARMOR_TOUGHNESS, attributes.armorToughness());
        RealmAttributeModifiers.replace(entity.getAttribute(Attributes.KNOCKBACK_RESISTANCE),
                HEART_KNOCKBACK_RESISTANCE, attributes.knockbackResistance());
        RealmAttributeModifiers.replace(entity.getAttribute(ModStatsAttributes.PHYSICAL_RESISTANCE),
                HEART_PHYSICAL_RESISTANCE, attributes.physicalResistance());
    }

    public record AttackModifiers(double flat, double bonus, double multiplier) {}

    public static AttackModifiers attackModifiers(LivingEntity attacker) {
        return new AttackModifiers(value(attacker, ModStatsAttributes.DAMAGE_FLAT),
                value(attacker, ModStatsAttributes.DAMAGE_BONUS), value(attacker, ModStatsAttributes.DAMAGE_MULTIPLIER));
    }

    public static float outgoing(LivingEntity attacker, double base, double move) {
        return outgoing(attacker, base, move, attackModifiers(attacker));
    }

    public static float outgoing(LivingEntity attacker, double base, double move, AttackModifiers modifiers) {
        requireServer(attacker);
        DamageMath.Trace trace = DamageMath.calculate(base, modifiers.flat(), move,
                List.of(modifiers.bonus()), modifiers.multiplier(), StatsRules.bundled());
        OUTGOING.put(attacker, new Outgoing(attacker.level().getGameTime(), trace));
        return (float) trace.requestedDamage();
    }

    /** Associates outgoing coefficients with precisely this hurt call, including nested hits. */
    public static boolean hurt(LivingEntity attacker, Entity target, DamageSource source, float requestedDamage) {
        requireServer(attacker);
        Outgoing outgoing = OUTGOING.remove(attacker);
        Scope previous = ACTIVE.get();
        DamageMath.Trace calculation = outgoing != null && outgoing.tick() == attacker.level().getGameTime()
                ? outgoing.calculation() : null;
        Entity owner = CombatTargets.owner(target);
        int depth = owner instanceof LivingEntity living ? RealmArmorRuntime.containerDepth(living) + 1 : 0;
        ACTIVE.set(new Scope(owner, target, source, calculation, depth));
        try {
            return target.hurt(source, requestedDamage);
        } finally {
            if (previous == null) {
                ACTIVE.remove();
            } else {
                ACTIVE.set(previous);
            }
        }
    }

    /** 同一伤害容器只处理一次；只作用于可归属的攻击，不减坠落、窒息或环境伤害。 */
    private static void bodyDefense(LivingIncomingDamageEvent event) {
        LivingEntity target = event.getEntity();
        DamageSource source = event.getSource();
        LivingEntity attacker=source.getEntity() instanceof LivingEntity living?living:null;
        boolean tribulation=com.example.yuanxian.cultivation.tribulation.TribulationDamage.tribulation(source);
        if (target.level().isClientSide() || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || com.example.yuanxian.equipment.immortal.ArmorSetAbilities.settlement(source)
                || (attacker==null&&!tribulation) || attacker==target
                || BODY.containsKey(event.getContainer()) || !(event.getAmount()>0))return;
        Scope scope = ACTIVE.get();
        DamageMath.Trace trace = scope != null && scope.target() == target && scope.source() == source
                && scope.containerDepth() == RealmArmorRuntime.containerDepth(target) ? scope.calculation() : null;
        // 以主击实际损血为基数的火灵衍生伤害已经经历攻防，不能递归扣一次肉身防御。
        // 有独立 outgoing 收据的剑气/元素持续伤害仍按自己的攻击计算一次。
        if (trace == null && com.example.yuanxian.combat.runtime.CombatDamageService.isDerivedHit(target)
                && !source.is(com.example.yuanxian.cultivation.fate.HeavyHandRuntime.DAMAGE)) return;
        double attack;
        if (tribulation) attack=event.getContainer().getOriginalDamage();
        else if (trace != null) attack = trace.afterFlat() * (1 + trace.bonusSum());
        else if (attacker!=null && (source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK)
                || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO) || source.is(DamageTypes.STING)))
            attack = attacker.getAttribute(Attributes.ATTACK_DAMAGE) == null ? 0 : attacker.getAttributeValue(Attributes.ATTACK_DAMAGE);
        else attack = event.getAmount();
        if (!(attack > 0)) attack = event.getAmount();
        double defense = value(target, ModStatsAttributes.BODY_DEFENSE)
                + com.example.yuanxian.cultivation.fate.JingangRuntime.defense(target, source)
                + HeartTechniques.defenseExtra(target, source);
        var result = BodyDefense.calculate(attack, defense * SealCombat.bodyDefenseMultiplier(target),
                attacker == null ? 0 : value(attacker, ModStatsAttributes.DEFENSE_PENETRATION),
                attacker == null ? 0 : value(attacker, ModStatsAttributes.FLAT_DEFENSE_PENETRATION),
                CultivationStatsRules.bundled());
        double incoming = event.getAmount() * SealCombat.attributedWeaponMultiplier(target, source);
        float defended = (float) (incoming * result.retainedFraction());
        event.setAmount(defended);
        BODY.put(event.getContainer(), new DefenseTrace(result, incoming, defended));
    }

    public static double realmAttackAddition(LivingEntity entity) {
        return attackAddition(entity, REALM_ATTACK);
    }

    public static double heartAttackAddition(LivingEntity entity) {
        return attackAddition(entity, HEART_ATTACK);
    }

    private static double attackAddition(LivingEntity entity, ResourceLocation id) {
        var attribute = entity.getAttribute(Attributes.ATTACK_DAMAGE);
        var modifier = attribute == null ? null : attribute.getModifier(id);
        return modifier == null ? 0 : modifier.amount();
    }

    private static void beforeDamage(LivingDamageEvent.Pre event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide()) {
            return;
        }
        DamageSource source = event.getSource();
        Optional<DamageType> type = mappedType(source);
        double postVanilla = event.getNewDamage();
        DamageMath.Mitigation mitigation = null;
        double convertedShare = 0;
        double recollected = 0;
        if (type.isPresent()) {
            double penetration = source.getEntity() instanceof LivingEntity attacker
                    ? selectedPenetration(type.get(), attribute -> value(attacker, attribute)) : 0;
            double resistance = value(target, resistance(type.get()));
            if (type.get() == DamageType.PHYSICAL) resistance += SealCombat.physicalResistance(target);
            DamageType channel = type.get();
            double requested = Math.max(0, postVanilla)
                    * InnateGearCombat.incomingBoost(target, source, channel)
                    * InnateGearCombat.outputFactor(target, source, channel);
            double fire = InnateGearCombat.conversion(target, source, channel, DamageType.FIRE);
            double metal = InnateGearCombat.conversion(target, source, channel, DamageType.METAL);
            double elemental = fire + metal;
            double bonus = InnateGearCombat.resistance(target, channel);
            mitigation = DamageMath.mitigate(requested * (1 - elemental),
                    boundedResistance(resistance + bonus), penetration, StatsRules.bundled());
            double fireDamage = innateElementDamage(target, source, DamageType.FIRE, requested * fire);
            double metalDamage = innateElementDamage(target, source, DamageType.METAL, requested * metal);
            double total = mitigation.damage() + fireDamage + metalDamage;
            convertedShare = total > 0 ? (fireDamage + metalDamage) / total : 0;
            recollected = Math.max(0, DamageMath.mitigate(requested * (1 - elemental),
                    boundedResistance(resistance + bonus - InnateGearCombat.memoryResistance(target, channel)), penetration, StatsRules.bundled()).damage() - mitigation.damage());
            event.setNewDamage((float) total);
        }
        InnateGearCombat.entered(event, type.orElse(null), convertedShare, recollected);
        Scope scope = ACTIVE.get();
        DamageMath.Trace calculation = scope != null && scope.target() == target && scope.source() == source
                && scope.containerDepth() == RealmArmorRuntime.containerDepth(target)
                ? scope.calculation() : null;
        RealmArmorRuntime.ArmorTrace armor = RealmArmorRuntime.take(event.getContainer());
        if (armor != null) {
            armor = armor.completed(armor.damageAtArmor() - event.getContainer().getReduction(DamageContainer.Reduction.ARMOR));
        }
        DamageTrace trace = new DamageTrace(target.level().getGameTime(),
                source.typeHolder().unwrapKey().map(key -> key.location().toString()).orElse("unregistered"),
                type.map(DamageType::id).orElse("untouched"), calculation, event.getOriginalDamage(),
                postVanilla, event.getNewDamage(), mitigation, null, null, null,
                target.getHealth(), null, StatsRules.bundled().ruleHash(), armor, BODY.remove(event.getContainer()));
        INCOMING.put(event.getContainer(), trace);
        LAST_DAMAGE.put(target, trace);
    }
    private static double innateElementDamage(LivingEntity target, DamageSource source, DamageType type, double damage) {
        if (damage <= 0) return 0;
        double penetration = source.getEntity() instanceof LivingEntity owner
                ? selectedPenetration(type, attribute -> value(owner, attribute)) : 0;
        double resistance = value(target, resistance(type)) + InnateGearCombat.resistance(target, type);
        return DamageMath.mitigate(damage, boundedResistance(resistance), penetration, StatsRules.bundled()).damage();
    }
    private static double boundedResistance(double value) {
        var limits = StatsRules.bundled().limits();
        return Math.clamp(value, limits.minResistance(), limits.maxResistance());
    }

    private static void afterDamage(LivingDamageEvent.Post event) {
        if (event.getEntity().level().isClientSide()) {
            return;
        }
        var container = RealmArmorRuntime.currentContainer(event.getEntity());
        DamageTrace trace = INCOMING.remove(container);
        com.example.yuanxian.cultivation.growth.TechniqueGrowthRuntime.damageReceipt(event.getEntity(), event.getSource(),
                trace == null ? event.getNewDamage() > 0 : event.getEntity().getHealth() < trace.healthBefore(),
                event.getReduction(net.neoforged.neoforge.common.damagesource.DamageContainer.Reduction.ABSORPTION) > 0);
        if (trace == null) {
            return;
        }
        float healthAfter = event.getEntity().getHealth();
        double loss = Math.max(0, trace.healthBefore() - healthAfter);
        if (loss > 0 && event.getSource().getEntity() instanceof ServerPlayer player) {
            Scope scope = ACTIVE.get();
            Entity contact = scope != null && scope.target() == event.getEntity() && scope.source() == event.getSource()
                    && scope.containerDepth() == RealmArmorRuntime.containerDepth(event.getEntity())
                    ? scope.contact() : event.getEntity();
            CombatDamageService.showLoss(player, event.getEntity(), contact, event.getSource(), (float) loss);
            com.example.yuanxian.cultivation.fate.CompanionSwordRuntime.damage(player, event.getEntity(), event.getSource(), loss);
            if (event.getEntity() instanceof FinalBossEntity boss) boss.received(event.getSource(), (float) loss);
        }
        LAST_DAMAGE.put(event.getEntity(), new DamageTrace(trace.tick(), trace.sourceId(), trace.type(),
                trace.outgoing(), trace.requestedDamage(), trace.postVanilla(), trace.afterResistance(),
                trace.mitigation(), (double) event.getReduction(
                        net.neoforged.neoforge.common.damagesource.DamageContainer.Reduction.ABSORPTION),
                (double) event.getNewDamage(), loss,
                trace.healthBefore(), (double) healthAfter, trace.ruleHash(), trace.armor(), trace.bodyDefense()));
        com.example.yuanxian.equipment.immortal.ArmorSetCombat.received(event.getEntity(), event.getSource(),
                Math.min(event.getNewDamage(), trace.healthBefore() - healthAfter));
        HeartTechniques.afterHealthLoss(event.getEntity(), event.getSource(), trace.healthBefore(), healthAfter);
        InnateGearCombat.accepted(container, event);
    }

    /** Only explicitly mapped attack/fire sources participate; environmental/unknown damage does not. */
    public static Optional<DamageType> mappedType(DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return Optional.empty();
        }
        if (com.example.yuanxian.cultivation.tribulation.TribulationDamage.tribulation(source)
                || source.is(com.example.yuanxian.cultivation.fate.HeavyHandRuntime.DAMAGE)
                || source.is(com.example.yuanxian.cultivation.fate.CompanionSwordRuntime.DAMAGE)) return Optional.of(DamageType.PHYSICAL);
        var elemental = com.example.yuanxian.combat.elemental.ElementalRules.type(source);
        if(elemental.isPresent()) return elemental;
        if (source.is(DamageTypeTags.IS_FIRE)) {
            return Optional.of(DamageType.FIRE);
        }
        if (source.is(DamageTypeTags.IS_PLAYER_ATTACK) || source.is(DamageTypeTags.IS_PROJECTILE)
                || source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK)
                || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO) || source.is(DamageTypes.STING)) {
            return Optional.of(DamageType.PHYSICAL);
        }
        return Optional.empty();
    }

    public static Holder<Attribute> resistance(DamageType type) {
        return switch (type) {
            case PHYSICAL -> ModStatsAttributes.PHYSICAL_RESISTANCE;
            case METAL -> ModStatsAttributes.METAL_RESISTANCE;
            case WOOD -> ModStatsAttributes.WOOD_RESISTANCE;
            case WATER -> ModStatsAttributes.WATER_RESISTANCE;
            case FIRE -> ModStatsAttributes.FIRE_RESISTANCE;
            case EARTH -> ModStatsAttributes.EARTH_RESISTANCE;
        };
    }

    public static Holder<Attribute> penetration(DamageType type) {
        return switch (type) {
            case PHYSICAL -> ModStatsAttributes.PHYSICAL_RESISTANCE_PENETRATION;
            case METAL -> ModStatsAttributes.METAL_RESISTANCE_PENETRATION;
            case WOOD -> ModStatsAttributes.WOOD_RESISTANCE_PENETRATION;
            case WATER -> ModStatsAttributes.WATER_RESISTANCE_PENETRATION;
            case FIRE -> ModStatsAttributes.FIRE_RESISTANCE_PENETRATION;
            case EARTH -> ModStatsAttributes.EARTH_RESISTANCE_PENETRATION;
        };
    }

    static double selectedPenetration(DamageType type, ToDoubleFunction<Holder<Attribute>> reader) {
        return reader.applyAsDouble(penetration(type));
    }

    public static double value(LivingEntity entity, Holder<Attribute> attribute) {
        AttributeInstance instance = entity.getAttribute(attribute);
        return instance == null ? attribute.value().getDefaultValue() : instance.getValue();
    }

    public static Optional<DamageTrace> lastTrace(LivingEntity entity) {
        return Optional.ofNullable(LAST_DAMAGE.get(entity));
    }

    public static Map<String, Object> info(LivingEntity entity) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("entityId", entity.getUUID().toString());
        result.put("entityType", net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString());
        result.put("health", entity.getHealth());
        result.put("maxHealth", entity.getMaxHealth());
        AttributeInstance attack = entity.getAttribute(Attributes.ATTACK_DAMAGE);
        result.put("attack", attack == null ? null : attack.getValue());
        CompoundTag assignment = entity.getPersistentData().getCompound(REALM_TAG);
        result.put("realm", assignment.isEmpty() ? "unassigned" : assignment.getString("realm"));
        result.put("stage", assignment.isEmpty() ? null : assignment.getInt("stage"));
        result.put("growthModel", "additive");
        com.example.yuanxian.exploration.boss.BossRuntime.profile(entity).ifPresent(profile -> {
            result.put("foundationQuality", profile.growth().foundation());
            result.put("goldenCoreQuality", profile.growth().goldenCore());
            result.put("nascentSoulQuality", profile.growth().nascentSoul());
        });
        if (entity instanceof ServerPlayer player) {
            var p = CultivationService.getProfile(player);
            result.put("foundationQuality", p.foundationQuality());
            result.put("goldenCoreQuality", p.goldenCoreQuality());
            result.put("body", com.example.yuanxian.cultivation.CultivationStats.find(p).orElse(null));
            result.put("spiritualPowerCap", CultivationService.spiritualPowerCap(player));
        }
        if (entity instanceof com.example.yuanxian.entity.npc.NpcEntity npc) {
            result.put("prodigy", npc.prodigy());
            result.put("fates", npc.innateFates());
            result.put("foundationQuality", npc.foundationQuality());
            result.put("goldenCoreQuality", npc.goldenCoreQuality());
            result.put("spiritualPower", com.example.yuanxian.entity.npc.NpcCultivationRuntime.current(npc));
            result.put("spiritualPowerCap", com.example.yuanxian.entity.npc.NpcCultivationRuntime.cap(npc));
        }
        Map<String, Double> attributes = new LinkedHashMap<>();
        for (var attribute : ModStatsAttributes.ALL) {
            attributes.put(attribute.getId().toString(), value(entity, attribute));
        }
        result.put("attributes", attributes);
        Map<String, Object> sources = new LinkedHashMap<>();
        sources.put("max_health", attributeBreakdown(entity, Attributes.MAX_HEALTH));
        sources.put("attack_damage", attributeBreakdown(entity, Attributes.ATTACK_DAMAGE));
        sources.put("armor", attributeBreakdown(entity, Attributes.ARMOR));
        sources.put("armor_toughness", attributeBreakdown(entity, Attributes.ARMOR_TOUGHNESS));
        sources.put("movement_speed", attributeBreakdown(entity, Attributes.MOVEMENT_SPEED));
        sources.put("knockback_resistance", attributeBreakdown(entity, Attributes.KNOCKBACK_RESISTANCE));
        for (var attribute : ModStatsAttributes.ALL) {
            sources.put(attribute.getId().toString(), attributeBreakdown(entity, attribute));
        }
        result.put("sources", sources);
        result.put("ruleHash", StatsRules.bundled().ruleHash());
        return result;
    }

    /** Read-only source identities make realm, equipment and temporary contributions distinguishable. */
    private static Map<String, Object> attributeBreakdown(LivingEntity entity, Holder<Attribute> type) {
        AttributeInstance attribute = entity.getAttribute(type);
        if (attribute == null) return Map.of("available", false);
        var modifiers = attribute.getModifiers().stream()
                .sorted(java.util.Comparator.comparing(modifier -> modifier.id().toString()))
                .limit(32)
                .map(modifier -> Map.<String, Object>of("id", modifier.id().toString(),
                        "amount", modifier.amount(), "operation", modifier.operation().name()))
                .toList();
        return Map.of("base", attribute.getBaseValue(), "effective", attribute.getValue(),
                "modifiers", modifiers, "modifierCount", attribute.getModifiers().size());
    }

    private static void requireServer(LivingEntity entity) {
        if (entity.level().isClientSide()) {
            throw new IllegalStateException("Stats mutation and outgoing calculation are server-owned");
        }
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("yuanxian", path);
    }

    private record Outgoing(long tick, DamageMath.Trace calculation) {}
    private record Scope(Entity target, Entity contact, DamageSource source, DamageMath.Trace calculation, int containerDepth) {}

    public record DefenseTrace(BodyDefense.Result calculation, double incoming, double afterDefense) {}

    public record DamageTrace(long tick, String sourceId, String type, DamageMath.Trace outgoing,
                              double requestedDamage, double postVanilla, double afterResistance,
                              DamageMath.Mitigation mitigation, Double absorptionReduction,
                              Double appliedToHealth, Double actualHealthLoss,
                              double healthBefore, Double healthAfter, String ruleHash,
                              RealmArmorRuntime.ArmorTrace armor, DefenseTrace bodyDefense) {}
}
