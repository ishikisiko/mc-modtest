package com.example.yuanxian.combat.art;

import com.example.yuanxian.combat.definition.AnimationDefinition;
import com.example.yuanxian.combat.definition.AttackMoveDefinition;
import com.example.yuanxian.combat.definition.CameraCues;
import com.example.yuanxian.combat.definition.MoveFeedback;
import com.example.yuanxian.combat.definition.ReactionDefinition;
import com.example.yuanxian.stats.DamageType;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/** Generated from the reviewed choreography and damage table. Shared by both sides. */
public record RealmArtTimeline(ResourceLocation id, ResourceLocation template, String route, int realm,
        int grade, int qi, int cooldown, int length, int rgb, int targets, int perEnemy, int singleMultiplier,
        String role, boolean dot, List<Phase> phases, List<Strike> strikes, List<Vec3> movement) {
    private static final String DATA = "/data/yuanxian/combat/realm_art_timelines.json";
    public static final ReactionDefinition NO_REACTION = new ReactionDefinition(0, 0, 0, 0);

    public RealmArtTimeline {
        phases = List.copyOf(phases);
        strikes = List.copyOf(strikes);
        movement = List.copyOf(movement);
        int phaseCount = phases.size();
        if (realm < 0 || realm > 4 || grade < 1 || grade > 4 || qi < 1 || cooldown < 20 || cooldown > 1200
                || length < 12 || length > 180 || targets < 1 || targets > 12 || perEnemy < 1
                || phases.isEmpty() || phases.size() > 6 || strikes.isEmpty()
                || strikes.stream().anyMatch(s -> s.phase() < 0 || s.phase() >= phaseCount || s.tick() >= length)
                || (!movement.isEmpty() && movement.size() != length + 1))
            throw new IllegalArgumentException("Invalid realm art " + id);
    }

    public enum Form { LINE, FAN, DISC, RING }
    public enum Mode { HIT, PUSH, PULL, LIFT, SLOW, BURN, HEAL, GUARD, MARK, BREAK, PARRY, LEASH, AIR, SILENCE }
    public enum Trigger { TIMED, PROJECTILE, AIR_NET, MOVING_WALL }
    public enum Peak { NONE, CHARGING, TIP, RIM, NEAR_LINE, AXIS, CENTER, CROSSING, FLANKS, HEAD, HIGH_TIP, NEAR_PILLAR }

    /** Phase-local horizontal footprint. Positive local Z is forward. */
    public record Footprint(Form form, double x, double z, double a, double b, double turn) {
        public Vec3 start() { return new Vec3(x, 0, z); }
        public Vec3 forward() {
            double radians = Math.toRadians(turn);
            return new Vec3(Math.sin(radians), 0, Math.cos(radians));
        }
        public Vec3 at(double along, double side) {
            Vec3 dir = forward();
            return start().add(dir.scale(along)).add(dir.z * side, 0, -dir.x * side);
        }
        public Vec3 center() { return form == Form.LINE ? at(a * .5, 0) : start(); }
        public double radius() { return form == Form.LINE ? Math.hypot(a * .5, b * .5) : a; }
        public double along(Vec3 local) { return local.subtract(start()).dot(forward()); }
        public double side(Vec3 local) {
            Vec3 dir = forward(), delta = local.subtract(start());
            return delta.x * dir.z - delta.z * dir.x;
        }
        public boolean contains(Vec3 local, double padding) {
            Vec3 delta = local.subtract(start());
            double distance = delta.horizontalDistance();
            return switch (form) {
                case LINE -> along(local) >= -padding && along(local) <= a + padding
                        && Math.abs(side(local)) <= b * .5 + padding;
                case DISC -> distance <= a + padding;
                case RING -> distance >= b - padding && distance <= a + padding;
                case FAN -> distance <= a + padding && (distance <= padding
                        || Math.abs(Math.atan2(side(local), along(local))) <= Math.toRadians(b * .5)
                            + Math.atan2(padding, distance));
            };
        }
    }

    public record Phase(double start, double duration, Footprint area, double height, String effect, Mode mode) {
        public int startTick() { return (int)Math.round(start * 20); }
        public int endTick() { return (int)Math.round((start + duration) * 20); }
        public boolean active(int frame) { return frame >= startTick() && frame <= endTick(); }
        public double progress(double frame) { return (frame / 20 - start) / duration; }
    }

    public record Strike(int tick, int phase, int group, int wave, int targets, int perEnemy,
            int base, int peak, int peakTargets, String label, Peak condition, Trigger trigger,
            List<Footprint> parts, List<Footprint> exclude) {
        public Strike {
            parts = List.copyOf(parts);
            exclude = List.copyOf(exclude);
            if (tick < -1 || group < 0 || wave < 0 || phase < 0 || targets < 1 || targets > 12
                    || perEnemy < 1 || base <= 0 || base > 600 || peak > 600 || peakTargets > targets
                    || (trigger == Trigger.TIMED) != (tick >= 0)
                    || (condition == Peak.NONE) != (peak == 0) || (peak == 0) != (peakTargets == 0)
                    || (peak > 0 && peak <= base))
                throw new IllegalArgumentException("Invalid realm art strike");
        }
    }

    public String family() { return element().isPresent() ? "elemental" : route; }
    public ResourceLocation school() {
        return identifier(element().isPresent() ? route + "_arts" : route);
    }
    public Optional<DamageType> element() {
        return switch (route) {
            case "metal" -> Optional.of(DamageType.METAL);
            case "wood" -> Optional.of(DamageType.WOOD);
            case "water" -> Optional.of(DamageType.WATER);
            case "fire" -> Optional.of(DamageType.FIRE);
            case "earth" -> Optional.of(DamageType.EARTH);
            default -> Optional.empty();
        };
    }
    public boolean ride() { return !movement.isEmpty(); }
    public boolean splitFx(int phase) {
        if (phase < 0 || phase >= phases.size()) return false;
        return switch (id.getPath()) {
            case "jiuyao_zhuitian" -> phases.get(phase).effect().equals("meteor");
            case "dingjun_sanzhuang" -> phases.get(phase).effect().equals("stakes");
            case "baimu_chengchun" -> phases.get(phase).effect().equals("rootCrown");
            default -> false;
        };
    }
    /** 每个独立落点单列一条轨迹，不拆判定阶段和每敌命中上限。 */
    public record FxTrack(int phase, int wave, Footprint area) {}
    public List<FxTrack> tracks() {
        var result = new ArrayList<FxTrack>();
        for (int i = 0; i < phases.size(); i++) {
            if (splitFx(i)) {
                for (var strike : strikes) if (strike.phase() == i)
                    result.add(new FxTrack(i, strike.wave(), strike.parts().getFirst()));
            } else result.add(new FxTrack(i, -1, phases.get(i).area()));
        }
        return List.copyOf(result);
    }

    public double visualProgress(Phase phase, double tick) {
        if (!id.getPath().equals("tayun_zhuiyue") || !phase.effect().equals("hand")) return phase.progress(tick);
        // 巨掌模型在动作轨迹的 5/7 处触地；压掌和余波分别映射到实际落掌帧前后。
        double impact = firstStrike();
        double contact = 5.0 / 7.0;
        return tick <= impact ? contact * (tick - phase.startTick()) / (impact - phase.startTick())
                : contact + (1 - contact) * (tick - impact) / (phase.endTick() - impact);
    }
    public double range() {
        return phases.stream().map(Phase::area).mapToDouble(s -> s.center().horizontalDistance() + s.radius()).max().orElse(1);
    }
    public int firstStrike() {
        return strikes.stream().mapToInt(s -> s.tick() < 0 ? phases.get(s.phase()).startTick() : s.tick()).min().orElseThrow();
    }
    public AttackMoveDefinition move(AttackMoveDefinition templateMove) {
        int first = firstStrike();
        var base = templateMove.feedback();
        var feedback = new MoveFeedback(base.swingSound(), base.swingPitch(), base.hitSound(),
                realm >= 2 ? base.heavyLayerSound() : Optional.empty(), realm >= 2, 0, .12F + realm * .055F, 0);
        var camera = new CameraCues(.6F + realm * .36F, 0, -realm * .45F, 0, 0);
        return new AttackMoveDefinition(id, "cultivation.technique.yuanxian." + id.getPath(),
                templateMove.kind(), length, first, first, 1, targets, range(), length - 1, length,
                NO_REACTION, new AnimationDefinition(id, length), templateMove.hitbox(), Optional.empty(),
                feedback, camera);
    }

    private static class Holder {
        static final Map<ResourceLocation, RealmArtTimeline> ALL = load();
    }

    public static Optional<RealmArtTimeline> find(ResourceLocation id) { return Optional.ofNullable(Holder.ALL.get(id)); }
    public static List<RealmArtTimeline> all() { return List.copyOf(Holder.ALL.values()); }

    private static Map<ResourceLocation, RealmArtTimeline> load() {
        try (var in = RealmArtTimeline.class.getResourceAsStream(DATA);
             var reader = new InputStreamReader(Objects.requireNonNull(in, DATA), StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            if (integer(root, "schema") != 1) throw new IllegalArgumentException("Realm art schema");
            var records = new LinkedHashMap<ResourceLocation, RealmArtTimeline>();
            for (var raw : root.getAsJsonArray("arts")) {
                var row = raw.getAsJsonObject();
                var id = identifier(string(row, "id"));
                var phases = new ArrayList<Phase>();
                for (var element : row.getAsJsonArray("events")) {
                    var p = element.getAsJsonObject();
                    phases.add(new Phase(number(p, "t"), number(p, "d"), footprint(p), number(p, "h"),
                            string(p, "fx"), symbol(Mode.class, p, "mode")));
                }
                var strikes = new ArrayList<Strike>();
                for (var element : row.getAsJsonArray("strikes")) {
                    var s = element.getAsJsonObject();
                    strikes.add(new Strike(integer(s, "tick"), integer(s, "event"), integer(s, "group"),
                            integer(s, "wave"), integer(s, "targets"), integer(s, "per_enemy"), integer(s, "base"),
                            integer(s, "peak"), integer(s, "peak_targets"), string(s, "label"), symbol(Peak.class, s, "condition"),
                            symbol(Trigger.class, s, "mode"), parts(s.getAsJsonArray("parts")), parts(s.getAsJsonArray("exclude"))));
                }
                JsonArray c = row.getAsJsonArray("color");
                int color = c.get(0).getAsInt() << 16 | c.get(1).getAsInt() << 8 | c.get(2).getAsInt();
                var motion = new ArrayList<Vec3>();
                for (var element : row.getAsJsonArray("movement")) {
                    var p = element.getAsJsonArray();
                    motion.add(new Vec3(p.get(0).getAsDouble(), p.get(1).getAsDouble(), p.get(2).getAsDouble()));
                }
                var spec = new RealmArtTimeline(id, identifier(string(row, "template")), string(row, "route"),
                        integer(row, "realm"), integer(row, "grade"), integer(row, "qi"), integer(row, "cooldown"),
                        integer(row, "length"), color, integer(row, "targets"), integer(row, "per_enemy"),
                        integer(row, "single"), string(row, "role"), row.get("dot").getAsBoolean(), phases, strikes, motion);
                if (records.put(id, spec) != null) throw new IllegalArgumentException("Duplicate timeline " + id);
            }
            if (records.size() != 132) throw new IllegalArgumentException("Incomplete realm art catalogue");
            return java.util.Collections.unmodifiableMap(records);
        } catch (Exception failure) {
            throw new IllegalStateException("Cannot load realm art timelines", failure);
        }
    }

    private static List<Footprint> parts(JsonArray array) {
        var parts = new ArrayList<Footprint>();
        for (var element : array) parts.add(footprint(element.getAsJsonObject()));
        return parts;
    }

    private static Footprint footprint(JsonObject p) {
        return new Footprint(symbol(Form.class, p, "form"), number(p, "x"), number(p, "z"),
                number(p, "a"), number(p, "b"), number(p, "turn"));
    }

    private static ResourceLocation identifier(String path) { return ResourceLocation.fromNamespaceAndPath("yuanxian", path); }
    private static String string(JsonObject row, String key) { return row.get(key).getAsString(); }
    private static int integer(JsonObject row, String key) { return row.get(key).getAsInt(); }
    private static double number(JsonObject row, String key) { return row.get(key).getAsDouble(); }
    private static <T extends Enum<T>> T symbol(Class<T> type, JsonObject row, String key) {
        return Enum.valueOf(type, string(row, key).toUpperCase(Locale.ROOT));
    }
}
