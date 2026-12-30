package com.example.yuanxian.cultivation.fate;

import com.example.yuanxian.combat.SkillBindings;
import com.example.yuanxian.combat.runtime.CombatActors;
import com.example.yuanxian.combat.runtime.AirMovement;
import com.example.yuanxian.combat.runtime.CombatCaster;
import com.example.yuanxian.combat.runtime.CombatDamageService;
import com.example.yuanxian.combat.runtime.CombatHotbarService;
import com.example.yuanxian.combat.runtime.CombatImpact;
import com.example.yuanxian.combat.runtime.CombatTargetLock;
import com.example.yuanxian.combat.session.SwordLesson;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.fate.ability.FateAbilityCooldowns;
import com.example.yuanxian.cultivation.meditation.MeditationManager;
import com.example.yuanxian.item.CompanionSwordItem;
import com.example.yuanxian.item.ModDataComponents;
import com.example.yuanxian.item.ModItems;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** 真剑只在物品栏中存在。每个主人最多有一组离体剑形，由同一件物品和同一份剑骨记录授权。 */
public final class CompanionSwordRuntime {
    public static final String FATE = "yuanxian:primordial_sword_bone";
    public static final ResourceKey<DamageType> DAMAGE =
            ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.parse("yuanxian:companion_sword"));
    private static final Map<UUID, SwordSpirit> SPIRITS = new HashMap<>();
    private static final Map<UUID, SwordSpiritNetwork.Status> STATUS = new HashMap<>();
    private static final Map<LivingEntity, Map<UUID, Trial>> TRIALS = new WeakHashMap<>();

    private CompanionSwordRuntime() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, CompanionSwordRuntime::attack);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CompanionSwordRuntime::victory);
    }

    public static void claim(ServerPlayer player) {
        var extras = FateExtras.of(player);
        if (!FateService.has(player, FATE) || extras.sword().isPresent()) return;
        UUID sword = UUID.randomUUID();
        var stack = new ItemStack(ModItems.PRIMORDIAL_COMPANION_SWORD.get());
        stack.set(ModDataComponents.COMPANION_SWORD.get(), new CompanionSwordItem.Mark(player.getUUID(), sword, 0, extras.victories()));
        if (!player.getInventory().add(stack)) {
            player.displayClientMessage(Component.translatable("fate.yuanxian.sword.inventory_full"), false);
            return;
        }
        CultivationService.replaceFateExtras(player, extras.withSword(sword));
    }

    private static boolean matches(ServerPlayer player, UUID sword, CompanionSwordItem.Mark mark) {
        return mark != null && mark.owner().equals(player.getUUID()) && mark.sword().equals(sword);
    }

    private static int realm(ServerPlayer player) {
        return FateReworkRules.get().stage(CultivationService.getProfile(player).realmId());
    }

    private static int form(ServerPlayer player) {
        return Math.min(realm(player), FateExtras.of(player).form());
    }

    private static boolean onBar(ServerPlayer player, UUID sword) {
        for (int i = 0; i < 9; i++) {
            if (matches(player, sword, CompanionSwordItem.mark(player.getInventory().getItem(i)))) return true;
        }
        return false;
    }

    private static void updateItem(ServerPlayer player, FateExtras extras, int form) {
        var inventory = player.getInventory();
        UUID sword = extras.sword().orElseThrow();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var stack = inventory.getItem(slot);
            var mark = CompanionSwordItem.mark(stack);
            if (matches(player, sword, mark) && (mark.form() != form || !mark.victories().equals(extras.victories())))
                stack.set(ModDataComponents.COMPANION_SWORD.get(), new CompanionSwordItem.Mark(mark.owner(), sword, form, extras.victories()));
        }
    }

    static boolean ready(ServerPlayer owner, UUID sword, int shape) {
        return shape >= 0 && owner.isAlive() && !owner.isRemoved() && !owner.isSpectator()
                && !owner.isSleeping() && !owner.isPassenger() && CombatCaster.active(owner)
                && !PhoenixRuntime.active(owner) && !MeditationManager.status(owner).state().active()
                && FateService.has(owner, FATE) && form(owner) == shape
                && FateExtras.of(owner).sword().filter(sword::equals).isPresent() && onBar(owner, sword);
    }

    public static boolean deployed(ServerPlayer owner) {
        var spirit = SPIRITS.get(owner.getUUID());
        return spirit != null && spirit.valid();
    }

    public static boolean guard(LivingIncomingDamageEvent event) {
        var defender = event.getEntity();
        for (var spirit : SPIRITS.values()) {
            if (spirit.spell() != null && spirit.level == defender.level() && CombatActors.allied(spirit.owner, defender)
                    && spirit.spell().guard(event)) return true;
        }
        return false;
    }

    public static void intercept(AbstractArrow arrow, LivingEntity shooter) {
        for (var spirit : SPIRITS.values()) {
            if (spirit.spell() != null && spirit.level == arrow.level() && spirit.spell().intercept(arrow, shooter)) return;
        }
    }

    public static void tick(ServerPlayer player) {
        UUID id = player.getUUID();
        var extras = FateExtras.of(player);
        if (extras.sword().isEmpty() || !FateService.has(player, FATE)) {
            if (STATUS.containsKey(id) || SPIRITS.containsKey(id)) forget(player);
            return;
        }
        int shape = form(player);
        updateItem(player, extras, Math.max(0, shape));
        UUID sword = extras.sword().orElseThrow();
        var spirit = SPIRITS.get(id);
        if (spirit != null && !spirit.valid()) {
            SPIRITS.remove(id);
            spirit.close();
            spirit = null;
        }
        if (spirit == null && ready(player, sword, shape)) {
            spirit = new SwordSpirit(player, sword, shape);
            SPIRITS.put(id, spirit);
        }
        if (spirit != null) spirit.tick();
        if (player.isAlive() && !player.isRemoved()) sync(player);
    }

    private static void sync(ServerPlayer owner) {
        var id = owner.getUUID();
        var extras = FateExtras.of(owner);
        var spirit = SPIRITS.get(id);
        long now = FateActors.now(owner);
        long remaining = cooldowns(owner).remaining(extras.sword().orElseThrow(), FateReworkRules.SWORD_ART, now);
        var status = new SwordSpiritNetwork.Status(id, owner.level().dimension().location(), form(owner),
                spirit != null, spirit != null && spirit.directed(), extras.bond(), remaining == 0 ? 0 : now + remaining);
        if (!status.equals(STATUS.put(id, status)) || now % 40 == 0)
            PacketDistributor.sendToPlayer(owner, status);
    }

    public static boolean permitsStrike(LivingEntity actor) {
        if (!actor.getMainHandItem().is(ModItems.PRIMORDIAL_COMPANION_SWORD.get())) return true;
        return actor instanceof ServerPlayer player && realm(player) >= 0 && FateService.has(player, FATE)
                && matches(player, FateExtras.of(player).sword().orElse(null), CompanionSwordItem.mark(player.getMainHandItem()));
    }

    private static void attack(AttackEntityEvent event) {
        if (!event.getEntity().level().isClientSide() && !permitsStrike(event.getEntity())) event.setCanceled(true);
    }

    public static double damageMultiplier(LivingEntity actor, LivingEntity target, DamageSource source) {
        if (!(actor instanceof ServerPlayer player) || !FateDefenses.directMelee(source)
                || CombatDamageService.isDerivedHit(target) || !actor.getMainHandItem().is(ModItems.PRIMORDIAL_COMPANION_SWORD.get())
                || !permitsStrike(actor)) return 1;
        return 1 + FateReworkRules.get().stages().get(form(player)).swordBonus();
    }

    static FateAbilityCooldowns cooldowns(ServerPlayer owner) {
        return FateAbilityCooldowns.get(owner.getServer().overworld());
    }

    public static boolean cast(ServerPlayer owner) {
        var spirit = SPIRITS.get(owner.getUUID());
        if (spirit == null || !spirit.valid()) {
            owner.displayClientMessage(Component.literal("进入炼气期后，将认主的伴生灵剑放进快捷栏。"), true);
            return false;
        }
        long now = FateActors.now(owner);
        var cooldowns = cooldowns(owner);
        if (cooldowns.remaining(owner.getUUID(), FateReworkRules.SWORD_ART, now) > 0) return false;
        if (AirMovement.sneaking(owner) && spirit.ascended()) {
            if (!spirit.summon()) return false;
        } else if (spirit.directed() || !CombatTargetLock.hasSelection(owner) && spirit.away()) {
            spirit.recall();
        } else if (!spirit.command(CombatTargetLock.selected(owner))) return false;
        cooldowns.start(owner.getUUID(), FateReworkRules.SWORD_ART, now, FateReworkRules.get().sword().commandTicks());
        CombatHotbarService.forget(owner.getUUID());
        sync(owner);
        return true;
    }

    static void teach(ServerPlayer player, int slot, ResourceLocation id) {
        var spirit = SPIRITS.get(player.getUUID());
        if (spirit == null || !spirit.valid() || slot < 0 || slot >= spirit.stage.lessons()
                || player.containerMenu != player.inventoryMenu || !spirit.mayTeach()) return;
        if (!id.equals(SkillBindings.EMPTY) && SwordLesson.learned(player, id).isEmpty()) {
            player.displayClientMessage(Component.literal("灵剑只能学你当前掌握且能施展的剑法。"), false);
            return;
        }
        var extras = FateExtras.of(player);
        var next = extras.bond().teach(slot, spirit.stage.lessons(), id);
        if (next != extras.bond()) {
            CultivationService.replaceFateExtras(player, extras.withBond(next));
            spirit.lessonsChanged();
        }
        sync(player);
    }

    /** 只接收 StatsRuntime 已与伤害容器配对的实际掉血，护盾、溢出和派生剑气不计。 */
    public static void damage(ServerPlayer player, LivingEntity target, DamageSource source, double loss) {
        var spirit = SPIRITS.get(player.getUUID());
        if (spirit == null || !(loss > 0) || target == player || !spirit.valid()) return;
        boolean companion = source instanceof CombatImpact.SpiritSword;
        if (!companion) {
            if (CombatDamageService.isDerivedHit(target)) return;
            spirit.engage(target);
            boolean sword = CombatDamageService.weaponFamilyForHit(target, source).map("sword"::equals)
                    .orElseGet(() -> FateDefenses.directMelee(source) && MartialCombat.holding(player, "sword"));
            if (!sword) return;
            spirit.charge();
        }
        int next = FateExtras.of(player).form() + 1;
        var rules = FateReworkRules.get();
        if (next >= rules.stages().size() || realm(player) < next) return;
        int enemyRealm = target instanceof ServerPlayer other ? realm(other) : StatsRuntime.assignedRealm(target)
                .map(key -> rules.stage(ResourceLocation.parse(key.realmId()))).orElse(-1);
        if (enemyRealm < next) return;
        long now = FateActors.now(player);
        var byOwner = TRIALS.computeIfAbsent(target, ignored -> new HashMap<>());
        byOwner.values().removeIf(record -> now - record.lastHit >= rules.trialIdle());
        var prior = byOwner.get(player.getUUID());
        if (prior == null || !prior.sword.equals(spirit.sword) || prior.next != next)
            prior = new Trial(spirit.sword, next, now, 0, false, false);
        byOwner.put(player.getUUID(), prior.hit(now, loss, companion));
    }

    record Trial(UUID sword, int next, long lastHit, double damage, boolean ownerHit, boolean spiritHit) {
        Trial hit(long now, double amount, boolean companion) {
            return new Trial(sword, next, now, damage + amount, ownerHit || !companion, spiritHit || companion);
        }

        boolean complete(long now, double maxHealth) {
            var rules = FateReworkRules.get();
            return ownerHit && spiritHit && now - lastHit < rules.trialIdle() && damage >= maxHealth * rules.trialFraction();
        }
    }

    private static void victory(LivingDropsEvent event) {
        var target = event.getEntity();
        var receipts = TRIALS.remove(target);
        if (receipts == null || target.getServer() == null) return;
        receipts.forEach((owner, trial) -> {
            var player = target.getServer().getPlayerList().getPlayer(owner);
            if (player == null || player.level() != target.level() || !FateService.has(player, FATE)
                    || realm(player) < trial.next || !trial.complete(FateActors.now(player), target.getMaxHealth())) return;
            var extras = FateExtras.of(player);
            if (trial.next != extras.form() + 1 || extras.sword().filter(trial.sword::equals).isEmpty()) return;
            var pos = target.blockPosition();
            String record = "%s · %s (%d, %d, %d)".formatted(target.getDisplayName().getString(),
                    target.level().dimension().location(), pos.getX(), pos.getY(), pos.getZ());
            var next = extras.withVictory(trial.next, record);
            CultivationService.replaceFateExtras(player, next);
            updateItem(player, next, trial.next);
            var realm = FateReworkRules.get().stages().get(trial.next).realm();
            player.displayClientMessage(Component.translatable("fate.yuanxian.sword.evolved",
                    Component.translatable("cultivation.realm.yuanxian." + realm.getPath())), false);
        });
    }

    static void forget(ServerPlayer player) {
        var spirit = SPIRITS.remove(player.getUUID());
        if (spirit != null) spirit.close();
        STATUS.remove(player.getUUID());
        TRIALS.values().forEach(map -> map.remove(player.getUUID()));
    }

    static void clear() {
        for (var spirit : List.copyOf(SPIRITS.values())) spirit.close();
        SPIRITS.clear();
        STATUS.clear();
        TRIALS.clear();
    }
}
