package com.example.yuanxian.combat.session;

import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.elemental.ElementalActions;
import com.example.yuanxian.combat.elemental.ElementalRules;
import com.example.yuanxian.combat.elemental.ElementalSpell;
import com.example.yuanxian.combat.foundation.ControlRules;
import com.example.yuanxian.combat.foundation.ControlService;
import com.example.yuanxian.combat.foundation.HealingRuntime;
import com.example.yuanxian.combat.runtime.CombatCaster;
import com.example.yuanxian.combat.runtime.AirMovement;
import com.example.yuanxian.combat.runtime.AirStride;
import com.example.yuanxian.combat.runtime.CombatTargetLock;
import com.example.yuanxian.combat.runtime.CombatReactionService;
import com.example.yuanxian.combat.runtime.CombatStepService;
import com.example.yuanxian.combat.runtime.CombatTargets;
import com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth;
import com.example.yuanxian.cultivation.growth.TechniqueGrowthRuntime;
import com.example.yuanxian.stats.DamageType;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.entity.tactics.Footwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A cast's movement lives only as long as its CombatArtActions entry. */
final class ElementalTravel {
    private static final TagKey<Block> SOIL = TagKey.create(Registries.BLOCK,ResourceLocation.parse("yuanxian:earth_escape_ground"));
    private static final TagKey<Block> WOOD = TagKey.create(Registries.BLOCK,ResourceLocation.parse("yuanxian:wood_escape_anchor"));
    private static final double SUPPORT = .55;

    private final LivingEntity caster;
    private final ArtDefinition art;
    private final ElementalSpell spell;
    private final Vec3 direction;
    private final WoodExit exit;
    private final double distance;
    private final boolean airborne;
    private boolean traveling;
    private boolean finished;
    private boolean awarded;
    private Vec3 departure;

    private ElementalTravel(LivingEntity caster, ArtDefinition art, ElementalSpell spell, Vec3 direction,
                            double distance, WoodExit exit) {
        this.caster = caster;
        this.art = art;
        this.spell = spell;
        this.direction = direction;
        this.distance = distance;
        airborne = AirMovement.airborne(caster);
        this.exit = exit;
    }

    /** Reject missing terrain or endpoints before spending power or starting cooldown. */
    static ElementalTravel prepare(LivingEntity caster, ArtDefinition art, TechniqueCombatGrowth growth) {
        var spell = art.elemental().orElseThrow().grown(growth);
        if (spell.role().equals("aura"))
            return new ElementalTravel(caster,art,spell,Vec3.ZERO,0,null);
        if (caster.isVehicle() || caster.isPassenger()) return refuse(caster,"escape_blocked");
        if (ControlService.isRooted(caster) && spell.element() != DamageType.WATER)
            return refuse(caster,"escape_rooted");
        if (spell.element() == DamageType.WOOD) {
            var exit = WoodExit.find(caster,spell);
            if (exit == null) return refuse(caster,"escape_vine");
            return new ElementalTravel(caster,art,spell,Vec3.ZERO,0,exit);
        }
        if (spell.element() == DamageType.EARTH && !soil(caster,caster.position()))
            return refuse(caster,"escape_soil");
        boolean air = AirMovement.airborne(caster);
        Vec3 direction = Vec3.directionFromRotation(0,caster.getYRot());
        if (air) direction = CombatTargetLock.airDirection(caster, CombatTargetLock.point(caster), spell.range());
        if (spell.element() == DamageType.FIRE) direction = direction.scale(-1);
        double distance = air ? AirStride.safeDistance((ServerPlayer) caster, direction, spell.range())
                : spell.element() == DamageType.FIRE
                ? CombatStepService.supportedGroundDistance(caster,direction,spell.range(),SUPPORT)
                : spell.range();
        if (distance < .1) return refuse(caster,"escape_blocked");
        if (caster instanceof NpcEntity npc) {
            Vec3 destination = caster.position().add(direction.scale(distance));
            if (!Footwork.fits(npc, destination, Footwork.Medium.GROUND)
                    || !npc.tactics().withinPursuit(destination)) return null;
        }
        var travel = new ElementalTravel(caster,art,spell,direction,distance,null);
        // Check the actual first step, including headroom for the jump and soil under the path.
        if (travel.nextStep(0,caster.getY()).lengthSqr() == 0)
            return refuse(caster,"escape_blocked");
        return travel;
    }

    private static ElementalTravel refuse(LivingEntity caster, String reason) {
        CombatArtActions.refuse(caster,reason,Component.empty());
        return null;
    }

    private static boolean soil(LivingEntity caster, Vec3 at) {
        var floor = BlockPos.containing(at.add(0,-.05,0));
        return caster.level().hasChunkAt(floor) && caster.level().getBlockState(floor).is(SOIL);
    }

    boolean protectedBy(DamageType element) {
        return traveling && spell.element() == element && !finished && CombatCaster.active(caster);
    }

    boolean moving() { return traveling && !finished; }

    /** Return true only for visible launch/arrival cues, not once per intermediate frame. */
    boolean resolve(CombatSession session, int frame, double base, TechniqueCombatGrowth growth) {
        int step = frame - spell.windup();
        if (finished || step < 0 || step >= spell.pulses()) return false;
        if (spell.role().equals("aura")) {
            ElementalFields.circle(caster,art,spell,caster.position(),base*growth.damage());
            finished = true;
            return true;
        }
        if (step == 0) {
            departure = caster.position();
            if (spell.element() == DamageType.WATER) {
                ControlService.shortenMovement(caster,ControlRules.get().maximumTicks());
                CombatReactionService.cleanse(caster);
            }
        }
        if (caster.isVehicle() || caster.isPassenger() || ControlService.isRooted(caster)) {
            finished = true;
            return false;
        }
        if (exit != null) {
            finished = true;
            if (!exit.valid(caster,spell)) return false;
            var at = exit.landing();
            caster.teleportTo(at.x,at.y,at.z);
            if (caster.position().distanceToSqr(at) > .01) return false;
            caster.fallDistance = 0;
            HealingRuntime.healCapped(caster,(float)(caster.getMaxHealth()
                    * ElementalRules.number("wood_recovery_fraction",0,1)),art.id());
            GoldenCoreGeometry.markRing(caster,art,departure,1,false);
            award();
            return true;
        }
        var from = caster.position();
        boolean completeStep = move(step);
        var to = caster.position();
        if (from.distanceToSqr(to) > 1e-6) {
            traveling = true;
            trail(from,to);
            if (spell.element() == DamageType.METAL) strike(session,from,to,base,growth);
            if (step == 0 && spell.element() == DamageType.FIRE)
                ElementalFields.circle(caster,art,spell,departure,base*growth.damage());
        }
        if (!completeStep || step+1 == spell.pulses()) {
            if (traveling && session.hasActiveAction() && CombatCaster.active(caster)) land(session,to);
            finished = true;
        }
        return traveling && (step == 0 || finished);
    }

    private Vec3 nextStep(int step, double launchY) {
        double requested = distance / spell.pulses();
        if (airborne) return direction.scale(AirStride.safeDistance((ServerPlayer) caster, direction, requested));
        if (spell.element() == DamageType.FIRE) {
            double progress = (step+1.0)/spell.pulses();
            double height = ElementalRules.number("fire_leap_height",0,4) * 4 * progress * (1-progress);
            double dy = launchY + height - caster.getY();
            Vec3 delta = direction.scale(requested).add(0,dy,0);
            var swept = caster.getBoundingBox().expandTowards(delta).deflate(1e-5);
            if (!caster.level().hasChunksAt(BlockPos.containing(swept.minX,swept.minY,swept.minZ),
                    BlockPos.containing(swept.maxX,swept.maxY,swept.maxZ))
                    || !caster.level().getWorldBorder().isWithinBounds(swept)
                    || !caster.level().noCollision(caster,swept)) return Vec3.ZERO;
            return delta;
        }
        double safe = CombatStepService.supportedGroundDistance(caster,direction,requested,SUPPORT);
        if (spell.element() == DamageType.EARTH) {
            for (double d=0; d<safe; d+=.25) {
                if (!soil(caster,caster.position().add(direction.scale(d)))) return Vec3.ZERO;
            }
            if (!soil(caster,caster.position().add(direction.scale(safe)))) return Vec3.ZERO;
        }
        return direction.scale(safe);
    }

    private boolean move(int step) {
        Vec3 delta = nextStep(step,departure.y);
        if (delta.lengthSqr() == 0) return false;
        if (caster instanceof NpcEntity npc && !Footwork.inBounds(npc, caster.position().add(delta))) return false;
        Vec3 before = caster.position();
        caster.setDeltaMovement(Vec3.ZERO);
        caster.move(MoverType.SELF,delta);
        if (caster instanceof ServerPlayer player && player.position().distanceToSqr(before)>1e-6)
            player.connection.teleport(player.getX(),player.getY(),player.getZ(),player.getYRot(),player.getXRot());
        Vec3 expected = direction.scale(distance / spell.pulses());
        var error = caster.position().subtract(before).subtract(expected);
        return (airborne ? error.lengthSqr() : error.horizontalDistanceSqr()) < 1e-5;
    }

    private void trail(Vec3 from, Vec3 to) {
        var level = CombatCaster.level(caster);
        switch (spell.element()) {
            case METAL -> GoldenCoreGeometry.markLine(caster,art,from.add(0,.7,0),to.add(0,.7,0),false,5);
            case WATER -> level.sendParticles(ParticleTypes.SPLASH,to.x,to.y+.3,to.z,12,.4,.35,.4,.08);
            case FIRE -> level.sendParticles(ParticleTypes.FLAME,to.x,to.y+.35,to.z,6,.3,.4,.3,.04);
            case EARTH -> level.sendParticles(ParticleTypes.POOF,to.x,to.y+.15,to.z,7,.4,.12,.4,.02);
            default -> { }
        }
    }

    private void strike(CombatSession session, Vec3 from, Vec3 to, double base, TechniqueCombatGrowth growth) {
        var strip = new GoldenCoreGeometry.Strip(from,to,2*spell.radius());
        for (var target : GoldenCoreGeometry.inStrip(caster,session,strip)) {
            if (!session.hasActiveAction() || session.remainingTargetCapacity(spell.targets()) == 0) break;
            if (!session.markAttempted(CombatTargets.hitId(target))) continue;
            if (RealmArtCombat.hit(caster,target,art,session,spell.damage()*growth.damage(),base,!awarded) > 0) award();
        }
    }

    private void land(CombatSession session, Vec3 at) {
        if (spell.element() == DamageType.WATER) {
            ElementalFields.circle(caster,art,spell,at,0);
        } else if (spell.element() == DamageType.EARTH) {
            for (var target : com.example.yuanxian.combat.runtime.LockedSwordTargets.inArray(
                    caster,session,at,spell.radius(),spell.targets())) ElementalActions.push(caster,target,at,spell.push());
            award();
        }
    }

    private void award() {
        if (awarded) return;
        awarded = true;
        TechniqueGrowthRuntime.hit(caster,art.id());
    }

    /** A real or spell-grown plant is required at each end. Never replace or break the plant. */
    private record WoodExit(BlockPos block, Vec3 root, Vec3 landing) {
        static WoodExit find(LivingEntity caster, ElementalSpell spell) {
            if (!nearPlant(caster)) return null;
            Vec3 eye = caster.getEyePosition(), look = caster.getLookAngle();
            var hit = GoldenCoreGeometry.clip(caster,eye,eye.add(look.scale(spell.range())));
            if (hit == null) return null;
            double reach = eye.distanceTo(hit.getLocation());
            double start = ElementalRules.number("wood_entry_radius",.5,6);
            var roots = ElementalFields.roots(caster);
            for (double d=start; d<reach+.25; d+=.25) {
                var at = eye.add(look.scale(Math.min(d,reach)));
                var pos = BlockPos.containing(at);
                if (plant(caster,pos)) {
                    var exit = beside(caster,pos,Vec3.atCenterOf(pos),spell);
                    if (exit != null) return exit;
                }
                for (var root : roots) {
                    if (root.add(0,1,0).distanceToSqr(at) <= spell.radius()*spell.radius()) {
                        var exit = beside(caster,null,root,spell);
                        if (exit != null) return exit;
                    }
                }
            }
            if (hit.getType() == HitResult.Type.BLOCK && plant(caster,hit.getBlockPos()))
                return beside(caster,hit.getBlockPos(),Vec3.atCenterOf(hit.getBlockPos()),spell);
            return null;
        }

        private static WoodExit beside(LivingEntity caster, BlockPos block, Vec3 plant, ElementalSpell spell) {
            if (plant.distanceTo(caster.position()) <= ElementalRules.number("wood_entry_radius",.5,6)) return null;
            var toward = GoldenCoreGeometry.horizontal(caster.position().subtract(plant));
            for (double offset : new double[]{0,Math.PI/2,-Math.PI/2,Math.PI}) {
                var side = toward.yRot((float)offset);
                var candidate = plant.add(side.scale(block == null ? 0 : 1.1));
                for (int down=0; down<=3; down++) {
                    var floor = GoldenCoreGeometry.ground(caster,candidate.add(0,-down,0));
                    if (floor != null && safe(caster,floor,spell.range())) return new WoodExit(block,plant,floor);
                }
                if (block == null) break;
            }
            return null;
        }

        boolean valid(LivingEntity caster, ElementalSpell spell) {
            return nearPlant(caster) && (block == null ? ElementalFields.roots(caster).contains(root) : plant(caster,block))
                    && safe(caster,landing,spell.range());
        }

        private static boolean safe(LivingEntity caster, Vec3 at, double range) {
            if (caster instanceof NpcEntity npc && (!Footwork.inBounds(npc, at) || !npc.tactics().withinPursuit(at))) return false;
            var box = caster.getBoundingBox().move(at.subtract(caster.position())).deflate(1e-5);
            var level = caster.level();
            return at.distanceToSqr(caster.position()) <= range*range
                    && level.hasChunksAt(BlockPos.containing(box.minX,box.minY,box.minZ),
                            BlockPos.containing(box.maxX,box.maxY,box.maxZ))
                    && level.getWorldBorder().isWithinBounds(box) && level.noCollision(caster,box)
                    && !level.noCollision(caster,box.move(0,-.1,0)) && level.getFluidState(BlockPos.containing(at)).isEmpty()
                    && GoldenCoreGeometry.clear(caster,caster.getEyePosition(),at.add(0,caster.getEyeHeight(),0));
        }

        private static boolean plant(LivingEntity caster, BlockPos pos) {
            return caster.level().hasChunkAt(pos) && caster.level().getBlockState(pos).is(WOOD);
        }

        private static boolean nearPlant(LivingEntity caster) {
            double r = ElementalRules.number("wood_entry_radius",.5,6);
            var center = caster.position().add(0,.8,0);
            for (var root : ElementalFields.roots(caster)) {
                if (root.distanceToSqr(caster.position()) <= r*r && GoldenCoreGeometry.clear(caster,center,root.add(0,.5,0))) return true;
            }
            for (var pos : BlockPos.betweenClosed(BlockPos.containing(center.add(-r,-r,-r)),
                    BlockPos.containing(center.add(r,r,r)))) {
                var point = Vec3.atCenterOf(pos);
                if (center.distanceToSqr(point)>r*r || !plant(caster,pos)) continue;
                var hit = GoldenCoreGeometry.clip(caster,center,point);
                if (hit != null && (hit.getType()==HitResult.Type.MISS || hit.getBlockPos().equals(pos))) return true;
            }
            return false;
        }
    }
}
