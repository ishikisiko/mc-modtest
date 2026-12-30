package com.example.yuanxian.client.combat;

import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.art.LockedSwordDefinition;
import com.example.yuanxian.combat.art.MentorshipSwordArt;
import com.example.yuanxian.combat.art.RealmArtTimeline;
import com.example.yuanxian.combat.definition.AttackMoveDefinition;
import com.example.yuanxian.combat.definition.CombatSkillDefinition;
import com.example.yuanxian.combat.definition.CombatStyles;
import com.example.yuanxian.combat.elemental.ElementalRules;
import com.example.yuanxian.combat.elemental.ElementalSpell;
import com.example.yuanxian.combat.runtime.AirMovementRules;
import com.example.yuanxian.cultivation.data.HeartMethod;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.data.TechniqueEffects;
import com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth;
import com.example.yuanxian.cultivation.technique.HeartTechniques;
import com.example.yuanxian.item.ModItems;
import com.example.yuanxian.legacy.LegacyRules;
import com.example.yuanxian.stats.DamageType;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import static com.example.yuanxian.client.combat.TechniqueStage.*;

/** 功法界面和比试院共用整招演示；绘制不向世界添加实体。 */
public final class TechniqueDemo {
    private interface Animation { void draw(GuiGraphics g, double tick); }
    private record Clip(double length, Animation animation) {}
    private final ResourceLocation id;
    private final TechniqueCombatGrowth growth;
    final TechniqueActor actor;
    private final TechniqueStage stage = new TechniqueStage();
    private final int color;
    private final Clip clip;

    public TechniqueDemo(ResourceLocation id, TechniqueDefinition definition, TechniqueCombatGrowth growth, int elementColor) {
        this.id = id;
        this.growth = growth;
        var effects = definition.effects().orElse(TechniqueEffects.NONE);
        var heart = HeartTechniques.method(definition).orElse(null);
        var art = ArtDefinition.find(id).orElse(null);
        var legacy = LegacyRules.get().art(id).orElse(null);
        var wave = effects.active().flatMap(active -> CombatStyles.bundled().skill(active.skill())).orElse(null);
        String family = effects.guard().map(TechniqueEffects.Guard::weapon).orElse("");
        if (heart != null) family = heart.direction().getSerializedName();
        if (art != null) family = art.family();
        if (wave != null || legacy != null && legacy.mode().equals("sword")) family = "sword";
        actor = new TechniqueActor(family);
        color = art == null ? elementColor : Math.round(art.red() * 255) << 16
                | Math.round(art.green() * 255) << 8 | Math.round(art.blue() * 255);
        if (art != null && art.realmTimeline().isPresent()) clip = timeline(art.realmTimeline().get());
        else if (legacy != null) clip = legacy(legacy);
        else if (art != null && art.elemental().isPresent()) clip = elemental(art, art.elemental().get().grown(growth));
        else if (art != null && art.lock().isPresent()) clip = locked(art.lock().get());
        else if (art != null) clip = weapon(art);
        else if (wave != null) clip = swordQi(growth.wave(wave, id));
        else if (AirMovementRules.isManual(id)) clip = airMovement();
        else if (effects.movement().isPresent()) clip = dodge(growth.dodge(effects.movement().get()));
        else if (effects.guard().isPresent()) clip = guard(effects.guard().get().allAround());
        else clip = heart(heart);
    }

    public void draw(GuiGraphics g, int x, int y, int width, int height, double elapsed) {
        draw(g, x, y, width, height, elapsed, 0xff101e28, 0xff2d4845, 0x225e928a);
    }

    /** 比试院直接使用世界坐标；不创建面板、不循环，也不改变正常战斗的姿态。 */
    void project(GuiGraphics g, double elapsed, int duration) {
        actor.reset();
        clip.animation().draw(g, Math.clamp(elapsed / duration, 0, 1) * clip.length());
    }

    /** 底色和地格由所在的界面决定。 */
    public void draw(GuiGraphics g, int x, int y, int width, int height, double elapsed, int sky, int ground, int grid) {
        double tick = elapsed % (clip.length() + 10);
        stage.begin(g, x, y, width, height, sky, ground, grid);
        try {
            actor.reset();
            clip.animation().draw(g, Math.min(tick, clip.length()));
        } finally {
            stage.end(g);
        }
        int progress = (int) Math.round(width * Math.min(1, tick / clip.length()));
        g.fill(x, y + height - 1, x + progress, y + height, tint(color, .9));
    }

    private void figure(GuiGraphics g, Vec3 pos, int tint, boolean armed) {
        var poses = g.pose();
        poses.pushPose();
        poses.translate(pos.x, pos.y, pos.z);
        float scale = stage.actorScale();
        ring(g, 0, .02, .45 * scale, .035 * scale, 0x8ce2c589);
        actor.draw(g, scale, tint, armed);
        poses.popPose();
    }

    private Clip timeline(RealmArtTimeline art) {
        stage.frame(art, growth);
        return new Clip(art.length(), (g, tick) -> {
            actor.perform(RealmArtPoses.at(id.getPath(), (float) tick));
            actor.attack = new NpcCombatPresentation.Pose(id.getPath(), (float) tick, 0);
            Vec3 position = Vec3.ZERO;
            if (art.ride()) {
                int i = Math.min((int) tick, art.length() - 1);
                position = art.movement().get(i).lerp(art.movement().get(i + 1), tick - i);
            }
            figure(g, position, -1, true);
            if (id.getPath().equals("rishi_jianlun")) g.pose().translate(position.x, position.y, position.z);
            realm(g, art, tick, growth);
        });
    }

    private Clip weapon(ArtDefinition art) {
        var sword = MentorshipSwordArt.find(id).orElse(null);
        if (sword != null) return swordFormation(art, sword);
        record Swing(double start, double z, double distance, AttackMoveDefinition move,
                     List<ArtRibbonShape.Quad> mesh, float scaleX, float scaleZ) {}
        var swings = new ArrayList<Swing>();
        double start = 0, z = 0;
        for (int i = 0; i < art.phases().size(); i++) {
            // 只取原招的动作时刻。升炼后的步幅和枪芒长度可能超过基础招式的录入上限，
            // 在局部坐标里缩放，不拿成长后的尺寸重新构造基础动作。
            var base = art.phases().get(i);
            var phase = growth.phase(base);
            var move = art.move(i, 1);
            var mesh = ArtRibbonShape.mesh(base.fx(), base.reach(), phase.shape().equals("ring") ? 360 : phase.arc(),
                    base.height(), base.width(), art.particleCount(), false);
            float scaleZ = (float) (phase.reach() / base.reach());
            float scaleX = phase.shape().equals("line") ? (float) (phase.width() / base.width()) : scaleZ;
            double distance = phase.stepDistance() > 0 ? phase.stepDistance()
                    : move.step().map(step -> step.maximumDistance()).orElse(0.0);
            swings.add(new Swing(start, z, distance, move, mesh, scaleX, scaleZ));
            z += distance;
            int recovery = move.totalTicks() - move.activeEndTick() - 1;
            start += i == art.phases().size() - 1 && i > 0 ? move.activeEndTick() + 1 + growth.recovery(recovery) : move.totalTicks();
            if (phase.shape().equals("line")) stage.area(z + phase.reach(), phase.width(), phase.height() + 1);
            else stage.area(z, phase.reach(), phase.height() + 1);
        }
        return new Clip(start, (g, tick) -> {
            Swing swing = swings.getFirst();
            for (var next : swings) if (next.start() <= tick) swing = next;
            double time = tick - swing.start();
            var move = swing.move();
            var step = move.step().orElse(null);
            double advance = step == null ? 0 : swing.distance() * unit(time - step.actionTick());
            g.pose().translate(0, 0, swing.z() + advance);
            actor.strike(move.id(), time, move.activeStartTick());
            figure(g, Vec3.ZERO, -1, true);
            if (time < move.activeStartTick() && swing.start() == 0 && art.guardReduction() > 0)
                shield(g, false, .8);
            double fade = 1 - Math.max(0, time - move.activeEndTick()) / art.fxLifetimeTicks();
            if (time >= move.activeStartTick() && fade > 0) {
                g.pose().scale(swing.scaleX(), 1, swing.scaleZ());
                ribbons(g, swing.mesh(), color, fade);
            }
        });
    }

    /** 亲传卷起手后，飞剑和剑阵仍按各自的持续时间、范围和间隔运行。 */
    private Clip swordFormation(ArtDefinition art, MentorshipSwordArt sword) {
        var swing = art.move(0, 1);
        int duration = Math.max(swing.totalTicks(), swing.activeStartTick() + sword.durationTicks());
        boolean sweep = sword.kind() == MentorshipSwordArt.Kind.SWEEP;
        double radius = sweep ? growth.width(sword.radius()) : growth.radius(sword.radius());
        double range = switch (sword.kind()) {
            case SWEEP -> growth.reach(sword.range());
            case SANCTUARY -> Math.min(growth.reach(sword.range()), radius + 2);
            default -> sword.range();
        };
        var wave = sweep ? SwordQiWaveShape.mesh(radius, sword.halfHeight()) : List.<SwordQiWaveShape.Quad>of();
        stage.area(range, radius, sword.kind() == MentorshipSwordArt.Kind.BARRAGE ? 5 : 3);
        return new Clip(duration, (g, tick) -> {
            if (tick < swing.totalTicks()) actor.strike(swing.id(), tick, swing.activeStartTick());
            figure(g, Vec3.ZERO, -1, true);
            double age = tick - swing.activeStartTick();
            if (age < 0 || age >= sword.durationTicks()) return;
            if (sweep) {
                g.pose().translate(0, art.phases().getFirst().height(), range * age / sword.durationTicks());
                wave(g, wave);
                return;
            }
            g.pose().translate(0, 0, range);
            ribbons(g, MentorshipSwordShape.mesh(sword, radius, age), color, 1);
        });
    }

    private Clip locked(LockedSwordDefinition lock) {
        var swing = ArtDefinition.find(id).orElseThrow().phases().getFirst().moveId();
        double radius = growth.radius(lock.radius());
        double target = Math.min(growth.reach(lock.range()), radius + 5);
        stage.area(target, radius, lock.visual().swordTop() + 1);
        return new Clip(lock.totalTicks(), (g, tick) -> {
            actor.strike(swing, tick, lock.firstStrike());
            figure(g, Vec3.ZERO, -1, true);
            g.pose().translate(0, 0, target);
            boolean warning = tick < lock.firstStrike();
            double alpha = warning ? .6 : 1 - unit((tick - lock.lastStrike()) / lock.recovery());
            ribbons(g, LockedSwordShape.mesh(lock, warning, (int) tick, radius), color, alpha);
        });
    }

    private Clip swordQi(CombatSkillDefinition wave) {
        double reach = wave.range(255);
        double width = wave.halfWidth() * wave.scale(255);
        var mesh = SwordQiWaveShape.mesh(width, wave.halfHeight() * wave.scale(255));
        int launch = wave.chargeTicks() + wave.releaseDelay(255);
        stage.area(reach, width, wave.launchHeight() * 2);
        return new Clip(launch + wave.travelTicks(255), (g, tick) -> {
            double arm = tick < wave.chargeTicks() ? wave.chargePoseTick(tick)
                    : tick - wave.chargeTicks() + wave.releaseAnimationOffset(255);
            actor.strike(wave.feedbackMove(), arm, wave.releaseTicks());
            figure(g, Vec3.ZERO, -1, true);
            if (tick < launch) {
                ring(g, 0, .1, .55 + unit(tick / wave.chargeTicks()), .075, tint(color, .9));
            } else {
                g.pose().translate(0, wave.launchHeight(), Math.min(reach, (tick - launch) * wave.speed()));
                wave(g, mesh);
            }
        });
    }

    private Clip elemental(ArtDefinition art, ElementalSpell spell) {
        if (spell.role().equals("escape")) return travel(spell);
        var warning = ElementalShape.mesh(spell, true, 0, art.particleCount());
        var release = ElementalShape.mesh(spell, false, 0, art.particleCount());
        double radius = spell.footprintRadius();
        double target = spell.casterCentered() ? 0 : Math.min(spell.range(), 6 + radius);
        stage.area(target, radius, 3);
        boolean aura = spell.role().equals("aura");
        double end = aura ? spell.windup() + ElementalRules.integer("fire_ring_ticks", 1, 1200) : spell.totalTicks();
        return new Clip(end, (g, tick) -> {
            actor.strike(art.phases().getFirst().moveId(), tick, spell.windup());
            figure(g, Vec3.ZERO, -1, false);
            double age = tick - spell.windup();
            if (age < 0) {
                g.pose().translate(0, 0, target);
                ribbons(g, warning, color, .75);
                return;
            }
            if (spell.projectile() || spell.shape().equals("ray")) {
                double travel = spell.projectile() ? Math.max(1, spell.recovery() - 1) : 1;
                double distance = unit(age / travel) * target;
                double tail = spell.projectile() ? Math.max(0, distance - 2) : 0;
                stroke(g, new Vec3(0, 1.1, tail), new Vec3(0, 1.1, distance), .10, tint(color, .92));
                stroke(g, new Vec3(0, 1.1, tail), new Vec3(0, 1.1, distance), .045, 0xfffff7ca);
                targetPulse(g, distance, age / travel, spell.radius());
                return;
            }
            double pulse = aura ? age / 16 % 1 : (age - Math.min(spell.pulses() - 1,
                    (int) (age / spell.interval())) * spell.interval()) / art.fxLifetimeTicks();
            g.pose().translate(0, 0, target);
            float expand = (float) (.68 + .32 * unit(pulse * 3));
            g.pose().scale(expand, expand, expand);
            if (aura) g.pose().mulPose(Axis.YP.rotationDegrees((float) age * 5));
            ribbons(g, release, color, aura ? .85 : 1 - unit(pulse));
        });
    }

    private Clip travel(ElementalSpell spell) {
        boolean retreat = spell.element() == DamageType.FIRE;
        double end = spell.range() * (retreat ? -1 : 1);
        double leap = retreat ? ElementalRules.number("fire_leap_height", 0, 4) : 0;
        stage.area(end, spell.radius(), 2.3 + leap);
        var mesh = ElementalShape.mesh(spell, false, 0, 20);
        return new Clip(spell.totalTicks(), (g, tick) -> {
            double progress = unit((tick - spell.windup()) / spell.pulses());
            double airborne = 4 * progress * (1 - progress);
            actor.defend(ClientDefense.dodgePose(id.getPath(), (float) airborne, retreat ? Math.PI : 0));
            var to = new Vec3(0, airborne * leap, progress * end);
            figure(g, to, -1, false);
            if (progress == 0) return;
            stroke(g, new Vec3(0, .6, 0), to.add(0, .6, 0), .12, tint(color, .75));
            if (!retreat) g.pose().translate(0, 0, to.z);
            ribbons(g, mesh, color, .8);
        });
    }

    private Clip airMovement() {
        boolean step = id.equals(AirMovementRules.STEP);
        boolean sky = id.equals(AirMovementRules.SKY);
        double reach = step ? 6 : sky ? 12 : 7;
        stage.area(reach, 1, 5.8);
        stage.include(new Vec3(0, 5.8, 0));
        return new Clip(step ? 34 : 52, (g, tick) -> {
            String clip;
            double start, height, progress;
            float lean = 0;
            if (step) {
                progress = unit(tick / 22);
                height = 3.3 * 4 * progress * (1 - progress);
                start = tick < 12 ? 0 : tick < 22 ? 12 : 22;
                clip = tick < 12 ? "air_step_right" : tick < 22 ? "air_fall" : "air_land";
            } else {
                progress = unit((tick - 22) / 20);
                height = unit(tick / 9) * 2.6 + .12 * Math.sin(tick * .35);
                if (tick < 12) {
                    start = 0;
                    clip = sky ? "air_step_high" : "float_rise";
                } else if (tick < 22 || tick >= 42) {
                    start = tick < 22 ? 12 : 42;
                    clip = sky ? "sky_hover" : "float_hover";
                } else {
                    start = 22;
                    clip = sky ? "sky_fly" : "float_move";
                    lean = (float) (Math.sin(progress * Math.PI) * (sky ? 78 : 26));
                }
            }
            var posture = RealmArtPoses.basicPose(clip, (float) (tick - start));
            actor.perform(posture);
            if (posture != null) {
                float rad = net.minecraft.util.Mth.DEG_TO_RAD;
                actor.defense = new ClientDefense.Pose(1, posture.lean() * rad, -posture.twist() * rad,
                        0, posture.right() * rad, posture.left() * rad, -posture.rightRoll() * rad);
            }
            var poses = g.pose();
            poses.pushPose();
            poses.translate(0, height + 1, reach * progress);
            poses.mulPose(Axis.XP.rotationDegrees(lean));
            poses.translate(0, -1, 0);
            actor.draw(g, stage.actorScale(), -1, false);
            poses.popPose();
            if (tick < 10) ring(g, 0, .05, .42 + tick * .08, .035, tint(color, 1 - tick / 10));
        });
    }

    private Clip dodge(TechniqueEffects.Movement move) {
        stage.area(move.dashDistance(), 1, 2.3);
        return new Clip(12 + move.invulnerableTicks(), (g, tick) -> {
            double p = unit((tick - 4) / Math.max(1, move.invulnerableTicks()));
            double travel = move.dashDistance() * p;
            actor.defend(ClientDefense.dodgePose(id.getPath(), (float) Math.sin(p * Math.PI), 0));
            for (int i = 1; i <= 3 && p > 0 && p < 1; i++)
                figure(g, new Vec3(0, 0, travel * (1 - i * .22)), tint(color, .42 - i * .09), false);
            figure(g, new Vec3(0, 0, travel), -1, false);
        });
    }

    private Clip guard(boolean allAround) {
        stage.area(3, 1, 2);
        return new Clip(30, (g, tick) -> {
            double raised = unit(tick / 4) * unit((30 - tick) / 5);
            double recoil = unit(1 - Math.abs(tick - 14) / 4);
            actor.defend(ClientDefense.guardPose(id.getPath(), (float) raised, (float) recoil));
            figure(g, Vec3.ZERO, -1, true);
            shield(g, allAround, raised * (.48 + .5 * recoil));
            if (tick >= 5 && tick <= 14) {
                double z = .75 + (14 - tick) * .35;
                stroke(g, new Vec3(0, 1, z), new Vec3(0, 1, z + .9), .07, 0xffffc17c);
            }
            if (tick >= 14) targetPulse(g, .75, (tick - 14) / 8, .95);
        });
    }

    private Clip heart(HeartMethod method) {
        if (method instanceof HeartMethod.Defense) return guard(true);
        if (method instanceof HeartMethod.Attack attack) {
            stage.area(2.5, 1.6, 2.2);
            var mesh = ArtRibbonShape.mesh(attack.direction() == HeartMethod.Direction.SPEAR ? "helix" : "arc",
                    3, 115, 1, .45, 24, false);
            return new Clip(27, (g, tick) -> {
                actor.strike(id, tick, 11);
                figure(g, Vec3.ZERO, -1, true);
                double phase = (tick - 10) / 10;
                if (phase >= 0 && phase < 1) {
                    if (attack.direction() == HeartMethod.Direction.SPELL) {
                        double az = 3 * unit(phase * 1.6);
                        stroke(g, new Vec3(0, 1, Math.max(0, az - .75)), new Vec3(0, 1, az), .11, tint(color, 1));
                    } else ribbons(g, mesh, color, 1 - phase);
                    targetPulse(g, 3, phase, .85);
                }
            });
        }
        return new Clip(60, (g, tick) -> {
            actor.meditate(tick);
            figure(g, Vec3.ZERO, -1, false);
            for (int i = 0; i < 12; i++) {
                double turn = tick * Math.PI / 15 + i * Math.PI / 6;
                double r = 1.3 - (tick / 30 + i / 12.0) % 1;
                Vec3 point = new Vec3(Math.cos(turn) * r, .18 + (1.3 - r) * .8, Math.sin(turn) * r);
                stroke(g, point, point.add(0, .12, 0), .042, tint(color, .93));
            }
            ring(g, 0, .05, 1 + .17 * Math.sin(tick * Math.PI / 15), .03, tint(color, .87));
        });
    }

    private void shield(GuiGraphics g, boolean allAround, double alpha) {
        if (allAround) {
            for (int i = 0; i < 3; i++) ring(g, 0, .35 + i * .51, i == 1 ? .97 : .81, .045, tint(color, alpha));
        } else ribbons(g, ArtRibbonShape.mesh("ring", 1, 360, 1, .15, 32, true), color, alpha);
    }

    private Clip legacy(LegacyRules.Art art) {
        double distance = Math.min(8, growth.reach(art.range()));
        double radius = growth.radius(art.radius());
        stage.area(distance, radius, 3);
        boolean sword = art.mode().equals("sword");
        var item = sword ? new ItemStack(ModItems.QINGFENG_SWORD.get())
                : art.item().map(key -> new ItemStack(BuiltInRegistries.ITEM.get(key))).orElse(ItemStack.EMPTY);
        double out = sword ? distance / art.speed() : 0;
        double length = sword ? out + distance / art.returnSpeed() + 12 : Math.min(44, art.duration());
        return new Clip(length, (g, tick) -> {
            actor.strike(id, tick, 6);
            if (art.mode().equals("shadow")) {
                double p = unit((tick - 5) / 5) - unit((tick - 25) / 5);
                figure(g, Vec3.ZERO, tint(color, .48), false);
                figure(g, new Vec3(0, 0, p * distance), -1, false);
                return;
            }
            figure(g, Vec3.ZERO, -1, sword && tick < 6);
            if (tick < 6) return;
            double age = tick - 6;
            if (sword) {
                double z = Math.max(0, Math.min(age * art.speed(), distance - (age - out) * art.returnSpeed()));
                g.pose().translate(0, 1, z);
                g.pose().mulPose(Axis.XP.rotationDegrees(age > out ? -90 : 90));
            } else if (art.mode().equals("fire")) {
                targetPulse(g, distance, unit((age - 14) / 14), radius);
                ring(g, distance, .2, age < 14 ? .36 : radius * unit((age - 14) / 10), .09, tint(color, .9));
                return;
            } else {
                double phase = age / LegacyRules.get().ticks("ruler_interval_ticks") % 1;
                ring(g, distance, .07, radius * phase, .09, tint(color, 1 - phase));
                g.pose().translate(0, 1, distance);
                float scale = (float) LegacyRules.get().visual("ruler_model_scale");
                g.pose().scale(scale, scale, scale);
            }
            var mc = Minecraft.getInstance();
            mc.getItemRenderer().renderStatic(item, ItemDisplayContext.NONE, 0xf000f0, OverlayTexture.NO_OVERLAY,
                    g.pose(), g.bufferSource(), mc.level, 0);
        });
    }

    private void targetPulse(GuiGraphics g, double z, double progress, double radius) {
        if (progress < 0 || progress > 1) return;
        double size = Math.max(.25, radius) * progress;
        for (int i = 0; i < 8; i++) {
            double angle = i * Math.PI / 4;
            var point = new Vec3(0, 1, z);
            var ray = new Vec3(Math.cos(angle) * size, Math.sin(angle) * size, 0);
            stroke(g, point.add(ray.scale(.6)), point.add(ray), .052, tint(color, 1 - progress));
        }
    }

    private static double unit(double value) { return Math.clamp(value, 0, 1); }
}
