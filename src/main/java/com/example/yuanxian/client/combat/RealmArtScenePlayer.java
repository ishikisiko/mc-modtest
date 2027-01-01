package com.example.yuanxian.client.combat;

import com.example.yuanxian.client.combat.RealmArtScene.Cue;
import com.example.yuanxian.client.combat.RealmArtScene.Drape;
import com.example.yuanxian.client.combat.RealmArtScene.Kind;
import com.example.yuanxian.combat.art.RealmArtTimeline;
import com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 一次施法的场景播放。模型、铺地和声响都按阶段的位置摆放，脚下的高低以当地地面为准。 */
final class RealmArtScenePlayer {
    /** 晚到的观察者只补最近三拍的声响和碎块。 */
    private static final int CATCH_UP = 3;
    private static final double HEARING = 104;

    private record Patch(ClientRealmArtFx.Transform from, Vec3 origin, float[] points, float[] uvs, int[] lights) {}

    private final RealmArtScene scene;
    private final RealmArtTimeline art;
    private final TechniqueCombatGrowth growth;
    private final ClientRealmArtFx.Transform initial;
    private final ClientRealmArtFx.Transform[] phases;
    private final Long2DoubleOpenHashMap grounds = new Long2DoubleOpenHashMap();
    private final Patch[] patches;
    private int played;
    private boolean entered;
    private int struck;
    private double held = -100;

    RealmArtScenePlayer(RealmArtScene scene, RealmArtTimeline art, TechniqueCombatGrowth growth,
                        ClientRealmArtFx.Transform initial, ClientRealmArtFx.Transform[] phases) {
        this.scene = scene;
        this.art = art;
        this.growth = growth;
        this.initial = initial;
        this.phases = phases;
        patches = new Patch[scene.drapes().length];
    }

    private ClientRealmArtFx.Transform at(int phase) {
        return phase < 0 ? initial : phases[phase];
    }

    private double[] world(int phase, Vec3 origin) {
        var at = at(phase);
        double yaw = Math.toRadians(at.yaw()), pitch = Math.toRadians(at.pitch());
        double s = Math.sin(yaw), c = Math.cos(yaw), sp = Math.sin(pitch), cp = Math.cos(pitch);
        // 瞄高处或低处时，落点随判定面倾斜，巨指、飞剑和火墙仍然竖直
        double[] out = {c, 0, -cp * s, at.at().x - origin.x,
                0, 1, -sp, at.at().y - origin.y,
                s, 0, cp * c, at.at().z - origin.z};
        if (phase < 0) return out;
        double[] grown = growth(art.phases().get(phase).area(), growth);
        return grown == null ? out : multiply(out, grown, new double[12]);
    }

    /** 熟练和精研扩大范围时，画面随判定一起放大。 */
    private static double[] growth(RealmArtTimeline.Footprint from, TechniqueCombatGrowth growth) {
        var to = growth.footprint(from);
        if (from.equals(to)) return null;
        double along = from.a() == 0 ? 1 : to.a() / from.a();
        double side = switch (from.form()) {
            case LINE -> from.b() == 0 ? 1 : to.b() / from.b();
            case FAN -> along * (from.b() == 0 ? 1 : Math.min(1.25, to.b() / from.b()));
            default -> along;
        };
        var way = from.forward();
        double xx = along * way.x * way.x + side * way.z * way.z, zz = along * way.z * way.z + side * way.x * way.x;
        double xz = (along - side) * way.x * way.z;
        return new double[]{xx, 0, xz, from.x() - xx * from.x() - xz * from.z(),
                0, 1, 0, 0,
                xz, 0, zz, from.z() - xz * from.x() - zz * from.z()};
    }

    /** 命中时画面停两拍，随后六拍追回，声响和伤害仍按原来的时刻。 */
    void struck(int phase, double now) {
        if ((struck & 1 << phase) != 0) return;
        struck |= 1 << phase;
        held = now;
    }

    private double shown(double tick, double now) {
        double age = now - held;
        if (age < 0 || age >= 8) return tick;
        return tick - (age < 2 ? age : 2 - (age - 2) / 3);
    }

    /** 实心模型和铺地在实体之后画，发光的部分等粒子画完再叠加。返回用掉的面数。 */
    int draw(boolean glow, double tick, double now, Vec3 camera, Frustum frustum, MultiBufferSource.BufferSource buffers, int budget) {
        var level = Minecraft.getInstance().level;
        if (level == null) return 0;
        double time = shown(tick, now);
        double[][] places = new double[phases.length + 1][];
        int[] lights = new int[places.length];
        boolean near = false;
        for (int i = -1; i < phases.length; i++) {
            if (!at(i).visible()) continue;
            places[i + 1] = world(i, camera);
            var area = i < 0 ? null : art.phases().get(i).area();
            Vec3 center = area == null ? at(i).at().subtract(camera) : apply(places[i + 1], area.center());
            if (center.length() > 100 + (area == null ? 0 : area.radius())) {
                places[i + 1] = null;
                continue;
            }
            near = true;
            if (!glow) lights[i + 1] = light(level, center.add(camera));
        }
        if (!near) return 0;
        var layer = glow ? CombatRenderTypes.realmArtGlow(scene.texture()) : RenderType.entityCutoutNoCull(scene.texture());
        var out = buffers.getBuffer(layer);
        int used = actors(scene, time, glow, new Target() {
            @Override public double[] place(int phase) { return places[phase + 1]; }
            @Override public double lift(int phase, double x, double z) {
                Vec3 point = apply(places[phase + 1], new Vec3(x, 0, z)).add(camera);
                double ground = ground(level, point);
                return Double.isNaN(ground) ? 0 : ground - point.y;
            }
            @Override public boolean sees(double x, double y, double z, double r) {
                return frustum.isVisible(new AABB(x - r, y - r, z - r, x + r, y + r, z + r).move(camera));
            }
            @Override public void quad(int phase, Kind kind, double[] p, float[] uv, int at, double nx, double ny, double nz, double alpha) {
                boolean shaded = kind == Kind.LIT;
                int light = switch (kind) {
                    case LIT -> atLeast(lights[phase + 1], 11);
                    case SOFT -> atLeast(lights[phase + 1], 7);
                    default -> LightTexture.FULL_BRIGHT;
                };
                int color = glow ? (int) Math.round(Mth.clamp(alpha, 0, 1) * 255) << 24 | 0xffffff : -1;
                for (int k = 0; k < 4; k++)
                    out.addVertex((float) p[k * 3], (float) p[k * 3 + 1], (float) p[k * 3 + 2], color, uv[at + k * 2], uv[at + k * 2 + 1],
                            OverlayTexture.NO_OVERLAY, light, shaded ? (float) nx : 0, shaded ? (float) ny : 1, shaded ? (float) nz : 0);
            }
        }, budget);
        if (glow) used += drapes(level, time, true, camera, out);
        buffers.endBatch(layer);
        if (!glow) {
            var flat = CombatRenderTypes.realmArtGround(scene.texture());
            used += drapes(level, time, false, camera, buffers.getBuffer(flat));
            buffers.endBatch(flat);
        }
        return used;
    }

    private int drapes(ClientLevel level, double tick, boolean glow, Vec3 camera, VertexConsumer out) {
        int used = 0;
        for (int i = 0; i < patches.length; i++) {
            var drape = scene.drapes()[i];
            if ((drape.kind() == Kind.GLOW) != glow || !at(drape.phase()).visible()) continue;
            double alpha = drape.alpha(tick);
            if (alpha < .01) continue;
            var patch = patches[i];
            if (patch == null || !patch.from.equals(at(drape.phase())))
                patch = patches[i] = patch(level, drape, .03 + i * .004);
            int color = (int) Math.round(Math.min(1, alpha) * 255) << 24 | 0xffffff;
            float x = (float) (patch.origin.x - camera.x), y = (float) (patch.origin.y - camera.y), z = (float) (patch.origin.z - camera.z);
            boolean bright = drape.kind() == Kind.BRIGHT || glow;
            for (int v = 0; v < patch.lights.length; v++)
                out.addVertex(x + patch.points[v * 3], y + patch.points[v * 3 + 1], z + patch.points[v * 3 + 2], color,
                        patch.uvs[v * 2], patch.uvs[v * 2 + 1], OverlayTexture.NO_OVERLAY,
                        bright ? LightTexture.FULL_BRIGHT : patch.lights[v], 0, 1, 0);
            used += patch.lights.length / 4;
        }
        return used;
    }

    /** 把纹样按方块格裁开，每格贴到自己的地面高度上。 */
    private Patch patch(ClientLevel level, Drape drape, double height) {
        var from = at(drape.phase());
        Vec3 base = from.at();
        double[] place = world(drape.phase(), base);
        Vec3 corner = apply(place, local(drape, 0, 0)), right = apply(place, local(drape, 1, 0)).subtract(corner);
        Vec3 down = apply(place, local(drape, 0, 1)).subtract(corner);
        double det = right.x * down.z - right.z * down.x;
        var points = new ArrayList<double[]>();
        if (Math.abs(det) > 1e-6) {
            double x0 = Math.min(0, right.x) + Math.min(0, down.x), x1 = Math.max(0, right.x) + Math.max(0, down.x);
            double z0 = Math.min(0, right.z) + Math.min(0, down.z), z1 = Math.max(0, right.z) + Math.max(0, down.z);
            int west = Mth.floor(base.x + corner.x + x0), east = Mth.floor(base.x + corner.x + x1);
            int north = Mth.floor(base.z + corner.z + z0), south = Mth.floor(base.z + corner.z + z1);
            for (int bz = north; bz <= south; bz++) for (int bx = west; bx <= east; bx++) {
                var cell = new double[4][];
                for (int k = 0; k < 4; k++) {
                    double x = bx + (k == 1 || k == 2 ? 1 : 0) - base.x - corner.x, z = bz + (k > 1 ? 1 : 0) - base.z - corner.z;
                    cell[k] = new double[]{(x * down.z - z * down.x) / det, (z * right.x - x * right.z) / det};
                }
                var shape = clip(List.of(cell));
                if (shape.size() < 3) continue;
                double u0 = 1, v0 = 1, u1 = 0, v1 = 0;
                for (var p : shape) {
                    u0 = Math.min(u0, p[0]); u1 = Math.max(u1, p[0]);
                    v0 = Math.min(v0, p[1]); v1 = Math.max(v1, p[1]);
                }
                if (!drape.covers(u0, v0, u1, v1)) continue;
                double s = (u0 + u1) * .5, t = (v0 + v1) * .5;
                double plane = base.y + corner.y + right.y * s + down.y * t, ground = ground(level, new Vec3(bx + .5, plane, bz + .5));
                if (Double.isNaN(ground)) continue;
                int light = LevelRenderer.getLightColor(level, BlockPos.containing(bx, ground + .05, bz));
                for (int k = 1; k + 1 < shape.size(); k += 2)
                    for (var p : List.of(shape.getFirst(), shape.get(k), shape.get(k + 1), shape.get(Math.min(k + 2, shape.size() - 1))))
                        points.add(new double[]{corner.x + right.x * p[0] + down.x * p[1], ground - base.y + height,
                                corner.z + right.z * p[0] + down.z * p[1], p[0], p[1], light});
            }
        }
        var xyz = new float[points.size() * 3];
        var uv = new float[points.size() * 2];
        var lights = new int[points.size()];
        for (int i = 0; i < lights.length; i++) {
            var p = points.get(i);
            for (int k = 0; k < 3; k++) xyz[i * 3 + k] = (float) p[k];
            uv[i * 2] = (float) Mth.lerp(p[3], drape.u()[0], drape.u()[1]);
            uv[i * 2 + 1] = (float) Mth.lerp(p[4], drape.v()[0], drape.v()[1]);
            lights[i] = (int) p[5];
        }
        return new Patch(from, base, xyz, uv, lights);
    }

    private static Vec3 local(Drape drape, double s, double t) {
        double x = (.5 - s) * drape.width(), z = (.5 - t) * drape.depth(), sin = Math.sin(drape.yaw()), cos = Math.cos(drape.yaw());
        return new Vec3(drape.x() + cos * x + sin * z, 0, drape.z() - sin * x + cos * z);
    }

    private static List<double[]> clip(List<double[]> shape) {
        for (int edge = 0; edge < 4 && !shape.isEmpty(); edge++) {
            var next = new ArrayList<double[]>();
            int axis = edge >> 1;
            boolean low = (edge & 1) == 0;
            for (int i = 0; i < shape.size(); i++) {
                double[] a = shape.get(i), b = shape.get((i + 1) % shape.size());
                double da = low ? a[axis] : 1 - a[axis], db = low ? b[axis] : 1 - b[axis];
                if (da >= 0) next.add(a);
                if (da >= 0 != db >= 0) {
                    double f = da / (da - db);
                    next.add(new double[]{Mth.lerp(f, a[0], b[0]), Mth.lerp(f, a[1], b[1])});
                }
            }
            shape = next;
        }
        return shape;
    }

    /** 找施法平面附近的地面：埋在坡里就往上四格找，悬空就往下六格找，水面也算地面。找不到时返回 NaN。 */
    private double ground(ClientLevel level, Vec3 point) {
        int y = Mth.floor(point.y + .5);
        long key = BlockPos.asLong(Mth.floor(point.x), y, Mth.floor(point.z));
        if (!grounds.containsKey(key)) grounds.put(key, search(level, BlockPos.of(key).mutable()));
        return grounds.get(key);
    }

    private static double search(ClientLevel level, BlockPos.MutableBlockPos at) {
        if (!level.hasChunkAt(at)) return Double.NaN;
        double top = top(level, at);
        if (!Double.isNaN(top)) {
            for (int i = 0; i < 4; i++) {
                double above = top(level, at.move(0, 1, 0));
                if (Double.isNaN(above)) return top;
                top = above;
            }
            return Double.NaN;
        }
        for (int i = 0; i < 6 && Double.isNaN(top); i++) top = top(level, at.move(0, -1, 0));
        return top;
    }

    private static double top(ClientLevel level, BlockPos at) {
        var state = level.getBlockState(at);
        var shape = state.getCollisionShape(level, at);
        if (!shape.isEmpty()) return at.getY() + Math.min(1, shape.max(Direction.Axis.Y));
        var fluid = state.getFluidState();
        return fluid.isEmpty() ? Double.NaN : at.getY() + fluid.getHeight(level, at);
    }

    private static int light(ClientLevel level, Vec3 center) {
        int sky = 0, block = 0;
        for (int y = 1; y <= 7; y += 3) {
            int packed = LevelRenderer.getLightColor(level, BlockPos.containing(center.x, center.y + y, center.z));
            sky = Math.max(sky, LightTexture.sky(packed));
            block = Math.max(block, LightTexture.block(packed));
        }
        return LightTexture.pack(block, sky);
    }

    private static int atLeast(int packed, int block) {
        return LightTexture.pack(Math.max(block, LightTexture.block(packed)), LightTexture.sky(packed));
    }

    /** 依次触发到当前拍为止的声响、碎块和震动。 */
    void cues(double elapsed) {
        var level = Minecraft.getInstance().level;
        int current = Mth.floor(elapsed);
        if (level == null || current < 0) return;
        if (!entered) {
            entered = true;
            played = Math.max(-1, current - CATCH_UP);
        }
        while (played < current) {
            played++;
            for (var cue : scene.cues().cues()) {
                boolean due = cue.until == 0 ? cue.tick == played
                        : played >= cue.tick && played <= cue.until && (played - cue.tick) % Math.max(1, cue.every) == 0;
                if (due && at(cue.phase).visible()) play(level, cue);
            }
        }
    }

    private void play(ClientLevel level, Cue cue) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        double[] place = world(cue.phase, Vec3.ZERO);
        Vec3 at = cue.at == null ? null : apply(place, vec(cue.at));
        switch (cue.kind) {
            case "sound" -> sound(level, at, cue.layers);
            case "shake" -> {
                double near = 1 - at.distanceTo(player.position()) / cue.reach;
                if (near > 0) CombatCameraFx.addTrauma((float) (cue.power * near), 0, 0);
            }
            default -> {
                if (at(cue.phase).at().distanceToSqr(player.position()) > HEARING * HEARING) return;
                int picks = cue.pick == 0 ? cue.points.length : cue.pick;
                for (int i = 0; i < picks; i++) {
                    Vec3 local = vec(cue.points[cue.pick == 0 ? i : level.random.nextInt(cue.points.length)]);
                    Vec3 point = apply(place, local);
                    if (cue.snap) {
                        // 离地太高的招式没有落点，也就没有飞石
                        double ground = ground(level, point.add(0, -local.y, 0));
                        if (Double.isNaN(ground)) continue;
                        point = new Vec3(point.x, ground + local.y, point.z);
                    }
                    if (cue.kind.equals("debris")) RealmArtDebris.stones(level, point, cue.count, cue.speed, cue.size);
                    else RealmArtDebris.bits(level, point, cue.burst());
                }
            }
        }
    }

    void hit(Vec3 point, boolean audible) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        RealmArtDebris.bits(level, point, scene.cues().hit().bits);
        if (audible) sound(level, point, scene.cues().hit().layers);
    }

    private static void sound(ClientLevel level, Vec3 at, Object[][] layers) {
        var player = Minecraft.getInstance().player;
        if (player == null || at.distanceToSqr(player.position()) > HEARING * HEARING) return;
        for (var layer : layers) {
            var event = BuiltInRegistries.SOUND_EVENT.get(ResourceLocation.parse((String) layer[0]));
            if (event != null) level.playLocalSound(at.x, at.y, at.z, event, SoundSource.PLAYERS,
                    ((Number) layer[1]).floatValue(), ((Number) layer[2]).floatValue(), false);
        }
    }

    /** 功法界面里的演示：没有地形和世界光照，明暗直接写进颜色。 */
    static void preview(GuiGraphics g, RealmArtScene scene, RealmArtTimeline art, double tick, TechniqueCombatGrowth growth, Vec3 eye) {
        var matrix = g.pose().last().pose();
        double[] still = {1, 0, 0, -eye.x, 0, 1, 0, -eye.y, 0, 0, 1, -eye.z};
        var places = new double[art.phases().size() + 1][];
        places[0] = still;
        for (int i = 1; i < places.length; i++) {
            double[] grown = growth(art.phases().get(i - 1).area(), growth);
            places[i] = grown == null ? still : multiply(still, grown, new double[12]);
        }
        for (int pass = 0; pass < 3; pass++) {
            boolean glow = pass == 2;
            var layer = switch (pass) {
                case 0 -> CombatRenderTypes.realmArtPanel(scene.texture());
                case 1 -> CombatRenderTypes.realmArtPanelGround(scene.texture());
                default -> CombatRenderTypes.realmArtPanelGlow(scene.texture());
            };
            var out = g.bufferSource().getBuffer(layer);
            var target = new Target() {
                @Override public double[] place(int phase) { return places[phase + 1]; }
                @Override public double lift(int phase, double x, double z) { return 0; }
                @Override public boolean sees(double x, double y, double z, double r) { return true; }
                @Override public void quad(int phase, Kind kind, double[] p, float[] uv, int at, double nx, double ny, double nz, double alpha) {
                    double shade = kind == Kind.LIT ? Math.min(1, .46 + .34 * Math.max(0, ny) + .22 * Math.max(0, -nz * .6 + nx * .8)) : 1;
                    int tone = (int) Math.round(shade * 255), color = (int) Math.round(Mth.clamp(glow || kind == null ? alpha : 1, 0, 1) * 255) << 24 | tone << 16 | tone << 8 | tone;
                    for (int k = 0; k < 4; k++)
                        out.addVertex(matrix, (float) (p[k * 3] + eye.x), (float) (p[k * 3 + 1] + eye.y), (float) (p[k * 3 + 2] + eye.z))
                                .setUv(uv[at + k * 2], uv[at + k * 2 + 1]).setColor(color);
                }
            };
            if (pass != 1) actors(scene, tick, glow, target, 36_000);
            for (int i = 0; pass > 0 && i < scene.drapes().length; i++) {
                var drape = scene.drapes()[i];
                double alpha = drape.alpha(tick);
                if ((drape.kind() == Kind.GLOW) != glow || alpha < .01) continue;
                var corners = new double[12];
                var uvs = new float[8];
                for (int k = 0; k < 4; k++) {
                    int s = k == 1 || k == 2 ? 1 : 0, t = k > 1 ? 1 : 0;
                    Vec3 p = apply(places[drape.phase() + 1], local(drape, s, t));
                    corners[k * 3] = p.x;
                    corners[k * 3 + 1] = p.y + .03 + i * .02;
                    corners[k * 3 + 2] = p.z;
                    uvs[k * 2] = drape.u()[s];
                    uvs[k * 2 + 1] = drape.v()[t];
                }
                target.quad(drape.phase(), null, corners, uvs, 0, 0, 1, 0, alpha);
            }
            g.bufferSource().endBatch(layer);
        }
    }

    /** 顶点写到哪里由调用处决定，坐标都以相机为原点。 */
    private interface Target {
        /** 阶段的摆放矩阵，不该出现时返回空。 */
        double[] place(int phase);
        double lift(int phase, double x, double z);
        boolean sees(double x, double y, double z, double radius);
        void quad(int phase, Kind kind, double[] corners, float[] uvs, int uv, double nx, double ny, double nz, double alpha);
    }

    private static int actors(RealmArtScene scene, double tick, boolean glow, Target target, int budget) {
        double[] row = new double[15], placed = new double[12], mixed = new double[12], full = new double[12], corners = new double[12];
        int used = 0;
        for (var actor : scene.actors()) {
            double[] place = target.place(actor.phase());
            if (place == null || !actor.sample(tick, row) || row[12] < .004) continue;
            multiply(place, row, placed);
            if (actor.snap()) placed[7] += target.lift(actor.phase(), actor.snapX(), actor.snapZ());
            var clip = scene.clips()[actor.clip()];
            double frame = clip.blend() ? Mth.clamp(row[14], 0, clip.count() - 1) : Math.floorMod(Mth.floor(row[13]), clip.count());
            int low = (int) frame;
            double rest = frame - low;
            var model = scene.models()[clip.first() + low];
            var next = rest > 0 ? scene.models()[clip.first() + low + 1] : model;
            for (int i = 0; i < model.length; i++) {
                var shape = scene.shapes()[model[i].shape()];
                if ((shape.kind() == Kind.GLOW) != glow) continue;
                double[] own = model[i].matrix();
                if (rest > 0) {
                    for (int k = 0; k < 12; k++) mixed[k] = Mth.lerp(rest, own[k], next[i].matrix()[k]);
                    own = mixed;
                }
                used += shape(shape, multiply(placed, own, full), actor.phase(), row[12], target, corners, budget - used);
            }
        }
        return used;
    }

    private static int shape(RealmArtScene.Shape shape, double[] m, int phase, double alpha, Target target, double[] out, int budget) {
        double a = m[5] * m[10] - m[6] * m[9], b = m[6] * m[8] - m[4] * m[10], c = m[4] * m[9] - m[5] * m[8];
        double det = m[0] * a + m[1] * b + m[2] * c;
        if (Math.abs(det) < 1e-9 || budget < shape.quads()) return 0;
        float[] box = shape.bounds();
        double x = (box[0] + box[3]) * .5, y = (box[1] + box[4]) * .5, z = (box[2] + box[5]) * .5;
        double stretch = Math.sqrt(Math.max(Math.max(m[0] * m[0] + m[4] * m[4] + m[8] * m[8], m[1] * m[1] + m[5] * m[5] + m[9] * m[9]),
                m[2] * m[2] + m[6] * m[6] + m[10] * m[10]));
        double reach = Math.sqrt((box[3] - x) * (box[3] - x) + (box[4] - y) * (box[4] - y) + (box[5] - z) * (box[5] - z)) * stretch;
        if (!target.sees(m[0] * x + m[1] * y + m[2] * z + m[3], m[4] * x + m[5] * y + m[6] * z + m[7],
                m[8] * x + m[9] * y + m[10] * z + m[11], reach)) return 0;
        // 逆矩阵的转置：把朝向换到世界，也把相机换回模型自己的坐标来剔除背面
        double[] n = {a, b, c, m[2] * m[9] - m[1] * m[10], m[0] * m[10] - m[2] * m[8], m[1] * m[8] - m[0] * m[9],
                m[1] * m[6] - m[2] * m[5], m[2] * m[4] - m[0] * m[6], m[0] * m[5] - m[1] * m[4]};
        for (int i = 0; i < 9; i++) n[i] /= det;
        double eyeX = -(n[0] * m[3] + n[3] * m[7] + n[6] * m[11]);
        double eyeY = -(n[1] * m[3] + n[4] * m[7] + n[7] * m[11]);
        double eyeZ = -(n[2] * m[3] + n[5] * m[7] + n[8] * m[11]);
        float[] points = shape.points(), normals = shape.normals();
        int used = 0;
        for (int q = 0; q < shape.quads(); q++) {
            int p = q * 12;
            double nx = normals[q * 3], ny = normals[q * 3 + 1], nz = normals[q * 3 + 2];
            double facing = nx * (eyeX - points[p]) + ny * (eyeY - points[p + 1]) + nz * (eyeZ - points[p + 2]);
            if (facing <= 0 && !shape.doubled()) continue;
            for (int k = 0; k < 12; k += 3) {
                double px = points[p + k], py = points[p + k + 1], pz = points[p + k + 2];
                out[k] = m[0] * px + m[1] * py + m[2] * pz + m[3];
                out[k + 1] = m[4] * px + m[5] * py + m[6] * pz + m[7];
                out[k + 2] = m[8] * px + m[9] * py + m[10] * pz + m[11];
            }
            double wx = n[0] * nx + n[1] * ny + n[2] * nz, wy = n[3] * nx + n[4] * ny + n[5] * nz, wz = n[6] * nx + n[7] * ny + n[8] * nz;
            double size = (facing < 0 ? -1 : 1) / Math.sqrt(wx * wx + wy * wy + wz * wz);
            target.quad(phase, shape.kind(), out, shape.uvs(), q * 8, wx * size, wy * size, wz * size, alpha);
            used++;
        }
        return used;
    }

    private static double[] multiply(double[] a, double[] b, double[] out) {
        for (int row = 0; row < 12; row += 4) {
            for (int column = 0; column < 4; column++)
                out[row + column] = a[row] * b[column] + a[row + 1] * b[4 + column] + a[row + 2] * b[8 + column];
            out[row + 3] += a[row + 3];
        }
        return out;
    }

    private static Vec3 apply(double[] m, Vec3 p) {
        return new Vec3(m[0] * p.x + m[1] * p.y + m[2] * p.z + m[3], m[4] * p.x + m[5] * p.y + m[6] * p.z + m[7],
                m[8] * p.x + m[9] * p.y + m[10] * p.z + m[11]);
    }

    private static Vec3 vec(double[] p) {
        return new Vec3(p[0], p[1], p[2]);
    }
}
