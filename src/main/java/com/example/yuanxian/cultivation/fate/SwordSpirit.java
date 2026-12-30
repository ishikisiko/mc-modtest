package com.example.yuanxian.cultivation.fate;

import com.example.yuanxian.aptitude.AptitudeRuntime;
import com.example.yuanxian.combat.SkillBindings;
import com.example.yuanxian.combat.runtime.CombatDamageService;
import com.example.yuanxian.combat.runtime.CombatHitResolver;
import com.example.yuanxian.combat.runtime.CombatImpact;
import com.example.yuanxian.combat.runtime.CombatReactionService;
import com.example.yuanxian.combat.runtime.CombatTargetLock;
import com.example.yuanxian.combat.runtime.CombatTargets;
import com.example.yuanxian.combat.session.CombatSession;
import com.example.yuanxian.combat.session.CombatSessionManager;
import com.example.yuanxian.combat.session.MentorshipSwordFields;
import com.example.yuanxian.combat.session.SwordLesson;
import com.example.yuanxian.combat.session.SwordSpell;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.fate.ability.FateAbilityCooldowns;
import com.example.yuanxian.item.TestUnitRuntime;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** 一把剑有自己的目标、灵力、施法和出招间隔。只保存战斗期间的目标；换锁不改已下达的指令。 */
public final class SwordSpirit {
    private static final ResourceLocation STRIKE = ResourceLocation.parse("yuanxian:spirit_strike");
    private static final ResourceLocation RESTORE = ResourceLocation.parse("yuanxian:spirit_restore");
    final ServerPlayer owner;
    final ServerLevel level;
    final UUID sword;
    final int form;
    final FateReworkRules.Stage stage;
    final FateReworkRules.Sword rules = FateReworkRules.get().sword();
    private final FateAbilityCooldowns cooldowns;
    private final SwordBlade main;
    private final List<SwordBlade> echoes = new ArrayList<>();
    private final Map<UUID, Long> engaged = new HashMap<>();
    private List<LivingEntity> enemies = List.of();
    private LivingEntity order;
    private SwordSpell spell;
    private long obscuredSince = -1;
    private long recallUntil, volleyUntil, nextScan, nextLesson, nextTeaching;
    private boolean defending, closed;

    SwordSpirit(ServerPlayer owner, UUID sword, int form) {
        this.owner = owner;
        this.level = owner.serverLevel();
        this.sword = sword;
        this.form = form;
        this.stage = FateReworkRules.get().stages().get(form);
        this.cooldowns = CompanionSwordRuntime.cooldowns(owner);
        this.main = new SwordBlade(this, form);
    }

    public ServerPlayer owner() { return owner; }
    public boolean valid() {
        return !closed && level == owner.level() && CompanionSwordRuntime.ready(owner, sword, form);
    }
    boolean directed() { return order != null; }
    SwordSpell spell() { return spell; }
    boolean away() { return main.fighting() || spell != null || !echoes.isEmpty(); }
    boolean ascended() { return form == FateReworkRules.get().stages().size() - 1; }
    long now() { return FateActors.now(owner); }
    private SwordBond bond() { return FateExtras.of(owner).bond(); }

    private void replace(SwordBond next) {
        CultivationService.replaceFateExtras(owner, FateExtras.of(owner).withBond(next));
    }

    void charge() {
        if (cooldowns.remaining(sword, RESTORE, now()) > 0) return;
        var current = bond();
        var next = current.charged(stage.charge(), stage.capacity());
        if (next != current) {
            replace(next);
            cooldowns.start(sword, RESTORE, now(), rules.chargeTicks());
        }
    }

    private boolean spend(ResourceLocation action, int amount, int ticks) {
        if (!valid() || cooldowns.remaining(sword, action, now()) > 0 || bond().power() < amount) return false;
        replace(bond().spend(amount));
        cooldowns.start(sword, action, now(), ticks);
        return true;
    }

    boolean strikeReady() { return cooldowns.remaining(sword, STRIKE, now()) == 0; }
    boolean spendStrike() { return spend(STRIKE, rules.strikeCost(), stage.interval()); }

    boolean mayTeach() {
        if (now() < nextTeaching) return false;
        nextTeaching = now() + FateRules.bundled().requestTicks();
        return true;
    }

    void lessonsChanged() {
        if (spell != null && !hasLesson(spell.id())) stopSpell();
    }

    public boolean hasLesson(ResourceLocation id) {
        return valid() && bond().lessons().subList(0, stage.lessons()).contains(id) && SwordLesson.learned(owner, id).isPresent();
    }

    void engage(LivingEntity target) {
        if (target.level() != level || target == owner) return;
        engaged.put(target.getUUID(), now() + rules.memoryTicks());
        nextScan = now();
    }

    private boolean threat(LivingEntity target) {
        return target == order || target instanceof Mob mob && mob.getTarget() == owner
                || engaged.getOrDefault(target.getUUID(), 0L) > now()
                || owner.getLastHurtByMob() == target && owner.tickCount - owner.getLastHurtByMobTimestamp() < rules.memoryTicks();
    }

    private boolean eligible(LivingEntity target) {
        return target != owner && target.level() == level && target.isAlive() && !target.isRemoved()
                && !target.isInvisibleTo(owner) && target.isAttackable() && !target.skipAttackInteraction(owner)
                && owner.distanceToSqr(target) <= stage.reach() * stage.reach() && CombatImpact.enemy(target, owner);
    }

    /** 多部位敌人以可见的实际部位为准，剑尖触碰时再次用真实部位结算。 */
    public Entity aim(LivingEntity target, Vec3 from) {
        if (!eligible(target)) return null;
        if (!target.isMultipartEntity()) return visible(target, from) ? target : null;
        if (target.getParts() == null) return null;
        Entity closest = null;
        double distance = Double.MAX_VALUE;
        for (var part : target.getParts()) {
            double d = part.distanceToSqr(from);
            if (d < distance && visible(part, from)) {
                closest = part;
                distance = d;
            }
        }
        return closest;
    }

    private boolean visible(Entity part, Vec3 from) {
        var point = CombatTargetLock.point(part);
        return CombatHitResolver.legalTarget(owner, part, null) && CombatTargetLock.clear(owner, from, point);
    }

    public boolean mayStrike(Entity part, Vec3 from) {
        return CombatTargets.owner(part) instanceof LivingEntity victim && eligible(victim) && threat(victim)
                && visible(part, from) && CombatTargetLock.clear(owner, owner.getEyePosition(), CombatTargetLock.point(part));
    }

    boolean command(Entity selected) {
        if (!(selected instanceof LivingEntity target) || !eligible(target)
                || !(target instanceof Enemy || target instanceof ServerPlayer || threat(target)
                || Boolean.TRUE.equals(TestUnitRuntime.relation(owner, target))) || aim(target, owner.getEyePosition()) == null) {
            owner.displayClientMessage(Component.literal("请锁定 " + (int) stage.reach() + " 格内看得见的敌人。"), true);
            return false;
        }
        if (bond().power() < rules.strikeCost()) {
            owner.displayClientMessage(Component.literal("灵剑灵力不足，用剑击中敌人可回灵。"), true);
            return false;
        }
        stopSpell();
        main.reset();
        order = target;
        recallUntil = nextScan = 0;
        obscuredSince = -1;
        owner.displayClientMessage(Component.literal("灵剑追击：").append(target.getDisplayName()), true);
        return true;
    }

    void recall() {
        order = null;
        stopSpell();
        MentorshipSwordFields.forgetSpirit(owner.getUUID());
        echoes.clear();
        main.reset();
        recallUntil = now() + rules.recallTicks();
        owner.displayClientMessage(Component.literal("灵剑已召回"), true);
    }

    boolean summon() {
        long left = cooldowns.remaining(sword, FateReworkRules.SWORD_ART, now());
        if (left > 0) {
            owner.displayClientMessage(Component.literal("五剑同出还需 " + Math.ceilDiv(left, 20) + " 秒。"), true);
            return false;
        }
        if (!ascended() || !spend(FateReworkRules.SWORD_ART, rules.volleyCost(), rules.volleyCooldown())) {
            owner.displayClientMessage(Component.literal("五剑同出需要 " + rules.volleyCost() + " 点剑灵灵力。"), true);
            return false;
        }
        for (int i = 0; i < form; i++) echoes.add(new SwordBlade(this, i));
        volleyUntil = now() + rules.volleyTicks();
        recallUntil = nextScan = 0;
        level.playSound(null, owner.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, .9f, .65f);
        return true;
    }

    private void refreshOrder() {
        if (order == null) return;
        if (eligible(order)) {
            if (aim(order, owner.getEyePosition()) != null) {
                obscuredSince = -1;
                return;
            }
            if (obscuredSince < 0) obscuredSince = now();
            if (now() - obscuredSince < rules.obscuredTicks()) return;
        }
        order = null;
        obscuredSince = -1;
        main.reset();
        nextScan = 0;
    }

    private double priority(LivingEntity target) {
        Vec3 delta = target.position().subtract(owner.position());
        double distance = delta.length();
        if (distance <= rules.threatRange() && delta.dot(owner.getLookAngle()) <= 0) distance -= rules.threatRange();
        if (casting(target)) distance -= rules.threatRange();
        return distance;
    }

    static boolean casting(LivingEntity target) {
        return CombatSessionManager.windup(target) > 0 || target.isUsingItem() && !target.isBlocking();
    }

    private void scan() {
        nextScan = now() + rules.scanTicks();
        engaged.values().removeIf(until -> now() >= until);
        enemies = level.getEntitiesOfClass(LivingEntity.class, owner.getBoundingBox().inflate(stage.reach()),
                        target -> threat(target) && eligible(target)).stream()
                .sorted(Comparator.comparingDouble(this::priority).thenComparingInt(Entity::getId))
                .filter(target -> aim(target, owner.getEyePosition()) != null)
                .limit(MartialLegacy.STAGES).toList();
    }

    private boolean incomingArrow() {
        var body = owner.getBoundingBox().inflate(rules.hitRadius());
        for (var arrow : level.getEntitiesOfClass(AbstractArrow.class, body.inflate(stage.reach()))) {
            if (arrow instanceof ThrownTrident || arrow.getOwner() == owner || arrow.getDeltaMovement().lengthSqr() < 1e-6
                    || arrow.getOwner() instanceof LivingEntity shooter && !CombatImpact.enemy(owner, shooter)) continue;
            var hit = body.clip(arrow.position(), arrow.position().add(arrow.getDeltaMovement().scale(rules.wardLookahead())));
            if (hit.isPresent() && CombatTargetLock.clear(owner, arrow.position(), hit.get())) return true;
        }
        return false;
    }

    private boolean chooseLesson(LivingEntity enemy) {
        if (stage.lessons() == 0 || !main.canCast() || now() < nextLesson || !strikeReady()) return false;
        nextLesson = now() + rules.scanTicks();
        var skills = bond().lessons().subList(0, stage.lessons());
        if (skills.stream().allMatch(SkillBindings.EMPTY::equals)) return false;
        Vec3 center = main.center();
        boolean crowd = enemy != null && enemies.stream().anyMatch(other -> other != enemy
                && other.distanceToSqr(enemy) <= rules.threatRange() * rules.threatRange());
        double distance = enemy == null ? Double.MAX_VALUE : Math.sqrt(enemy.getBoundingBox().distanceToSqr(center));
        SwordLesson choice = null;
        int priority = 0;
        Boolean arrow = null;
        for (var id : skills) {
            if (id.equals(SkillBindings.EMPTY) || cooldowns.remaining(sword, id, now()) > 0) continue;
            var lesson = SwordLesson.learned(owner, id).orElse(null);
            if (lesson == null || lesson.cost() > bond().power()) continue;
            if (arrow == null && (lesson.role() == SwordLesson.Role.WARD || lesson.role() == SwordLesson.Role.SANCTUARY))
                arrow = incomingArrow();
            int score = lesson.priority(Boolean.TRUE.equals(arrow), defending || crowded(), crowd, distance, rules.threatRange());
            if (score > priority) {
                choice = lesson;
                priority = score;
            }
        }
        if (choice == null) return false;
        var cast = SwordSpell.prepare(this, choice, center, enemy);
        if (cast == null || !spend(choice.id(), choice.cost(), choice.cooldown())) return false;
        spell = cast;
        spell.start();
        main.reset();
        return true;
    }

    boolean crowded() {
        double range = rules.sweepRadius() * rules.sweepRadius();
        return enemies.stream().filter(enemy -> owner.distanceToSqr(enemy) <= range).limit(2).count() > 1;
    }

    public boolean spellHit(Entity target, Vec3 from, double scale, CombatSession.HeartContact cast) {
        return hit(target, new CombatImpact.SpiritSword(owner, from, cast), rules.artDamage() * scale);
    }

    boolean hit(Entity target, CombatImpact.SpiritSword source, double multiplier) {
        if (!valid() || !mayStrike(target, source.getSourcePosition())) return false;
        double attack = rules.baseAttack() + StatsRuntime.realmAttackAddition(owner) + StatsRuntime.heartAttackAddition(owner);
        double scale = multiplier * (1 + stage.swordBonus()) * AptitudeRuntime.weaponMultiplier(owner, "sword");
        return CombatDamageService.spiritHit(owner, target, source, attack, scale);
    }

    private void stopSpell() {
        if (spell != null) {
            spell.stop();
            spell = null;
        }
    }

    void tick() {
        if (now() >= volleyUntil) echoes.clear();
        refreshOrder();
        boolean staggered = form >= 1 && CombatReactionService.isStaggered(owner);
        if (staggered && !defending) {
            main.reset();
            stopSpell();
            nextScan = 0;
        }
        defending = staggered;
        if (now() >= nextScan) scan();
        var lead = order;
        if (defending || lead == null) lead = enemies.isEmpty() ? null : enemies.getFirst();
        if (now() < recallUntil || order != null && obscuredSince >= 0 && !defending) lead = null;
        if (lead != null && (!threat(lead) || aim(lead, owner.getEyePosition()) == null)) lead = null;
        if (spell != null && !hasLesson(spell.id())) stopSpell();
        if (spell == null && now() >= recallUntil) chooseLesson(lead);
        if (spell != null) {
            var current = spell;
            boolean more = current.tick();
            if (!valid()) return;
            main.castAt(current.focus(), current.direction());
            if (!more) stopSpell();
        } else {
            main.tick(lead, defending);
        }
        if (!valid()) return;
        int ordinal = 0;
        for (var blade : echoes) {
            var other = enemies.isEmpty() ? lead : enemies.get(++ordinal % enemies.size());
            blade.tick(other, false);
            if (!valid()) return;
        }
        var frames = new ArrayList<SwordSpiritNetwork.Blade>(1 + echoes.size());
        frames.add(main.snapshot());
        for (var echo : echoes) frames.add(echo.snapshot());
        send(frames);
    }

    private void send(List<SwordSpiritNetwork.Blade> blades) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(owner,
                new SwordSpiritNetwork.Flight(owner.getUUID(), level.dimension().location(), blades));
    }

    void close() {
        closed = true;
        stopSpell();
        MentorshipSwordFields.forgetSpirit(owner.getUUID());
        if (owner.level() == level && !owner.isRemoved()) send(List.of());
    }
}
