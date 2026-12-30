package com.example.yuanxian.combat.art;

import com.example.yuanxian.combat.definition.CombatStyles;
import com.google.gson.Gson;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** 亲传卷的战斗参数也界定了哪些功法只能由师承传授。灵力消耗取自功法目录。 */
public record MentorshipSwordArt(Kind kind, String move, String color, int cooldown, int durationTicks,
        int intervalTicks, double range, double radius, double halfHeight, int targets, double damage,
        double push, int arrows, double reduction) {
    public enum Kind { SWEEP, BARRAGE, ORBIT, SANCTUARY }

    public MentorshipSwordArt {
        if (kind == null || move == null || !color.matches("[0-9a-f]{6}")
                || cooldown < 20 || cooldown > 1200 || durationTicks < 1 || durationTicks > cooldown
                || intervalTicks < 1 || intervalTicks > durationTicks || !(radius > 0 && radius <= 8)
                || !(range >= 0 && range <= 16) || (kind == Kind.ORBIT) != (range == 0)
                || !(push >= 0 && push <= 2) || !(reduction >= 0 && reduction < 1)
                || kind == Kind.SWEEP && !(halfHeight > 0 && halfHeight <= 2)
                || kind == Kind.SANCTUARY && reduction == 0)
            throw new IllegalArgumentException("亲传剑术的范围或时序无效：" + kind);
        if (kind == Kind.SWEEP || kind == Kind.BARRAGE) {
            if (targets < 1 || targets > 12 || !(damage > 0 && damage <= 4) || arrows != 0)
                throw new IllegalArgumentException("亲传剑术的伤害参数无效：" + kind);
        } else if (arrows < 1 || arrows > 16 || targets != 0 || damage != 0) {
            throw new IllegalArgumentException("守阵飞剑数量无效：" + kind);
        }
    }

    private static final Map<ResourceLocation, MentorshipSwordArt> ARTS = load();

    public static Optional<MentorshipSwordArt> find(ResourceLocation id) {
        return Optional.ofNullable(ARTS.get(id));
    }

    public static Optional<MentorshipSwordArt> ward(ResourceLocation id) {
        return find(id).filter(spec -> spec.kind == Kind.ORBIT || spec.kind == Kind.SANCTUARY);
    }

    private static Map<ResourceLocation, MentorshipSwordArt> load() {
        String path = "/data/yuanxian/combat/mentorship_sword_arts.json";
        try (var input = MentorshipSwordArt.class.getResourceAsStream(path)) {
            if (input == null) throw new IllegalStateException("Missing " + path);
            var rows = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
            var arts = new LinkedHashMap<ResourceLocation, MentorshipSwordArt>();
            var gson = new Gson();
            rows.entrySet().forEach(row -> arts.put(ResourceLocation.parse(row.getKey()),
                    gson.fromJson(row.getValue(), MentorshipSwordArt.class)));
            return java.util.Collections.unmodifiableMap(arts);
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot load " + path, failure);
        }
    }

    static void register(List<ArtDefinition> definitions, CombatStyles styles, java.util.Set<ResourceLocation> ids) {
        ARTS.forEach((id, spec) -> {
            var move = ResourceLocation.fromNamespaceAndPath("yuanxian", spec.move());
            var style = styles.move(move).orElseThrow().style().id();
            if (!ids.add(id) || styles.weapons().stream().noneMatch(weapon -> weapon.style().equals(style)
                    && weapon.family().equals(Optional.of("sword"))))
                throw new IllegalArgumentException("亲传剑术编号或动作无效：" + id);
            boolean wave = spec.kind == Kind.SWEEP;
            var phase = new ArtDefinition.Phase(move, wave ? "line" : "ring", wave ? spec.range : spec.radius,
                    wave ? 90 : 360, wave ? spec.radius * 2 : 1, 1, wave ? spec.halfHeight : 1,
                    spec.damage > 0 ? spec.damage : 1, Math.max(1, spec.targets), 0,
                    RealmArtTimeline.NO_REACTION, wave ? "arc" : "ring");
            int rgb = Integer.parseInt(spec.color, 16);
            definitions.add(new ArtDefinition(id, ResourceLocation.parse("yuanxian:sword"), "sword", -1,
                    LockedSwordDefinition.techniqueCost(id), spec.cooldown, 0, 90, 1, false, true, 6, 1,
                    (rgb >> 16) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f, 24,
                    List.of(phase), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty()));
        });
    }
}
