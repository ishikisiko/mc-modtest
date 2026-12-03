package com.example.yuanxian.talisman;

import com.example.yuanxian.combat.elemental.ElementalRules;
import com.example.yuanxian.combat.foundation.ControlService;
import com.example.yuanxian.combat.foundation.HealingRuntime;
import com.example.yuanxian.combat.foundation.ShieldRuntime;
import com.example.yuanxian.combat.runtime.CombatDamageService;
import com.example.yuanxian.cultivation.fate.FateDefenses;
import com.example.yuanxian.stats.DamageType;
import com.example.yuanxian.stats.runtime.ModStatsAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

final class TalismanBattle {
    private record Pulse(ServerLevel level, float amount, long next, int remaining) { }
    private static final Map<ServerPlayer, Pulse> HEALING = new IdentityHashMap<>();
    private record Modifier(ServerLevel level, AttributeInstance attribute, ResourceLocation id, long expires) { }
    private static final Map<LivingEntity, Map<ResourceLocation, Modifier>> MODIFIERS = new IdentityHashMap<>();
    private TalismanBattle() { }

    static void register() {
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent event) -> clear(event.getEntity()));
        NeoForge.EVENT_BUS.addListener((EntityLeaveLevelEvent event) -> {
            if (!event.getLevel().isClientSide() && event.getEntity() instanceof LivingEntity living) clear(living);
        });
    }

    static Runnable prepare(ServerPlayer p, TalismanContent.Variant variant, int quality) {
        var r = TalismanRules.get();
        var form = variant.form();
        int realm = variant.realm();
        var level = p.serverLevel();
        var id = ResourceLocation.fromNamespaceAndPath("yuanxian", "talisman_" + form.id());
        return switch (form) {
            case BLADE -> {
                double range = r.battle(form, "range", realm, quality);
                var aim = aim(p, range);
                float amount = (float) r.battle(form, "amount", realm, quality);
                yield () -> {
                    hitParticles(level, p.getEyePosition(), aim.end(), ParticleTypes.CRIT);
                    if (aim.target() != null)
                        CombatDamageService.hurtDerived(p, aim.target(), level.damageSources().indirectMagic(p, p), amount);
                };
            }
            case FLAME -> {
                double range = r.battle(form, "range", realm, quality);
                float amount = (float) r.battle(form, "amount", realm, quality);
                Vec3 eye = p.getEyePosition(), direction = p.getLookAngle();
                double cone = Math.cos(Math.toRadians(r.setting("flame_half_angle", 1, 90)));
                var targets = nearby(p, eye, range).stream()
                        .filter(t -> t.getBoundingBox().getCenter().subtract(eye).normalize().dot(direction) >= cone).toList();
                yield () -> {
                    level.sendParticles(ParticleTypes.FLAME, eye.x + direction.x * 2, eye.y + direction.y * 2,
                            eye.z + direction.z * 2, 24, .7, .45, .7, .06);
                    for (var target : targets)
                        CombatDamageService.hurtDerived(p, target, ElementalRules.source(p, DamageType.FIRE), amount);
                };
            }
            case FROST -> {
                var target = aim(p, r.use("range")).target();
                if (target == null) yield null;
                Vec3 center = target.getBoundingBox().getCenter();
                double radius = r.battle(form, "radius", realm, quality);
                int ticks = (int) r.battle(form, "ticks", realm, quality);
                double slow = r.setting("frost_slow", .01, .95);
                var targets = nearby(p, center, radius).stream().filter(t -> ControlService.canControl(p, t)).toList();
                if (targets.isEmpty()) yield null;
                yield () -> {
                    level.sendParticles(ParticleTypes.SNOWFLAKE, center.x, center.y, center.z, 28, radius / 2, .4, radius / 2, .02);
                    targets.forEach(t -> ControlService.slow(p, t, id, ticks, slow));
                };
            }
            case REPEL -> {
                double radius = r.battle(form, "radius", realm, quality);
                double strength = r.setting("repel_strength", .01, 4);
                var targets = nearby(p, p.position(), radius).stream()
                        .filter(t -> ControlService.canControl(p, t)
                                && !com.example.yuanxian.combat.runtime.StaggerResistant.resists(t)).toList();
                yield () -> {
                    level.sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + .3, p.getZ(), 20, radius / 2, .2, radius / 2, .04);
                    targets.forEach(t -> t.knockback(strength, p.getX() - t.getX(), p.getZ() - t.getZ()));
                };
            }
            case BREAK_SHIELD -> {
                var target = aim(p, r.use("range")).target();
                float amount = (float) r.battle(form, "amount", realm, quality);
                yield target == null || ShieldRuntime.total(target) <= 0 ? null : () -> ShieldRuntime.drain(target, amount);
            }
            case BREAK_ARMOR -> {
                var target = aim(p, r.use("range")).target();
                double amount = r.battle(form, "amount", realm, quality);
                var armor = target == null ? null : target.getAttribute(Attributes.ARMOR);
                yield armor == null || FateDefenses.immune(target) ? null
                        : () -> apply(target, armor, id, -amount, r.settingTicks("attribute_ticks"));
            }
            case IRON_SKIN -> {
                var defense = p.getAttribute(ModStatsAttributes.BODY_DEFENSE);
                double amount = r.battle(form, "amount", realm, quality);
                yield defense == null ? null : () -> apply(p, defense, id, amount, r.settingTicks("attribute_ticks"));
            }
            case POISE -> () -> ControlService.grantPoise(p, id, (int) r.battle(form, "ticks", realm, quality));
            case UNBIND -> ControlService.rootRemainingTicks(p) == 0 && ControlService.slowRemainingTicks(p) == 0
                    ? null : () -> ControlService.shortenMovement(p, (int) r.battle(form, "ticks", realm, quality));
            case HEAL -> p.getHealth() >= p.getMaxHealth() ? null
                    : () -> HealingRuntime.heal(p, (float) r.battle(form, "amount", realm, quality), id);
            case REGENERATION -> () -> HEALING.put(p, new Pulse(level, (float) r.battle(form, "amount", realm, quality),
                    p.getServer().overworld().getGameTime() + r.settingTicks("healing_interval"), r.settingTicks("healing_pulses")));
            default -> null;
        };
    }

    private record Aim(LivingEntity target, Vec3 end) { }

    private static Aim aim(ServerPlayer p, double range) {
        Vec3 start = p.getEyePosition(), end = start.add(p.getLookAngle().scale(range));
        var level = p.serverLevel();
        if (!TalismanRuntime.loadedLine(level, start, end)) return new Aim(null, start);
        Vec3 hit = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getLocation();
        var candidates = level.getEntitiesOfClass(LivingEntity.class, new AABB(start, hit).inflate(.3),
                target -> target != p && target.isPickable() && target.isAlive());
        return candidates.stream().map(target -> {
                    var box = target.getBoundingBox().inflate(target.getPickRadius());
                    return new Aim(target, box.contains(start) ? start : box.clip(start, hit).orElse(null));
                }).filter(contact -> contact.end != null)
                .min(Comparator.comparingDouble(contact -> contact.end.distanceToSqr(start)))
                .map(contact -> TalismanRuntime.hostile(p, contact.target) ? contact : new Aim(null, contact.end))
                .orElse(new Aim(null, hit));
    }

    private static List<LivingEntity> nearby(ServerPlayer p, Vec3 center, double radius) {
        Vec3 eye = p.getEyePosition();
        return p.serverLevel().getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius), t -> {
            Vec3 target = t.getBoundingBox().getCenter();
            return target.distanceToSqr(center) <= radius * radius && TalismanRuntime.hostile(p, t)
                    && TalismanRuntime.visible(p, eye, target);
        });
    }

    private static void hitParticles(ServerLevel level, Vec3 from, Vec3 to,
            net.minecraft.core.particles.SimpleParticleType particle) {
        int steps = (int) Math.ceil(from.distanceTo(to));
        for (int i = 1; i <= steps; i++) {
            Vec3 point = from.lerp(to, (double) i / steps);
            level.sendParticles(particle, point.x, point.y, point.z, 1, .06, .06, .06, 0);
        }
    }

    private static void apply(LivingEntity entity, AttributeInstance attribute, ResourceLocation id, double amount, int ticks) {
        attribute.addOrUpdateTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_VALUE));
        var level = (ServerLevel) entity.level();
        var expires = level.getServer().overworld().getGameTime() + ticks;
        MODIFIERS.computeIfAbsent(entity, ignored -> new HashMap<>()).put(id, new Modifier(level, attribute, id, expires));
    }

    static void tick(MinecraftServer server, long now) {
        MODIFIERS.entrySet().removeIf(entry -> {
            LivingEntity entity = entry.getKey();
            entry.getValue().values().removeIf(modifier -> {
                if (modifier.level.getServer() != server) return false;
                if (entity.isAlive() && !entity.isRemoved() && entity.level() == modifier.level && now < modifier.expires) return false;
                modifier.attribute.removeModifier(modifier.id);
                return true;
            });
            return entry.getValue().isEmpty();
        });
        int interval = TalismanRules.get().settingTicks("healing_interval");
        for (var player : new ArrayList<>(HEALING.keySet())) {
            var effect = HEALING.get(player);
            if (effect == null || effect.level.getServer() != server) continue;
            if (!player.isAlive() || player.isRemoved() || player.isSpectator() || player.level() != effect.level) {
                HEALING.remove(player);
            } else if (now >= effect.next) {
                if (effect.remaining == 1) HEALING.remove(player);
                else HEALING.put(player, new Pulse(effect.level, effect.amount, now + interval, effect.remaining - 1));
                HealingRuntime.heal(player, effect.amount, ResourceLocation.fromNamespaceAndPath("yuanxian", "talisman_regeneration"));
                effect.level.sendParticles(ParticleTypes.HEART, player.getX(), player.getY() + 1.7, player.getZ(), 1, .2, .1, .2, 0);
            }
        }
    }

    private static void clear(LivingEntity entity) {
        HEALING.remove(entity);
        var buffs = MODIFIERS.remove(entity);
        if (buffs != null) buffs.values().forEach(effect -> effect.attribute.removeModifier(effect.id));
    }

    static void stop(MinecraftServer server) {
        for (var entity : new ArrayList<>(MODIFIERS.keySet())) if (entity.getServer() == server) clear(entity);
        HEALING.values().removeIf(pulse -> pulse.level.getServer() == server);
    }
}
