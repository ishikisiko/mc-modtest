package com.example.yuanxian.client.combat;

import com.example.yuanxian.combat.art.RealmArtTimeline;
import com.example.yuanxian.combat.network.CombatArtStatePayload;
import com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Vector3f;

/** The actual game-world playback of the reviewed volumes, observed by the caster and nearby players. */
final class ClientRealmArtFx {
    private static final int MAX_CASTS = 24;
    private static final int MAX_IMPACTS = 80;
    private static final int MAX_VERTICES = 88_000;
    /** 同屏的场景贴片上限，近处的招式先画。 */
    private static final int MAX_SCENE_QUADS = 36_000;
    private static final Map<Integer, Cast> CASTS = new LinkedHashMap<>();
    private static final List<Impact> IMPACTS = new ArrayList<>();

    record Transform(Vec3 at, float yaw, float pitch, boolean visible) {}
    private record Impact(Vec3 point, int rgb, int realm, double start, int style) {}
    private record Draw(Transform transform, RealmArtMeshes.Frame a, RealmArtMeshes.Frame b,
                        double blend, double alpha, double distance,
                        RealmArtTimeline.Footprint original, RealmArtTimeline.Footprint grown) {}
    private record Basis(Vec3 offset, double sin, double cos, double pitch,
                         RealmArtTimeline.Footprint original, RealmArtTimeline.Footprint grown,
                         double dirX, double dirZ, double lenScale, double widthScale) {
        Vec3 position(ByteBuffer a, ByteBuffer b, int at, double f) {
            return position(a, b, at, at, f);
        }
        Vec3 position(ByteBuffer a, ByteBuffer b, int from, int to, double f) {
            double x = coordinate(a, b, from, to, f);
            double y = coordinate(a, b, from + 2, to + 2, f);
            double z = coordinate(a, b, from + 4, to + 4, f);
            if (original != null) {
                double dx = x - original.x(), dz = z - original.z();
                double along = dx * dirX + dz * dirZ;
                double side = dx * dirZ - dz * dirX;
                if (original.form() == RealmArtTimeline.Form.FAN && widthScale != 1) {
                    double angle = Math.atan2(side, along);
                    double half = Math.toRadians(original.b() / 2);
                    if (Math.abs(angle) <= half) angle *= widthScale;
                    else angle = Math.copySign(Math.min(Math.PI, Math.abs(angle) + Math.toRadians((grown.b() - original.b()) / 2)), angle);
                    double distance = Math.hypot(along, side) * lenScale;
                    along = Math.cos(angle) * distance;
                    side = Math.sin(angle) * distance;
                } else {
                    along *= lenScale;
                    side *= widthScale;
                }
                x = original.x() + along * dirX + side * dirZ;
                z = original.z() + along * dirZ - side * dirX;
            }
            double py = y * Math.cos(pitch) - z * Math.sin(pitch);
            double pz = y * Math.sin(pitch) + z * Math.cos(pitch);
            return offset.add(x * cos - pz * sin, py, x * sin + pz * cos);
        }
        private static double coordinate(ByteBuffer a, ByteBuffer b, int from, int to, double f) {
            short value = a.getShort(from);
            return (b == a ? value : Mth.lerp(f, value, b.getShort(to))) / 128;
        }
    }

    private static final class Cast {
        final Entity caster;
        final long revision;
        double started;
        final RealmArtTimeline art;
        /** 有专门场景的招式不再用旧网格，两者只有一个非空。 */
        final RealmArtMeshes.Mesh mesh;
        final RealmArtScenePlayer scene;
        final Transform initial;
        final Transform[] phases;
        final List<RealmArtTimeline.FxTrack> tracks;
        final Map<Integer, Transform> parts = new java.util.HashMap<>();
        final boolean followsCaster;
        final TechniqueCombatGrowth growth;
        int sounded;
        double lastImpactSound = -100;

        Cast(Entity caster, RealmArtTimeline art, CombatArtStatePayload payload, boolean spirit) {
            this.caster = caster;
            this.art = art;
            growth = new TechniqueCombatGrowth(payload.masteryStage(), payload.refinementSteps(), 10000, 10000);
            revision = payload.revision();
            started = ClientCombatClock.ticks() - ClientCombatClock.elapsedSinceServer(payload.serverTick());
            tracks = art.tracks();
            initial = new Transform(payload.origin(), payload.yaw(), payload.pitch(), true);
            phases = new Transform[art.phases().size()];
            java.util.Arrays.fill(phases, initial);
            scene = RealmArtScene.get(art).map(data -> new RealmArtScenePlayer(data, art, growth, initial, phases)).orElse(null);
            mesh = scene == null ? RealmArtMeshes.get(art) : null;
            followsCaster = !spirit && art.id().getPath().equals("rishi_jianlun");
        }
    }

    private ClientRealmArtFx() {}

    static float spearPitch(Entity player) {
        var cast = CASTS.get(player.getId());
        if (cast == null || cast.caster != player || !cast.art.id().getPath().equals("yiqiang_pingguan")) return 0;
        double tick = ClientCombatClock.ticks() - cast.started;
        float weight = (float) Math.clamp(Math.min(tick / 5, (44 - tick) / 8), 0, 1);
        return cast.phases[0].pitch() * Mth.DEG_TO_RAD * weight;
    }

    static void pause(int id) {
        var cast = CASTS.get(id);
        if (cast != null) cast.started++;
    }

    static void clear() {
        CASTS.clear();
        IMPACTS.clear();
        RealmArtDebris.clear();
    }

    static void receive(Entity caster, RealmArtTimeline art, CombatArtStatePayload payload, boolean spirit) {
        // 玩家与剑同时施展同一招时，玩家的收招或闪避只更新自己的时间轴。
        int key = spirit ? ~caster.getId() : caster.getId();
        if (payload.kind() == CombatArtStatePayload.START) {
            if (!CASTS.containsKey(key) && CASTS.size() >= MAX_CASTS) {
                var oldest = CASTS.keySet().iterator();
                oldest.next();
                oldest.remove();
            }
            var cast = new Cast(caster, art, payload, spirit);
            CASTS.put(key, cast);
            LogUtils.getLogger().debug("REALM_ART_FX art={} caster={} phases={}", art.id(), caster.getId(), cast.phases.length);
            return;
        }
        Cast cast = CASTS.get(key);
        if (cast == null || cast.revision != payload.revision() || !cast.art.id().equals(art.id())) return;
        if (payload.kind() == CombatArtStatePayload.STOP) {
            CASTS.remove(key);
        } else if (payload.kind() == CombatArtStatePayload.PHASE_FRAME && payload.phase() < cast.phases.length) {
            cast.phases[payload.phase()] = new Transform(payload.origin(), payload.yaw(), payload.pitch(), payload.age() != 0);
        } else if (payload.kind() == CombatArtStatePayload.PART_FRAME && art.splitFx(payload.phase())) {
            cast.parts.put(payload.age(), new Transform(payload.origin(), payload.yaw(), payload.pitch(), true));
        } else if (payload.kind() == CombatArtStatePayload.HIT) {
            double now = ClientCombatClock.ticks();
            if (cast.scene != null) {
                boolean audible = now - cast.lastImpactSound >= 5;
                if (audible) cast.lastImpactSound = now;
                cast.scene.struck(payload.phase(), now);
                cast.scene.hit(payload.origin(), audible);
                return;
            }
            if (IMPACTS.size() >= MAX_IMPACTS) IMPACTS.removeFirst();
            IMPACTS.add(new Impact(payload.origin(), art.rgb(), art.realm(), now, art.route().hashCode() ^ payload.phase()));
            if (now - cast.lastImpactSound >= 5) {
                cast.lastImpactSound = now;
                sound(payload.origin(), cast.art, art.phases().get(payload.phase()), true);
            }
        }
    }

    static void tick() {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        double now = ClientCombatClock.ticks();
        CASTS.values().removeIf(cast -> cast.caster.isRemoved() || !cast.caster.isAlive()
                || cast.caster.level() != mc.level || now - cast.started > cast.art.length() + 3);
        for (Cast cast : CASTS.values()) {
            if (cast.scene != null) {
                cast.scene.cues(now - cast.started);
                continue;
            }
            for (int i = 0; i < cast.art.phases().size(); i++) {
                var phase = cast.art.phases().get(i);
                int bit = 1 << i;
                if ((cast.sounded & bit) != 0 || now - cast.started < phase.startTick()) continue;
                cast.sounded |= bit;
                if (!cast.phases[i].visible() || now - cast.started > phase.endTick() || phase.mode() == RealmArtTimeline.Mode.MARK)
                    continue;
                var from = transform(cast, i, 1);
                sound(world(from, phase.area().center()).add(0, Math.min(3, phase.height() * .13), 0), cast.art, phase, false);
            }
        }
        IMPACTS.removeIf(hit -> now - hit.start() >= 9 + hit.realm());
        RealmArtDebris.tick(mc.level);
    }

    private static void sound(Vec3 from, RealmArtTimeline art, RealmArtTimeline.Phase phase, boolean hit) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || from.distanceToSqr(mc.player.position()) > 104 * 104) return;
        SoundEvent event = switch (phase.effect()) {
            case "movingMountain", "splitMountain", "hangingRoof", "longFault" -> SoundEvents.GENERIC_EXPLODE.value();
            case "cityRain", "waterSiphon", "seabed" -> SoundEvents.GENERIC_SPLASH;
            case "thunderBell", "tuningFork", "bell" -> SoundEvents.BELL_BLOCK;
            case "flame", "meteor", "fireBeacons", "solar", "incense" -> SoundEvents.BLAZE_SHOOT;
            case "swords", "swordwall", "gateways" -> SoundEvents.TRIDENT_RETURN;
            case "ice" -> SoundEvents.GLASS_BREAK;
            default -> switch (art.route()) {
                case "sword", "spear" -> hit ? SoundEvents.PLAYER_ATTACK_CRIT : SoundEvents.PLAYER_ATTACK_SWEEP;
                case "metal" -> SoundEvents.AMETHYST_BLOCK_CHIME;
                case "wood" -> SoundEvents.AZALEA_BREAK;
                case "water" -> SoundEvents.GENERIC_SPLASH;
                case "fire" -> SoundEvents.FIRECHARGE_USE;
                case "earth" -> SoundEvents.STONE_BREAK;
                default -> SoundEvents.PLAYER_ATTACK_STRONG;
            };
        };
        float volume = hit ? .42F + art.realm() * .1F : .42F + art.realm() * .19F;
        float pitch = (hit ? 1.24F : 1.10F) - art.realm() * .116F;
        mc.level.playLocalSound(from.x, from.y, from.z, event, SoundSource.PLAYERS, volume, pitch, false);
    }

    static void render(RenderLevelStageEvent event) {
        boolean solidStage = event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES;
        if (solidStage || event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) scenes(event, !solidStage);
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || CASTS.isEmpty() && IMPACTS.isEmpty()) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double now = ClientCombatClock.now(partial);
        Vec3 camera = event.getCamera().getPosition();
        var draws = new ArrayList<Draw>();
        for (Cast cast : CASTS.values()) {
            double ticks = now - cast.started;
            if (cast.scene != null || ticks < 0 || ticks > cast.art.length()) continue;
            for (int i = 0; i < cast.mesh.phases().size(); i++) {
                var track = cast.tracks.get(i);
                var phase = cast.art.phases().get(track.phase());
                double progress = cast.art.visualProgress(phase, ticks);
                if (progress < 0 || progress > 1 || !cast.phases[track.phase()].visible()) continue;
                var tx = transform(cast, track.phase(), partial);
                if (track.wave() >= 0) tx = cast.parts.getOrDefault(track.wave(), tx);
                if (cast.art.id().getPath().equals("tayun_zhuiyue") && phase.effect().equals("hand")) {
                    double offset = com.example.yuanxian.combat.runtime.AirMovementRules.get().aim().palmOffset();
                    tx = new Transform(tx.at().add(Vec3.directionFromRotation(0, tx.yaw()).scale(offset)),
                            tx.yaw(), tx.pitch(), tx.visible());
                }
                var center = world(tx, track.area().center());
                double dist = center.distanceTo(camera);
                if (dist > 100 + phase.area().radius()) continue;
                var frames = cast.mesh.phases().get(i);
                double sample = progress * (frames.size() - 1);
                int lo = (int) sample;
                var from = frames.get(lo);
                var to = frames.get(Math.min(lo + 1, frames.size() - 1));
                var original = track.area();
                var grown = cast.growth.footprint(original);
                draws.add(new Draw(tx, from, to, sample - lo, 1, dist, original, grown));
            }
        }
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        var solid = buffers.getBuffer(CombatRenderTypes.REALM_ART_SOLID);
        draws.sort(Comparator.comparingDouble(Draw::distance));
        int budget = MAX_VERTICES;
        for (Draw draw : draws) budget -= triangles(solid, draw, camera, true, budget);
        buffers.endBatch(CombatRenderTypes.REALM_ART_SOLID);
        var glow = buffers.getBuffer(CombatRenderTypes.REALM_ART_GLOW);
        var left = new Vector3f(1, 0, 0).rotate(event.getCamera().rotation());
        var up = new Vector3f(0, 1, 0).rotate(event.getCamera().rotation());
        Vec3 horizontal = new Vec3(left.x, left.y, left.z);
        Vec3 vertical = new Vec3(up.x, up.y, up.z);
        for (Draw draw : draws.reversed()) {
            budget -= triangles(glow, draw, camera, false, budget);
            budget -= filaments(glow, draw, camera, horizontal, vertical, budget);
        }
        for (Impact hit : IMPACTS) {
            if (hit.point().distanceToSqr(camera) < 90 * 90)
                impact(glow, hit, hit.point().subtract(camera), now - hit.start(), horizontal, vertical);
        }
        buffers.endBatch(CombatRenderTypes.REALM_ART_GLOW);
    }

    private static void scenes(RenderLevelStageEvent event, boolean glow) {
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double now = ClientCombatClock.now(partial);
        Vec3 camera = event.getCamera().getPosition();
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        int budget = MAX_SCENE_QUADS;
        var active = CASTS.values().stream().filter(cast -> cast.scene != null && now >= cast.started && now - cast.started <= cast.art.length())
                .sorted(Comparator.comparingDouble(cast -> cast.initial.at().distanceToSqr(camera))).toList();
        for (Cast cast : active)
            budget -= cast.scene.draw(glow, now - cast.started, now, camera, event.getFrustum(), buffers, budget);
        if (!glow) RealmArtDebris.render(buffers, camera, event.getFrustum(), partial);
    }

    private static Transform transform(Cast cast, int phase, float partial) {
        var original = cast.phases[phase];
        return cast.followsCaster ? new Transform(cast.caster.getPosition(partial), original.yaw(), original.pitch(), original.visible()) : original;
    }

    static int renderLocalMotion(VertexConsumer out, List<RealmArtMeshes.Frame> frames, double progress, Vec3 camera,
                                 Vec3 horizontal, Vec3 vertical, double opacity, int budget) {
        return renderLocalMotion(out, frames, progress, camera, horizontal, vertical, opacity, budget, false, null, null);
    }

    /** 仅采样传入的网格，不加入世界中的施法、命中和音效队列。 */
    static int renderLocalMotion(VertexConsumer out, List<RealmArtMeshes.Frame> frames, double progress, Vec3 camera,
                                 Vec3 horizontal, Vec3 vertical, double opacity, int budget, boolean solid,
                                 RealmArtTimeline.Footprint area, RealmArtTimeline.Footprint grown) {
        double sample = progress * (frames.size() - 1);
        int index = (int) sample;
        var from = frames.get(index);
        var to = frames.get(Math.min(index + 1, frames.size() - 1));
        var draw = new Draw(new Transform(Vec3.ZERO, 0, 0, true), from, to, sample - index, opacity, 0, area, grown);
        int used = triangles(out, draw, camera, solid, budget);
        return solid ? used : used + filaments(out, draw, camera, horizontal, vertical, budget - used);
    }

    private static Vec3 world(Transform transform, Vec3 local) {
        double yaw = Math.toRadians(transform.yaw());
        local = com.example.yuanxian.combat.runtime.CombatAim.tilt(local, transform.pitch());
        return transform.at().add(local.x * Math.cos(yaw) - local.z * Math.sin(yaw), local.y,
                local.x * Math.sin(yaw) + local.z * Math.cos(yaw));
    }

    private static Basis basis(Draw draw, Vec3 camera) {
        double angle = Math.toRadians(draw.transform().yaw());
        var from = draw.original();
        var to = draw.grown();
        if (from == null || from.equals(to))
            return new Basis(draw.transform().at().subtract(camera), Math.sin(angle), Math.cos(angle), Math.toRadians(draw.transform().pitch()), null, null, 0, 1, 1, 1);
        var direction = from.forward();
        double length = from.a() == 0 ? 1 : to.a() / from.a();
        double width = switch (from.form()) {
            case LINE, FAN -> from.b() == 0 ? 1 : to.b() / from.b();
            default -> length;
        };
        return new Basis(draw.transform().at().subtract(camera), Math.sin(angle), Math.cos(angle),
                Math.toRadians(draw.transform().pitch()), from, to, direction.x, direction.z, length, width);
    }

    private static int triangles(VertexConsumer out, Draw draw, Vec3 camera, boolean solid, int budget) {
        var a = draw.a();
        var b = draw.b();
        double blend = draw.blend();
        if (a.triangles() != b.triangles()) {
            if (blend > .5) a = b;
            b = a;
        }
        Basis base = basis(draw, camera);
        var x = a.geometry();
        var y = b.geometry();
        int count = 0;
        for (int i = 0; i < a.triangles() && count + 3 <= budget; i++) {
            int off = i * 30;
            int c1 = color(x, y, off + 18, off + 18, blend), c2 = color(x,y,off+22,off+22,blend),
                    c3 = color(x,y,off+26,off+26,blend);
            if (solid != ((c1 & 255) >= 225 && (c2 & 255) >= 225 && (c3 & 255) >= 225)) continue;
            vertex(out, base.position(x,y,off,blend), c1, draw.alpha());
            vertex(out, base.position(x,y,off+6,blend), c2, draw.alpha());
            vertex(out, base.position(x,y,off+12,blend), c3, draw.alpha());
            count += 3;
        }
        return count;
    }

    private static int filaments(VertexConsumer out, Draw draw, Vec3 camera, Vec3 left, Vec3 up, int budget) {
        var a = draw.a();
        var b = draw.b();
        double blend = draw.blend();
        if (a.beams() != b.beams() || a.sprites() != b.sprites()) {
            if (blend > .5) a = b;
            b = a;
        }
        var x = a.geometry();
        var y = b.geometry();
        var base = basis(draw, camera);
        int used = 0;
        for (int i = 0; i < a.beams() && used + 18 <= budget; i++) {
            int ai = a.beamOffset() + i * 22, bi = b.beamOffset() + i * 22;
            Vec3 from = base.position(x,y,ai,bi,blend), to = base.position(x,y,ai+6,bi+6,blend);
            double width = Mth.lerp(blend, Short.toUnsignedInt(x.getShort(ai+12)), Short.toUnsignedInt(y.getShort(bi+12))) / 128;
            beam(out, from, to, width, color(x,y,ai+14,bi+14,blend), color(x,y,ai+18,bi+18,blend), draw.alpha());
            used += 18;
        }
        for (int i = 0; i < a.sprites() && used + 48 <= budget; i++) {
            int ai = a.spriteOffset() + i * 13, bi = b.spriteOffset() + i * 13;
            Vec3 pt = base.position(x,y,ai,bi,blend);
            double size = Mth.lerp(blend, Short.toUnsignedInt(x.getShort(ai+6)), Short.toUnsignedInt(y.getShort(bi+6))) / 128;
            int rgba = color(x,y,ai+8,bi+8,blend), kind = blend < .5 ? x.get(ai+12) : y.get(bi+12);
            sprite(out, pt, size, rgba, kind, draw.alpha(), left, up);
            used += 48;
        }
        return used;
    }

    private static void beam(VertexConsumer out, Vec3 a, Vec3 b, double width, int glow, int core, double alpha) {
        Vec3 axis = b.subtract(a);
        Vec3 side = axis.cross(a.add(b)).normalize();
        if (side.lengthSqr() < 1e-6) side = axis.cross(new Vec3(0,1,0)).normalize();
        if (side.lengthSqr() < 1e-6) return;
        Vec3 outer = side.scale(width), inner = side.scale(width * .22);
        quad(out, a.add(outer), b.add(outer), b, a, glow, 0, glow, alpha);
        quad(out, a, b, b.subtract(outer), a.subtract(outer), glow, glow, 0, alpha);
        quad(out, a.add(inner), b.add(inner), b.subtract(inner), a.subtract(inner), core, core, core, alpha);
    }

    private static void sprite(VertexConsumer out, Vec3 at, double size, int color, int kind, double alpha, Vec3 left, Vec3 up) {
        int faces = kind == 0 ? 4 : kind == 1 ? 8 : 16;
        Vec3 u = left.scale(size), v = up.scale(size);
        int center = kind == 3 ? 0x10122500 | (color & 255) : color;
        int edge = kind == 0 ? color : kind == 1 ? color & 0xffffff00 : color;
        Vec3 last = at.add(u);
        for (int i = 1; i <= faces; i++) {
            double angle = i * Math.PI * 2 / faces;
            Vec3 point = at.add(u.scale(Math.cos(angle))).add(v.scale(Math.sin(angle)));
            vertex(out, at, center, alpha);
            vertex(out, last, edge, alpha);
            vertex(out, point, edge, alpha);
            last = point;
        }
    }

    private static void impact(VertexConsumer out, Impact impact, Vec3 at, double age, Vec3 side, Vec3 up) {
        double t = age / (9 + impact.realm());
        if (t < 0 || t >= 1) return;
        int color = impact.rgb() << 8 | 225;
        sprite(out, at, (.46 + impact.realm() * .22) * (1 + t * .4), color, 1, 1-t, side, up);
        for (int i = 0; i < 6 + impact.realm(); i++) {
            double direction = i * 2.399963 + impact.style() * .35;
            Vec3 ray = new Vec3(Math.sin(direction), .35 + .55 * Math.sin(i * 5.3), Math.cos(direction));
            Vec3 tip = at.add(ray.scale(.19 + t * (1.3 + impact.realm() * .38))).add(0,-.46 * t * t,0);
            beam(out, tip.subtract(ray.scale(.16 + (1-t) * .48)), tip, .045 * (1+t), color, 0xfff2d4f0, (1-t)*.86);
        }
    }

    private static void quad(VertexConsumer out, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color, int ca, int cb, double alpha) {
        vertex(out, a, ca, alpha); vertex(out, b, ca, alpha); vertex(out, c, cb, alpha);
        vertex(out, a, ca, alpha); vertex(out, c, cb, alpha); vertex(out, d, cb, alpha);
    }

    private static int color(ByteBuffer a, ByteBuffer b, int from, int to, double f) {
        int first = a.getInt(from);
        int second = b.getInt(to);
        if (first == second) return first;
        int color = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            color |= (int) Math.round(Mth.lerp(f, (first >>> shift) & 255, (second >>> shift) & 255)) << shift;
        }
        return color;
    }

    private static void vertex(VertexConsumer out, Vec3 point, int rgba, double opacity) {
        out.addVertex((float)point.x, (float)point.y, (float)point.z)
                .setColor((rgba >>> 24) & 255, (rgba >>> 16) & 255, (rgba >>> 8) & 255, (int)((rgba & 255)*opacity));
    }
}
