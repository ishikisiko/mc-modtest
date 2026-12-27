package com.example.yuanxian.entity.beast;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

/** 战斗和客户端读同一份时序；所有数字来自元婴首领蓝图。 */
public record NascentRules(String realm, Map<String, Fighter> fighters, Soul soul, Plume plume, Artifacts artifacts) {
    public record Fighter(int stage, int health) {}
    public record Soul(double transfer, int brokenTicks, int orderStun, int soulTicks,
                       double chargeRange, double chargeSpeed, double retreat, double escapeRange, double airHeight,
                       double paperSpacing, int paperInterval, double paperHeight, double possessedPower,
                       int possessedLead, double summonDistance, int orphanTicks) {}
    public record Plume(int count, int interval, int fallTicks, double height, double overlap, double fallPower,
                        double secondPhase, double slide, int slideTicks, int rainWarning,
                        int rainCount, int rainInterval, double angle, int recallWarning, int recallInterval,
                        int recallTravel, double recallWidth, double recallPower, int fallStun, int floorSearch,
                        double hover, int slideAt, int rainAt, int recallAt) {
        public int glowAt(int index) { return recallAt + index * recallInterval; }
        public int pullAt(int index) { return glowAt(index) + recallWarning; }
        public boolean glowing(int index, double tick) { return tick >= glowAt(index) && tick < pullAt(index); }
    }
    public record Artifacts(int bellDuration, int bellCooldown, int guardRange, double guardPower,
                            int screenDuration, int screenCooldown, double screenDistance,
                            double screenHalfWidth, double screenHeight, int notesGain, int lampDuration,
                            int lampCooldown, double lampRadius, int stepDuration, int stepCooldown, double stepLift) {}

    public NascentRules {
        fighters = Map.copyOf(fighters);
        if (fighters.size() != 3 || fighters.values().stream().anyMatch(f -> f.health <= 0 || f.stage < 0 || f.stage > 2)
                || soul.transfer < 0 || soul.transfer >= 1 || soul.chargeSpeed <= 0 || soul.soulTicks < 1 || soul.orderStun < 1
                || plume.count < 1 || plume.count > 8 || plume.interval <= plume.fallTicks
                || plume.recallTravel <= 0 || plume.rainInterval <= 0 || plume.slideTicks <= 0 || plume.fallStun < 1
                || plume.slideAt + plume.slideTicks + plume.rainWarning != plume.rainAt)
            throw new IllegalArgumentException("元婴首领的气血或招式时序无效");
    }

    public Fighter fighter(LivingEntity entity) {
        String id = EntityType.getKey(entity.getType()).getPath();
        return Objects.requireNonNull(fighters.get(id), id);
    }

    public static boolean fixedHealth(LivingEntity entity) {
        return entity instanceof NascentBossEntity || entity instanceof TombCorpseKingEntity king && king.isBoundCorpse();
    }

    public static NascentRules get() { return Holder.VALUE; }
    private static final class Holder {
        static final NascentRules VALUE = load();
        static NascentRules load() {
            String path = "data/yuanxian/beast/nascent_battle.json";
            try (var input = NascentRules.class.getResourceAsStream("/" + path)) {
                if (input == null) throw new IllegalStateException("缺少 " + path);
                var reader = new InputStreamReader(input, StandardCharsets.UTF_8);
                return new Gson().fromJson(BeastJson.parseStrict(path, reader), NascentRules.class);
            } catch (IOException ex) {
                throw new IllegalStateException("读取元婴首领规则失败", ex);
            }
        }
    }
}
