package com.example.yuanxian.equipment.immortal;

import com.example.yuanxian.combat.CombatMode;
import com.example.yuanxian.combat.elemental.ElementalRules;
import com.example.yuanxian.combat.foundation.ControlService;
import com.example.yuanxian.combat.foundation.HealingRuntime;
import com.example.yuanxian.combat.foundation.ShieldRuntime;
import com.example.yuanxian.combat.runtime.CombatActors;
import com.example.yuanxian.combat.runtime.CombatDamageService;
import com.example.yuanxian.combat.runtime.CombatDodgeService;
import com.example.yuanxian.combat.runtime.CombatGuardService;
import com.example.yuanxian.combat.CombatService;
import com.example.yuanxian.combat.session.CombatSessionManager;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.fate.PhoenixRuntime;
import com.example.yuanxian.cultivation.fate.ability.FateAbilityCooldowns;
import com.example.yuanxian.cultivation.meditation.MeditationManager;
import com.example.yuanxian.equipment.immortal.ArmorSetRules.Definition;
import com.example.yuanxian.equipment.immortal.ArmorSetRules.Kind;
import com.example.yuanxian.stats.DamageType;
import com.example.yuanxian.stats.runtime.RealmArmorRuntime;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Five active abilities and the existing persistent per-character cooldown ledger. */
public final class ArmorSetAbilities {
    private static final ResourceKey<net.minecraft.world.damagesource.DamageType> SETTLEMENT = ResourceKey.create(
            Registries.DAMAGE_TYPE, ResourceLocation.parse("yuanxian:armor_set_settlement"));
    private static final String DELAYED = "yuanxian:armor_set_delay";
    private static final String TRANSFER = "yuanxian:armor_set_transfer";

    private sealed interface Effect permits Star, Gate, Sprout, Brace, Slip, Heat {
        Kind kind();
        long until();
    }

    private record Star(BlockPos ground, long until) implements Effect {
        @Override public Kind kind() { return Kind.XINGHE; }
    }
    private record Gate(BlockPos first, BlockPos second, Set<UUID> visitors, long until) implements Effect {
        @Override public Kind kind() { return Kind.XINGHE; }
    }
    private record Sprout(Vec3 center, float healing, long start, long until) implements Effect {
        @Override public Kind kind() { return Kind.QINGDI; }
    }
    private record Brace(long until) implements Effect {
        @Override public Kind kind() { return Kind.XUANJI; }
    }
    private record Slip(long until) implements Effect {
        @Override public Kind kind() { return Kind.TAIXU; }
    }
    private static final class Heat implements Effect {
        private final long until;
        private final double capacity;
        private double stored;

        private Heat(long until, double capacity) { this.until = until; this.capacity = capacity; }
        @Override public long until() { return until; }
        @Override public Kind kind() { return Kind.DARI; }
    }

    private static final Map<UUID, Effect> EFFECTS = new HashMap<>();

    private ArmorSetAbilities() { }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(ArmorSetAbilities::tick);
        NeoForge.EVENT_BUS.addListener(ArmorSetAbilities::equipmentChanged);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ArmorSetAbilities::landed);
        NeoForge.EVENT_BUS.addListener(ArmorSetAbilities::enterGate);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> clear(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> clear(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.Clone e) -> clear(e.getOriginal()));
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> {
            EFFECTS.clear();
            ArmorSetCombat.clearAll();
        });
    }

    public static boolean settlement(DamageSource source) { return source.is(SETTLEMENT); }
    static long now(ServerPlayer p) { return p.serverLevel().getServer().overworld().getGameTime(); }
    private static Definition rule(Kind kind) { return ArmorSetRules.get(kind); }

    private static FateAbilityCooldowns ledger(ServerPlayer player) {
        return FateAbilityCooldowns.get(player.serverLevel().getServer().overworld());
    }

    public static boolean available(ServerPlayer player, ResourceLocation id) {
        return ArmorSetRules.skill(id).filter(r -> ArmorSetEquipment.active(player, r.kind(), 4)).isPresent();
    }

    private static long remaining(ServerPlayer player, Kind kind) {
        return ledger(player).remaining(player.getUUID(), kind.source(), now(player));
    }

    static boolean ready(ServerPlayer player, Kind kind, int pieces) {
        return ArmorSetEquipment.active(player, kind, pieces) && remaining(player, kind) == 0;
    }

    static void cooldown(ServerPlayer player, Kind kind, int ticks) {
        ledger(player).start(player.getUUID(), kind.source(), now(player), ticks);
    }

    public static boolean blocked(ServerPlayer player) {
        return !player.isAlive() || player.isSpectator() || player.isSleeping() || player.isPassenger()
                || player.isUsingItem() || player.containerMenu != player.inventoryMenu
                || CombatService.getMode(player) != CombatMode.CULTIVATION || PhoenixRuntime.active(player)
                || MeditationManager.status(player).state().active() || ControlService.isRooted(player)
                || CombatSessionManager.hudBusy(player) || CombatDodgeService.isDodging(player);
    }

    public static int displayCooldown(ServerPlayer player, Definition definition) {
        return definition.kind() == Kind.DARI && live(player, Kind.DARI) instanceof Heat
                ? 0 : (int) Math.min(Integer.MAX_VALUE, remaining(player, definition.kind()));
    }

    public static long cost(ServerPlayer player, Definition definition) {
        return definition.kind() == Kind.DARI && live(player, Kind.DARI) instanceof Heat
                ? 0 : definition.spiritCost(CultivationService.spiritualPowerCap(player));
    }

    private static Effect live(ServerPlayer player, Kind kind) {
        var effect = EFFECTS.get(player.getUUID());
        return effect != null && effect.kind() == kind && effect.until() >= now(player)
                && ArmorSetEquipment.active(player, kind, 4) ? effect : null;
    }

    public static boolean cast(ServerPlayer player, ResourceLocation id) {
        var definition = ArmorSetRules.skill(id).orElse(null);
        if (definition == null || !available(player, id) || blocked(player)) return false;
        Kind kind = definition.kind();
        if (kind == Kind.DARI && live(player, kind) instanceof Heat heat) {
            EFFECTS.remove(player.getUUID());
            double minimum = definition.number("attack_fraction");
            double multiplier = minimum + (definition.number("max_attack_fraction") - minimum) * heat.stored / heat.capacity;
            fireWave(player, player.position(), forward(player), definition, multiplier);
            return true;
        }
        if (!ready(player, kind, 4)) return false;
        if (kind == Kind.XINGHE) return star(player, definition);
        if (kind == Kind.QINGDI && grounded(player) == null) return message(player, "请在可站立的地面种下灵芽");
        if (kind == Kind.TAIXU && player.getPersistentData().contains(DELAYED, Tag.TAG_COMPOUND)) return false;
        if (!CultivationService.spendSpiritualPower(player, cost(player, definition))) return false;
        long now = now(player);
        long until = now + definition.ticks("duration");
        Effect effect = switch (kind) {
            case QINGDI -> new Sprout(player.position(), (float) (player.getMaxHealth() * definition.number("heal")), now, until);
            case XUANJI -> new Brace(until);
            case TAIXU -> new Slip(until);
            case DARI -> new Heat(until, player.getMaxHealth() * definition.number("health_cap"));
            default -> throw new IllegalStateException("套装主动入口错误 " + kind.id());
        };
        EFFECTS.put(player.getUUID(), effect);
        cooldown(player, kind, definition.ticks("cooldown"));
        player.displayClientMessage(Component.literal(definition.name() + "已发动"), true);
        return true;
    }

    private static boolean star(ServerPlayer player, Definition rules) {
        BlockPos ground = grounded(player);
        if (ground == null) return message(player, "请在可站立的地面放下星位");
        long now = now(player);
        if (!(live(player, Kind.XINGHE) instanceof Star star)) {
            EFFECTS.put(player.getUUID(), new Star(ground, now + rules.ticks("record_window")));
            message(player, "星位已放下，请移到另一处落脚点再按技能键");
            return true;
        }
        Vec3 source = arrival(star.ground());
        Vec3 destination = arrival(ground);
        double distance = source.distanceTo(destination);
        if (distance < rules.number("minimum_range") || distance > rules.number("range")
                || !canStand(player, star.ground())
                || !clearLine(player, source.add(0, .25, 0), destination.add(0, .25, 0)))
            return message(player, "两处星位需间隔 " + rules.value("minimum_range") + " 至 " + rules.value("range") + " 格且沿途通畅");
        if (!CultivationService.spendSpiritualPower(player, cost(player, rules))) return false;
        EFFECTS.put(player.getUUID(), new Gate(star.ground(), ground, new HashSet<>(), now + rules.ticks("duration")));
        cooldown(player, Kind.XINGHE, rules.ticks("cooldown"));
        message(player, "星门已连通，潜行空手右击星位通行");
        return true;
    }

    private static boolean message(ServerPlayer player, String text) {
        player.displayClientMessage(Component.literal(text), true);
        return false;
    }

    private static void enterGate(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getHand() != InteractionHand.MAIN_HAND
                || !player.isShiftKeyDown() || !player.getMainHandItem().isEmpty() || player.isPassenger()
                || ControlService.isRooted(player) || !player.isAlive() || player.isSpectator()
                || PhoenixRuntime.active(player) || MeditationManager.status(player).state().active()) return;
        BlockPos clicked = event.getPos();
        for (ServerPlayer owner : player.serverLevel().players()) {
            if (!CombatActors.allied(owner, player) || !(live(owner, Kind.XINGHE) instanceof Gate gate)
                    || gate.visitors().contains(player.getUUID())) continue;
            BlockPos target = gate.first().equals(clicked) ? gate.second() : gate.second().equals(clicked) ? gate.first() : null;
            if (target == null || !canStand(player, target)
                    || !clearLine(player, arrival(clicked).add(0, .25, 0), arrival(target).add(0, .25, 0))) continue;
            var destination = arrival(target);
            player.teleportTo(destination.x, destination.y, destination.z);
            player.resetFallDistance();
            gate.visitors().add(player.getUUID());
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
            return;
        }
    }

    private static BlockPos grounded(ServerPlayer player) {
        BlockPos position = BlockPos.containing(player.position().subtract(0, .05, 0));
        return player.onGround() && canStand(player, position) ? position : null;
    }

    private static Vec3 arrival(BlockPos ground) { return Vec3.atBottomCenterOf(ground.above()); }

    private static boolean canStand(ServerPlayer player, BlockPos ground) {
        var world = player.serverLevel();
        Vec3 destination = arrival(ground);
        AABB body = player.getBoundingBox().move(destination.subtract(player.position()));
        return world.hasChunkAt(ground) && world.getWorldBorder().isWithinBounds(body)
                && world.getBlockState(ground).isFaceSturdy(world, ground, Direction.UP)
                && world.noCollision(player, body) && world.getFluidState(ground.above()).isEmpty();
    }

    static Vec3 forward(LivingEntity entity) {
        return Vec3.directionFromRotation(0, entity.getYRot());
    }

    static boolean inFront(LivingEntity wearer, Vec3 source, double angle) {
        return inArc(wearer.position(), forward(wearer), source, angle);
    }

    private static boolean inArc(Vec3 origin, Vec3 forward, Vec3 target, double angle) {
        Vec3 delta = target.subtract(origin);
        Vec3 horizontal = new Vec3(delta.x, 0, delta.z);
        return horizontal.lengthSqr() < 1e-6 || forward.dot(horizontal.normalize()) >= Math.cos(Math.toRadians(angle / 2));
    }

    static AABB around(Vec3 center, double range, double height) {
        return new AABB(center.x - range, center.y - height, center.z - range,
                center.x + range, center.y + height, center.z + range);
    }

    static boolean clearLine(ServerPlayer player, Vec3 origin, Vec3 destination) {
        var world = player.serverLevel();
        int steps = Math.max(1, (int) Math.ceil(origin.distanceTo(destination)));
        for (int i = 0; i <= steps; i++)
            if (!world.hasChunkAt(BlockPos.containing(origin.lerp(destination, (double) i / steps)))) return false;
        return world.clip(new ClipContext(origin, destination, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
    }

    static LivingEntity injuredAlly(ServerPlayer owner, Vec3 origin, double range, boolean includeOwner) {
        var world = owner.serverLevel();
        return world.getEntitiesOfClass(LivingEntity.class, around(origin, range, range), entity ->
                        (includeOwner || entity != owner) && entity.isAlive() && !entity.isSpectator()
                        && entity.getHealth() < entity.getMaxHealth() && CombatActors.allied(owner, entity)
                        && entity.position().distanceToSqr(origin) <= range * range
                        && clearLine(owner, origin.add(0, .3, 0), entity.getEyePosition()))
                .stream().min(Comparator.comparingDouble((LivingEntity e) -> e.getHealth() / e.getMaxHealth())
                        .thenComparingInt(LivingEntity::getId)).orElse(null);
    }

    static void fireWave(ServerPlayer player, Vec3 origin, Vec3 forward, Definition rules, double multiplier) {
        double range = rules.number("range");
        Vec3 height = origin.add(0, .8, 0);
        var targets = player.serverLevel().getEntitiesOfClass(LivingEntity.class, around(origin, range, 2),
                target -> CombatActors.mayHarm(player, target) && target.position().distanceToSqr(origin) <= range * range
                        && inArc(origin, forward, target.position(), rules.number("arc"))
                        && clearLine(player, height, target.getEyePosition()));
        targets.sort(Comparator.comparingDouble(target -> target.position().distanceToSqr(origin)));
        var source = ElementalRules.source(player, DamageType.FIRE);
        double base = StatsRuntime.realmAttackAddition(player)
                + com.example.yuanxian.stats.CultivationStatsRules.bundled().reference().attack();
        for (int i = 0; i < Math.min(rules.ticks("targets"), targets.size()); i++) {
            float damage = StatsRuntime.outgoing(player, base, multiplier);
            CombatDamageService.hurtDerived(player, targets.get(i), source, damage);
        }
        for (int i = 1; i <= Math.ceil(range); i++) {
            Vec3 at = height.add(forward.scale(i));
            player.serverLevel().sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 6, .38, .08, .38, .015);
        }
    }

    static double guard(LivingEntity victim, DamageSource source, LivingEntity attacker, double damage) {
        if (source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_SHIELD) || EFFECTS.isEmpty()
                || !(victim.level() instanceof ServerLevel world)) return damage;
        var rules = rule(Kind.XUANJI);
        Vec3 origin = source.getSourcePosition() == null ? attacker.position() : source.getSourcePosition();
        var guards = world.getEntitiesOfClass(ServerPlayer.class,
                victim.getBoundingBox().inflate(rules.number("range")), p ->
                        live(p, Kind.XUANJI) instanceof Brace && inFront(p, origin, rules.number("facing_arc"))
                        && (p == victim || protectivePosition(p, victim, origin, rules)));
        // Entity queries may exclude the subject; give its own stance priority.
        ServerPlayer wearer = victim instanceof ServerPlayer self && live(self, Kind.XUANJI) instanceof Brace
                && inFront(self, origin, rules.number("facing_arc")) ? self : guards.stream()
                .min(Comparator.comparingDouble((ServerPlayer p) -> victim.distanceToSqr(p)).thenComparingInt(LivingEntity::getId)).orElse(null);
        if (wearer == null) return damage;
        double blocked = Math.min(damage * rules.number("reduction"), wearer.getMaxHealth() * rules.number("health_cap"));
        if (blocked <= 0) return damage;
        EFFECTS.remove(wearer.getUUID());
        var container = RealmArmorRuntime.currentContainer(victim);
        if (container != null && container.getSource() == source)
            CombatGuardService.preventPoiseLoss(container, Kind.XUANJI.source());
        if (wearer != victim) {
            // The ally's normal mitigation already ran. Apply the wearer's two-piece once to their share.
            double owed = blocked * (1 - ArmorSetEquipment.two(wearer, Kind.XUANJI));
            putDebt(wearer, TRANSFER, owed, now(wearer) + 1, attacker.getUUID());
        }
        return damage - blocked;
    }

    private static boolean protectivePosition(ServerPlayer guard, LivingEntity victim, Vec3 attacker, Definition rules) {
        double range = rules.number("range");
        return CombatActors.allied(guard, victim) && guard.distanceToSqr(victim) <= range * range
                && attacker.distanceToSqr(guard.position()) < attacker.distanceToSqr(victim.position())
                && !inFront(guard, victim.position(), 180) && clearLine(guard, guard.getEyePosition(), victim.getEyePosition());
    }

    static double defer(ServerPlayer player, LivingEntity attacker, double damage) {
        if (damage <= 0 || !(live(player, Kind.TAIXU) instanceof Slip)) return damage;
        var rules = rule(Kind.TAIXU);
        double delayed = Math.min(damage * rules.number("fraction"), player.getMaxHealth() * rules.number("health_cap"));
        EFFECTS.remove(player.getUUID());
        putDebt(player, DELAYED, delayed, now(player) + rules.ticks("delay"), attacker.getUUID());
        return damage - delayed;
    }

    static void dodgedDebt(ServerPlayer player) {
        if (!ArmorSetEquipment.active(player, Kind.TAIXU, 4)) return;
        CompoundTag tag = player.getPersistentData();
        if (!tag.contains(DELAYED, Tag.TAG_COMPOUND)) return;
        var debt = tag.getCompound(DELAYED);
        if (debt.getBoolean("dodged") || debt.getLong("at") <= now(player)) return;
        debt.putDouble("damage", debt.getDouble("damage") * (1 - rule(Kind.TAIXU).number("dodge_reduction")));
        debt.putBoolean("dodged", true);
    }

    static void addHeat(ServerPlayer player, double loss) {
        if (live(player, Kind.DARI) instanceof Heat heat)
            heat.stored = Math.min(heat.capacity, heat.stored + loss * rule(Kind.DARI).number("heat_fraction"));
    }

    private static void putDebt(ServerPlayer player, String key, double amount, long at, UUID attacker) {
        CompoundTag debt = new CompoundTag();
        debt.putDouble("damage", amount);
        debt.putLong("at", at);
        debt.putUUID("attacker", attacker);
        player.getPersistentData().put(key, debt);
    }

    private static void pay(ServerPlayer player, String key, long now) {
        var data = player.getPersistentData();
        if (!data.contains(key, Tag.TAG_COMPOUND)) return;
        var debt = data.getCompound(key);
        if (now < debt.getLong("at")) return;
        var holder = player.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(SETTLEMENT);
        var attacker = debt.hasUUID("attacker") ? player.serverLevel().getEntity(debt.getUUID("attacker")) : null;
        if (!(attacker instanceof LivingEntity living) || !CombatActors.mayHarm(living, player)) attacker = null;
        float amount = (float) debt.getDouble("damage");
        // Remove before hurt so live death hooks or a nested event cannot replay a debt.
        data.remove(key);
        if (amount > 0 && Float.isFinite(amount) && player.isAlive())
            player.hurt(new DamageSource(holder, attacker), amount);
    }

    private static void tick(ServerTickEvent.Post event) {
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            long now = now(player);
            pay(player, TRANSFER, now);
            pay(player, DELAYED, now);
            var effect = EFFECTS.get(player.getUUID());
            if (effect != null) {
                if (effect.until() < now || !ArmorSetEquipment.active(player, effect.kind(), 4))
                    EFFECTS.remove(player.getUUID());
                else if (effect instanceof Sprout plant) tickSprout(player, plant, now);
                else if (now % 6 == 0 && effect instanceof Star star) mark(player, star.ground());
                else if (now % 6 == 0 && effect instanceof Gate gate) {
                    mark(player, gate.first());
                    mark(player, gate.second());
                }
            }
            boolean speed = ArmorSetCombat.tick(player);
            var equipped = ArmorSetEquipment.equipped(player, 2);
            ArmorSetEquipment.applyPassives(player, equipped, speed);
        }
    }

    private static void tickSprout(ServerPlayer player, Sprout plant, long now) {
        var rule = rule(Kind.QINGDI);
        if (now % 8 == 0) player.serverLevel().sendParticles(ParticleTypes.HAPPY_VILLAGER,
                plant.center().x, plant.center().y + .25, plant.center().z, 5, 1.3, .1, 1.3, 0);
        long age = now - plant.start();
        if (age <= 0 || age % rule.ticks("pulse") != 0) return;
        var target = injuredAlly(player, plant.center(), rule.number("range"), true);
        if (target != null) HealingRuntime.heal(target, plant.healing(), Kind.QINGDI.source());
    }

    private static void mark(ServerPlayer player, BlockPos spot) {
        if (!player.serverLevel().hasChunkAt(spot)) return;
        var at = arrival(spot);
        player.serverLevel().sendParticles(ParticleTypes.END_ROD, at.x, at.y + .2, at.z, 6, .22, .12, .22, .01);
    }

    private static void landed(LivingFallEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !event.isCanceled())
            ArmorSetCombat.landed(player, event.getDistance());
    }

    private static void equipmentChanged(LivingEquipmentChangeEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (event.getFrom().getItem() == event.getTo().getItem()) return;
        if (!(event.getFrom().getItem() instanceof ImmortalArmorItem)
                && !(event.getTo().getItem() instanceof ImmortalArmorItem)) return;
        var effect = EFFECTS.get(player.getUUID());
        if (effect != null && !ArmorSetEquipment.active(player, effect.kind(), 4)) EFFECTS.remove(player.getUUID());
        ArmorSetCombat.equipmentChanged(player);
        ArmorSetEquipment.applyPassives(player, ArmorSetEquipment.equipped(player, 2), false);
        if (!ArmorSetEquipment.active(player, Kind.JIUSE, 4)) ShieldRuntime.removeSource(player, Kind.JIUSE.source());
        ControlService.refreshSlow(player);
        CultivationService.clampSpiritualPower(player);
    }

    private static void clear(net.minecraft.world.entity.player.Player player) {
        EFFECTS.remove(player.getUUID());
        if (player instanceof ServerPlayer serverPlayer) ArmorSetCombat.clear(serverPlayer);
    }
}
