package com.example.yuanxian.entity.npc;

import com.example.yuanxian.aptitude.AptitudeRules;
import com.example.yuanxian.aptitude.AptitudeRuntime;
import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.runtime.CombatDodgeService;
import com.example.yuanxian.combat.runtime.CombatGuardService;
import com.example.yuanxian.combat.runtime.CombatReactionService;
import com.example.yuanxian.combat.runtime.PoiseRules;
import com.example.yuanxian.entity.beast.BeastEntity;
import com.example.yuanxian.entity.tactics.TacticalRules;
import com.example.yuanxian.combat.definition.CombatStyles;
import com.example.yuanxian.combat.runtime.CombatCaster;
import com.example.yuanxian.combat.session.CombatSessionManager;
import com.example.yuanxian.combat.session.CombatArtActions;
import com.example.yuanxian.combat.session.CombatSkillActions;
import com.example.yuanxian.cultivation.*;
import com.example.yuanxian.cultivation.data.*;
import com.example.yuanxian.cultivation.data.HeartMethod.Slot;
import com.example.yuanxian.cultivation.fate.ability.FateAbilityDefinition;
import com.example.yuanxian.cultivation.growth.*;
import com.example.yuanxian.cultivation.technique.HeartTechniques;
import com.example.yuanxian.cultivation.technique.TechniqueRequirementEvaluator;
import com.example.yuanxian.sim.cultivation.NpcHeartLoadout;
import com.example.yuanxian.sim.runtime.WorldSimRuntime;
import com.example.yuanxian.stats.RealmKey;
import com.example.yuanxian.stats.StatsRules;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;

/** 普通测试 NPC 的学习配置；技能动作由正式 CombatSessionManager 推进。 */
public final class NpcSkillRuntime {
    private static final String TAG = "yuanxian:npc_skills", CDS = "yuanxian:npc_skill_cooldowns";
    private static final Map<NpcEntity, NpcSkillLoadout> CACHE = new WeakHashMap<>();
    private static final Map<NpcEntity, Optional<ResourceLocation>> DEFENSE = new WeakHashMap<>();
    private NpcSkillRuntime() { }
    public static NpcSkillLoadout get(NpcEntity npc) {
        if (npc.isLedgerAvatar()) {
            var manuals = new LinkedHashMap<String, Boolean>();
            WorldSimRuntime.sim().ifPresent(sim -> {
                for (String study : sim.mentorship().studied(npc.ledgerPersonId())) manuals.put(study, true);
                sim.npcPurchasedManuals(npc.ledgerPersonId()).forEach(manuals::putIfAbsent);
            });
            var learned = new ArrayList<NpcSkillLoadout.Learned>();
            manuals.forEach((id, studied) -> {
                if (!studied || learned.size() >= NpcSkillLoadout.LIMIT) return;
                var definition = ModCultivationRegistries.technique(npc.registryAccess(), ResourceLocation.parse(id)).orElse(null);
                if (definition == null) return;
                boolean automatic = definition.category() == TechniqueCategory.ACTIVE
                        || definition.category() == TechniqueCategory.MOVEMENT;
                learned.add(new NpcSkillLoadout.Learned(id, 0, automatic, 0));
            });
            // 命簿中实际研读过的功法优先。基础身法随当前境界读取，不改写人物的购买记录。
            addTraining(npc, learned);
            return new NpcSkillLoadout("", "", learned);
        }
        if (npc instanceof CultivatorEntity && !npc.getPersistentData().contains(TAG) && !npc.testConfigured) {
            var learned = new ArrayList<NpcSkillLoadout.Learned>();
            addTraining(npc, learned);
            return new NpcSkillLoadout("", "", learned);
        }
        return CACHE.computeIfAbsent(npc, n -> n.getPersistentData().contains(TAG)
                ? NpcSkillLoadout.parse(n.getPersistentData().getString(TAG)) : NpcSkillLoadout.EMPTY);
    }

    private static void addTraining(NpcEntity npc, List<NpcSkillLoadout.Learned> learned) {
        var realm = StatsRuntime.assignedRealm(npc).map(RealmKey::realmId).orElse("");
        for (String id : NpcCombatRules.get().defenseTraining().getOrDefault(realm, List.of())) {
            if (learned.size() == NpcSkillLoadout.LIMIT || learned.stream().anyMatch(row -> row.id().equals(id))) continue;
            learned.add(new NpcSkillLoadout.Learned(id, 0, true, 1));
        }
    }
    public static RealmDefinition realm(NpcEntity npc, ResourceLocation id) {
        var registered = npc.registryAccess().registryOrThrow(ModCultivationRegistries.REALMS).get(id);
        if (registered != null) return registered;
        var numerical = StatsRules.bundled().realms().stream().filter(r -> r.id().equals(id.toString())).findFirst().orElse(null);
        if (numerical == null) return null;
        var stages = new ArrayList<RealmStageDefinition>();
        for (int i = 0; i < numerical.stages(); i++) stages.add(new RealmStageDefinition(
                ResourceLocation.parse(id + "_stage_" + i), "cultivation.realm." + id.getPath(), i));
        return new RealmDefinition("cultivation.realm." + id.getPath(), numerical.order() + 1, Integer.MAX_VALUE, stages, Optional.empty());
    }
    public static CultivationProfile profile(NpcEntity npc) {
        var key = StatsRuntime.assignedRealm(npc).orElse(new RealmKey("yuanxian:mortal", 1));
        return profile(npc, key, get(npc));
    }

    static CultivationProfile profile(NpcEntity npc, RealmKey key, NpcSkillLoadout state) {
        var realmId = ResourceLocation.parse(key.realmId());
        var root = new LinkedHashMap<ResourceLocation, Integer>();
        for (String id : AptitudeRules.get().elements()) root.put(ResourceLocation.parse("yuanxian:" + id), AptitudeRuntime.score(npc, id));
        var learned = new LinkedHashMap<ResourceLocation, TechniqueProgress>();
        for (var row : state.learned()) if (ModCultivationRegistries.technique(npc.registryAccess(), ResourceLocation.parse(row.id())).isPresent())
            learned.put(ResourceLocation.parse(row.id()), new TechniqueProgress(row.mastery()));
        var ledger = npc.isLedgerAvatar()
                ? WorldSimRuntime.sim().flatMap(s -> s.npcHearts(npc.ledgerPersonId())).orElse(NpcHeartLoadout.EMPTY)
                : NpcHeartLoadout.EMPTY;
        for (String id : ledger.learned()) {
            var keyId = ResourceLocation.fromNamespaceAndPath("yuanxian", id);
            if (ModCultivationRegistries.technique(npc.registryAccess(), keyId).isPresent()) learned.put(keyId, TechniqueProgress.ZERO);
        }
        var base = new CultivationProfile(CultivationProfile.CURRENT_SCHEMA_VERSION, realmId,
                realm(npc, realmId).stages().get(key.stage()).id(), 0, 0, NpcCultivationRuntime.current(npc),
                CultivationProfile.DEFAULT_SPIRITUAL_AFFINITY, 0, 0, Optional.of(new SpiritualRoot(root)), learned,
                Optional.empty(),
                npc.foundationQuality(), npc.goldenCoreQuality());
        for (var slot : Slot.values()) {
            String id = npc.isLedgerAvatar() ? ledger.equipped(slot.getSerializedName()) : state.equipped(slot);
            if (id.isEmpty()) continue;
            ResourceLocation equipped = npc.isLedgerAvatar()
                    ? ResourceLocation.fromNamespaceAndPath("yuanxian", id) : ResourceLocation.parse(id);
            var definition = ModCultivationRegistries.technique(npc.registryAccess(), equipped).orElse(null);
            if (!learned.containsKey(equipped) || definition == null || !definition.isCore()
                    || HeartTechniques.slot(definition) != slot) continue;
            // 正式人物的装备资格在命簿换心法时结算，化身与命簿灵力容量使用同一份结果。
            if (!npc.isLedgerAvatar() && !TechniqueRequirementEvaluator.evaluate(base, definition, idKey -> realm(npc, idKey)).satisfied())
                continue;
            base = slot == Slot.SPIRIT
                    ? base.withActiveCoreTechnique(equipped) : base.withCombatHeart(slot, equipped);
        }
        return base;
    }

    public static boolean executable(ResourceLocation id, TechniqueDefinition technique) {
        if (FateAbilityDefinition.find(id).isPresent()) return true;
        if (technique == null) return false;
        return switch (technique.category()) {
            case CORE, BODY -> true;
            case MOVEMENT -> !com.example.yuanxian.combat.runtime.AirMovementRules.isManual(id);
            case ACTIVE -> technique.effects().flatMap(TechniqueEffects::active).filter(a ->
                    ArtDefinition.find(a.skill()).filter(art -> !art.family().equals("legacy")).isPresent()
                            || CombatStyles.bundled().skill(a.skill()).isPresent()).isPresent();
        };
    }
    public static void validate(NpcEntity npc, NpcSkillLoadout state) {
        if (npc.isLedgerAvatar() || com.example.yuanxian.item.TestUnitRuntime.relations(npc) == null)
            throw new IllegalArgumentException("技能编辑仅用于取物器生成的普通 NPC");
        if (!state.weapon().isEmpty()) {
            var item = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(state.weapon())).orElseThrow(
                    () -> new IllegalArgumentException("武器不存在"));
            if (CombatStyles.bundled().weapon(new ItemStack(item)).isEmpty()) throw new IllegalArgumentException("此物品没有战斗招式");
        }
        for (var row : state.learned()) {
            var id = ResourceLocation.parse(row.id());
            var technique = ModCultivationRegistries.technique(npc.registryAccess(), id).orElse(null);
            var fate = FateAbilityDefinition.find(id).orElse(null);
            if (technique == null && fate == null) throw new IllegalArgumentException("功法或技能不存在：" + id);
            if (fate != null && !fate.granted(com.example.yuanxian.cultivation.fate.FateService.state(npc), npc.registryAccess()))
                throw new IllegalArgumentException("尚未拥有此技能要求的天赋：" + fate.name());
            if (row.automatic() && (!executable(id, technique) || technique != null
                    && technique.category() != TechniqueCategory.ACTIVE && technique.category() != TechniqueCategory.MOVEMENT))
                throw new IllegalArgumentException("这门功法没有 NPC 主动施放入口：" + id);
        }
        var key = StatsRuntime.assignedRealm(npc).orElseThrow();
        var candidate = profile(npc, key, state);
        for (var slot : Slot.values()) {
            if (!state.equipped(slot).isEmpty() && candidate.equippedHeart(slot).isEmpty())
                throw new IllegalArgumentException(slot.title() + "栏的心法不符合境界、资质或栏位条件");
        }
    }
    public static void configure(NpcEntity npc, NpcSkillLoadout state) {
        validate(npc, state);
        apply(npc, state);
    }

    /** Wild births own this one-time state; the test editor still uses its original authorization. */
    static void initializeWild(NpcEntity npc) {
        if (npc.getPersistentData().contains(TAG)) return;
        apply(npc, EvilCultivatorTechniques.birthLoadout(npc));
        npc.spiritualPower = NpcCultivationRuntime.cap(npc);
        npc.setHealth(npc.getMaxHealth());
    }

    private static void apply(NpcEntity npc, NpcSkillLoadout state) {
        CombatSessionManager.interruptNpc(npc, com.example.yuanxian.combat.session.CombatStopReason.DISALLOWED, true);
        com.example.yuanxian.combat.runtime.CombatDodgeService.clear(npc.getUUID());
        clearBody(npc, get(npc));
        CACHE.put(npc, state); npc.getPersistentData().putString(TAG, state.json());
        if (!state.weapon().isEmpty() && !BuiltInRegistries.ITEM.getKey(npc.getMainHandItem().getItem()).toString().equals(state.weapon())) {
            npc.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(state.weapon()))));
            npc.setDropChance(EquipmentSlot.MAINHAND, 0);
        }
        refreshBody(npc);
        StatsRuntime.applyHeartModifiers(npc);
        NpcCultivationRuntime.clamp(npc);
    }
    private static ResourceLocation modifier(String id) {
        var key = ResourceLocation.parse(id); return ResourceLocation.parse("yuanxian:npc_technique/" + key.getNamespace() + "/" + key.getPath());
    }
    private static void clearBody(NpcEntity npc, NpcSkillLoadout state) {
        for (var row : state.learned()) for (var attribute : BuiltInRegistries.ATTRIBUTE.holders().toList()) {
            var value = npc.getAttribute(attribute); if (value != null) value.removeModifier(modifier(row.id()));
        }
    }
    public static void refreshBody(NpcEntity npc) {
        clearBody(npc, get(npc));
        for (var row : get(npc).learned()) {
            var def = ModCultivationRegistries.technique(npc.registryAccess(), ResourceLocation.parse(row.id())).orElse(null);
            if (def == null || !CombatCaster.eligible(npc, def)) continue;
            def.effects().flatMap(TechniqueEffects::body).ifPresent(body -> body.attributes().forEach((id, value) -> {
                var holder = BuiltInRegistries.ATTRIBUTE.getHolder(id).orElse(null);
                var attribute = holder == null ? null : npc.getAttribute(holder);
                if (attribute != null) attribute.addPermanentModifier(new AttributeModifier(modifier(row.id()), value, AttributeModifier.Operation.ADD_VALUE));
            }));
        }
        if (npc.getHealth() > npc.getMaxHealth()) npc.setHealth(npc.getMaxHealth());
    }
    public static boolean poised(NpcEntity npc) {
        return get(npc).learned().stream().map(row -> ModCultivationRegistries.technique(npc.registryAccess(), ResourceLocation.parse(row.id())).orElse(null))
                .filter(Objects::nonNull).filter(def -> CombatCaster.eligible(npc, def))
                .flatMap(def -> def.effects().flatMap(TechniqueEffects::body).stream()).anyMatch(body -> body.staggerResistance() > 0);
    }
    public static int multiplier(NpcEntity npc, ResourceLocation id, TechniqueGrowthRules.Effect effect) {
        return TechniqueGrowth.multiplier(TechniqueGrowthRules.bundled(), id, profile(npc), effect);
    }
    public static void hit(NpcEntity npc, ResourceLocation id) {
        var spec=TechniqueGrowthRules.bundled().find(id).orElse(null);
        award(npc,id,spec==null?TechniqueGrowthRules.bundled().defaultActiveHitGain():spec.hitGain());
    }
    public static void award(NpcEntity npc, ResourceLocation id, long amount) {
        if (npc.isLedgerAvatar() || !NpcCombatRuntime.canAct(npc)
                || npc instanceof CultivatorEntity && !npc.getPersistentData().contains(TAG)) return;
        var old = get(npc);
        var rows = new ArrayList<NpcSkillLoadout.Learned>();
        for (var row : old.learned()) {
            if (!row.id().equals(id.toString())) { rows.add(row); continue; }
            var progress = new TechniqueProgress(row.mastery());
            var spec = TechniqueGrowthRules.bundled().find(id).orElse(null);
            var next = spec == null ? new TechniqueProgress(row.mastery() + Math.min(amount,Long.MAX_VALUE-row.mastery()))
                    : TechniqueGrowth.gain(spec,progress,amount);
            rows.add(new NpcSkillLoadout.Learned(row.id(),next.masteryPoints(),row.automatic(),row.priority()));
        }
        var next = new NpcSkillLoadout(old.weapon(), old.core(), old.attack(), old.defense(), rows);
        CACHE.put(npc,next);npc.getPersistentData().putString(TAG,next.json());
    }
    public static void cooldown(NpcEntity npc, ResourceLocation id, long until) {
        var tag = npc.getPersistentData().getCompound(CDS); tag.putLong(id.toString(), until); npc.getPersistentData().put(CDS, tag);
    }
    static Map<String, Long> activeCooldowns(NpcEntity npc) {
        var tag = npc.getPersistentData().getCompound(CDS);
        if (tag.isEmpty()) return Map.of();
        var result = new java.util.TreeMap<String, Long>();
        long now = npc.level().getGameTime();
        for (String key : tag.getAllKeys()) {
            long until = tag.getLong(key);
            if (until > now) result.put(key, until);
        }
        return result;
    }

    static void restoreCooldowns(NpcEntity npc, Map<String, Long> cooldowns) {
        var tag = new net.minecraft.nbt.CompoundTag();
        cooldowns.forEach(tag::putLong);
        npc.getPersistentData().put(CDS, tag);
    }
    public static int cooldown(NpcEntity npc, ResourceLocation id) {
        return (int) Math.clamp(npc.getPersistentData().getCompound(CDS).getLong(id.toString()) - npc.level().getGameTime(), 0, Integer.MAX_VALUE);
    }
    public static boolean charging(NpcEntity npc) { return CombatSessionManager.charging(npc); }
    static double range(ArtDefinition art) {
        return art.realmRange().or(() -> art.elemental().map(e -> e.range())).orElseGet(()->art.lock().map(l->l.range())
                .orElseGet(()->art.phases().stream().mapToDouble(p->p.reach()+p.stepDistance()).max().orElse(0)));
    }
    static boolean airSpell(ArtDefinition art) {
        return art.elemental().filter(spell -> spell.role().equals("basic")
                && switch (spell.element()) {
                    case METAL, WATER, EARTH -> true;
                    default -> false;
                }).isPresent();
    }

    static boolean readyArt(NpcEntity npc, ArtDefinition art, long reserve) {
        return !npc.tactics().waitingForArt() && (!art.requiresGround() || npc.onGround())
                && CombatArtActions.cooldownRemaining(npc, art) == 0
                && CombatArtActions.authorized(npc, art)
                && NpcCultivationRuntime.current(npc) >= reserve + CombatArtActions.cost(npc, art);
    }

    static ArtDefinition rangedSpell(NpcEntity npc, boolean airOnly, long reserve) {
        for (var row : get(npc).automatic()) {
            var art = ArtDefinition.find(ResourceLocation.parse(row.id())).orElse(null);
            if (art == null || art.elemental().isEmpty()) continue;
            var spell = art.elemental().get();
            if (spell.utility() || spell.casterCentered() || airOnly && (!airSpell(art) || art.requiresGround())) continue;
            if (readyArt(npc, art, reserve)) return art;
        }
        return null;
    }

    private static boolean readyOffense(NpcEntity npc, LivingEntity target, NpcSkillLoadout.Learned row) {
        var id = ResourceLocation.parse(row.id());
        var fate = FateAbilityDefinition.find(id).orElse(null);
        if (fate != null) return npc.distanceToSqr(target) <= fate.radius() * fate.radius()
                && com.example.yuanxian.cultivation.fate.ability.FateAbilityRuntime.available(npc,id)
                && com.example.yuanxian.cultivation.fate.ability.FateAbilityRuntime.cooldownRemaining(npc,id) == 0
                && NpcCultivationRuntime.current(npc) >= com.example.yuanxian.cultivation.fate.ability.FateAbilityRuntime.cost(npc,id);
        if (npc.tactics().waitingForArt() || !npc.hasLineOfSight(target)) return false;
        var def = ModCultivationRegistries.technique(npc.registryAccess(),id).orElse(null);
        if (def == null || def.category() != TechniqueCategory.ACTIVE || !CombatCaster.eligible(npc,def)) return false;
        var active = def.effects().flatMap(TechniqueEffects::active).orElse(null);
        if (active == null) return false;
        var art = ArtDefinition.find(active.skill()).orElse(null);
        if (art != null) {
            if (!readyArt(npc, art, 0)) return false;
            var spell = art.elemental().orElse(null);
            if (spell != null && spell.role().equals("escape")) return npc.tactics().wantsTravel(spell, target);
            if (spell != null && !spell.casterCentered() && !com.example.yuanxian.combat.runtime.CombatTargetLock.clear(
                    npc, npc.getEyePosition(), target.getBoundingBox().getCenter())) return false;
            double reach = spell == null ? range(art) : spell.grown(TechniqueCombatGrowth.of(npc, art.id())).range();
            return npc.distanceToSqr(target) <= reach * reach;
        }
        var choice = CombatSkillActions.choice(npc,id).orElse(null);
        return choice != null && cooldown(npc,id) == 0
                && npc.distanceToSqr(target) <= choice.skill().range(255) * choice.skill().range(255)
                && NpcCultivationRuntime.current(npc) >= com.example.yuanxian.equipment.traits.InnateGearCombat.artCost(npc,
                    TechniqueGrowth.cost(choice.skill().qiCost(choice.baseCost(),255),multiplier(npc,id,TechniqueGrowthRules.Effect.QI_COST)));
    }

    public static boolean hasReadyOffense(NpcEntity npc, LivingEntity target) {
        return get(npc).automatic().stream().anyMatch(row -> readyOffense(npc, target, row));
    }
    /** 同一个身体只启用优先级最高的一门合格闪身，不能换下一本绕过间隔。 */
    private static ResourceLocation selectedDodge(NpcEntity npc) {
        for (var row : get(npc).automatic()) {
            var id = ResourceLocation.parse(row.id());
            var definition = ModCultivationRegistries.technique(npc.registryAccess(), id).orElse(null);
            if (definition != null && definition.effects().flatMap(TechniqueEffects::movement).isPresent()
                    && CombatDodgeService.currentChoice(npc, id).isPresent()) return id;
        }
        return null;
    }

    static void recoverFromStun(NpcEntity npc) {
        if (!CombatReactionService.isStunned(npc) || npc.getTarget() == null || npc.tactics().airborne()) return;
        var id = selectedDodge(npc);
        if (id != null && CombatDodgeService.rescueReady(npc, id))
            npc.tactics().evade(npc.getTarget(), id, null);
    }

    static boolean defend(NpcEntity npc, LivingEntity target) {
        int window = NpcCombatRules.get().decisionTicks();
        boolean plain = !(target instanceof BeastEntity || target instanceof NpcEntity || target instanceof net.minecraft.world.entity.player.Player);
        // 普通怪物出手很密。伤得不重时不为它打断自己的招式，只在收招的间隙招架。
        if (plain && CombatSessionManager.hasAction(npc) && npc.getHealth() > npc.getMaxHealth() / 2) {
            CombatGuardService.clear(npc.getUUID());
            return false;
        }
        boolean attack = target instanceof BeastEntity beast
                ? beast.getTarget() == npc && beast.strikeNear(window)
                : plain ? npc.meleeNear(target, window) : CombatSessionManager.strikeNear(target, npc, window);
        var shot = attack ? null : npc.level().getEntitiesOfClass(net.minecraft.world.entity.projectile.Projectile.class,
                npc.getBoundingBox().inflate(NpcCombatRules.get().escapeDistance()), projectile ->
                        projectile.getOwner() == target && projectile.getDeltaMovement().lengthSqr() > 0
                                && npc.getBoundingBox().inflate(projectile.getBbWidth() / 2)
                                .clip(projectile.position(), projectile.position().add(
                                        projectile.getDeltaMovement().scale(window))).isPresent()).stream()
                .min(Comparator.comparingDouble(p -> p.distanceToSqr(npc))).orElse(null);
        if (!attack && shot == null || !npc.hasLineOfSight(target)) {
            CombatGuardService.clear(npc.getUUID());
            return false;
        }
        boolean heavy = target instanceof BeastEntity beast
                ? beast.shownMove().filter(move -> move.windupTicks() >= PoiseRules.get().heavyWindup()).isPresent()
                : CombatSessionManager.windup(target) >= PoiseRules.get().heavyWindup();
        var guard = CombatGuardService.currentChoice(npc).orElse(null);
        boolean casting = CombatSessionManager.hasAction(npc) || charging(npc);
        long now = npc.level().getGameTime();
        // 自己已经出手时，不为轻招收招。伤势过半才收招自保，两次之间隔开一段，避免一直被压着防守。
        if (casting && !heavy) {
            if (npc.getHealth() > npc.getMaxHealth() / 2 || now < npc.nextDefense) {
                if (guard != null && guard.effect().casting()) CombatGuardService.press(npc);
                else CombatGuardService.clear(npc.getUUID());
                return false;
            }
            npc.nextDefense = now + NpcCombatRules.get().defenseGap();
        }
        boolean side = target.position().subtract(npc.position()).dot(npc.getLookAngle()) <= 0;
        boolean preferDodge = heavy || side || guard == null || casting && !guard.effect().casting()
                || npc.getHealth() / npc.getMaxHealth() <= NpcCombatRules.get().retreatFraction();
        if (!casting) aim(npc, target);
        if (!preferDodge && CombatGuardService.press(npc)) return !guard.effect().casting();
        var dodge = selectedDodge(npc);
        if (dodge != null && npc.tactics().evade(target, dodge, shot)) return true;
        if (guard != null && CombatCaster.power(npc) > 0 && CombatGuardService.press(npc))
            return !guard.effect().casting();
        return false;
    }

    public static boolean tryAutomatic(NpcEntity npc, LivingEntity target) {
        if (!NpcCombatRuntime.canAct(npc) || target == null || !target.isAlive()
                || !com.example.yuanxian.combat.runtime.CombatActors.mayHarm(npc, target)) return false;
        if (CombatSessionManager.busy(npc) || CombatDodgeService.isDodging(npc)) return true;
        var rows = new ArrayList<>(get(npc).automatic());
        rows.removeIf(row -> !readyOffense(npc, target, row));
        boolean elevated = target.getY() - npc.getY() >= TacticalRules.get().close();
        rows.sort(Comparator.comparing((NpcSkillLoadout.Learned row) -> elevated
                        && !ArtDefinition.find(ResourceLocation.parse(row.id())).filter(NpcSkillRuntime::airSpell).isPresent())
                .thenComparingInt(NpcSkillLoadout.Learned::priority)
                .thenComparing(row -> row.id().equals(npc.tactics().lastArt())));
        for (var row : rows) {
            var id = ResourceLocation.parse(row.id());
            if (FateAbilityDefinition.find(id).isPresent()) {
                if (com.example.yuanxian.cultivation.fate.ability.FateAbilityRuntime.cast(npc,id)) return true;
                continue;
            }
            aim(npc, target);
            var skill = ModCultivationRegistries.technique(npc.registryAccess(), id)
                    .flatMap(TechniqueDefinition::effects).flatMap(TechniqueEffects::active).orElseThrow().skill();
            var art = ArtDefinition.find(skill).orElse(null);
            boolean travel = art != null && art.elemental().filter(s -> s.role().equals("escape")).isPresent();
            if (travel && !npc.tactics().reserveTravel(art, target)) continue;
            boolean used = art != null ? CombatSessionManager.handleArtIntent(npc, skill)
                    : CombatSessionManager.handleChargeIntent(npc, id);
            if (used) {
                npc.tactics().artStarted(row.id(), travel);
                return true;
            }
            if (travel) npc.tactics().releasePosition();
        }
        return false;
    }
    public static void aim(NpcEntity npc, LivingEntity target) {
        var delta=target.getBoundingBox().getCenter().subtract(npc.getEyePosition());
        float yaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        npc.setYRot(yaw);npc.setYHeadRot(yaw);npc.setYBodyRot(yaw);
        npc.setXRot((float)-Math.toDegrees(Math.atan2(delta.y,Math.sqrt(delta.horizontalDistanceSqr()))));
    }
    public static void defenseRefreshed(NpcEntity npc, Optional<ResourceLocation> defense) {
        var previous = DEFENSE.put(npc, defense);
        if (previous != null && !previous.equals(defense)) HeartTechniques.clearDefenseShield(npc);
    }

    public static void joined(NpcEntity npc) {
        if (!npc.getPersistentData().contains(TAG)) return;
        refreshBody(npc);
        StatsRuntime.applyHeartModifiers(npc);
        NpcCultivationRuntime.clamp(npc);
    }

    public static void forget(NpcEntity npc) { CACHE.remove(npc); DEFENSE.remove(npc); }
}
