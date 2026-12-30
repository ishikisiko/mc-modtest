package com.example.yuanxian.equipment.immortal;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/** Server and client read the same authored numbers through the exported catalogue. */
public final class ArmorSetRules {
    static final String PATH = "/data/yuanxian/immortal_equipment/catalogue.json";

    public enum Kind {
        TINGYU("qi_tingyu", "reduction health_cap cooldown rain_cooldown"),
        MOQING("qi_moqing", "speed duration cooldown"),
        CHIXIA("qi_chixia", "shield range duration cooldown"),
        WUYAO("zhuji_wuyao_yeque", "reduction health_cap facing_arc wall_range cooldown"),
        BAIQING("zhuji_baiqing_lingyun", "fall_distance distance_bonus extra_distance_cap duration cooldown"),
        YUHENG("zhuji_yuheng_yizhuang", "refund qi_cap duration cooldown"),
        JINWU("jindan_jinwu", "record_window duration range arc targets attack_fraction cooldown"),
        ZIXIAO("jindan_zixiao", "loss_threshold skill_bonus duration cooldown"),
        TAIYIN("jindan_taiyin", "record_window range duration slow_duration cooldown"),
        XINGHE("yuanying_xinghe", "minimum_range range record_window duration qi_cost cooldown"),
        JIUSE("yuanying_jiuse", "record_window shield duration cooldown"),
        QINGDI("yuanying_qingdi", "heal range duration pulse qi_cost cooldown"),
        XUANJI("huashen_xuanji", "reduction health_cap range facing_arc duration qi_cost cooldown"),
        TAIXU("huashen_taixu", "fraction health_cap delay dodge_reduction duration qi_cost cooldown"),
        DARI("huashen_dari", "heat_fraction health_cap attack_fraction max_attack_fraction range arc targets duration qi_cost cooldown");

        private final String id;
        private final Set<String> parameters;
        private final ResourceLocation source;

        Kind(String id, String parameters) {
            this.id = id;
            this.parameters = Set.of(parameters.split(" "));
            this.source = ResourceLocation.fromNamespaceAndPath("yuanxian", "armor_set/" + id);
        }

        public String id() { return id; }
        public ResourceLocation source() { return source; }

        public static Kind fromId(String id) {
            for (Kind value : values()) {
                if (value.id.equals(id)) return value;
            }
            throw new IllegalArgumentException("未知套装 " + id);
        }
    }

    public record Curve(int armorLimit, int toughnessLimit, double reductionLimit, double overflowSoftness,
                        double pressureWeight) {
        public static final float VANILLA_ARMOR_LIMIT = 30;
        public static final float VANILLA_EFFECTIVE_LIMIT = 20;

        public float effectiveLimit() { return (float) (25 * reductionLimit); }

        public float effectiveArmor(float armor, float toughness, float damage, float retainedArmor) {
            float basic = Math.min(armor, VANILLA_ARMOR_LIMIT);
            float pressure = damage / (2 + toughness / 4);
            float base = Math.clamp((basic - pressure) * retainedArmor, basic * .2f, VANILLA_EFFECTIVE_LIMIT);
            double excess = Math.max(0, armor - VANILLA_ARMOR_LIMIT) * retainedArmor;
            return (float) (base + (effectiveLimit() - base) * excess
                    / (excess + overflowSoftness + pressureWeight * pressure));
        }
    }

    public record Definition(Kind kind, String name, int level, double two, Map<String, Double> four) {
        public Definition {
            four = Map.copyOf(four);
            if (!four.keySet().equals(kind.parameters) || level < 1 || level > 5) {
                throw new IllegalArgumentException("套装参数与效果定义不符 " + kind.id);
            }
        }

        public boolean active() { return four.containsKey("qi_cost"); }
        public double number(String key) { return four.get(key); }
        public int ticks(String key) { return four.get(key).intValue(); }
        public String percent(String key) { return percentage(number(key)); }
        public String value(String key) { return display(number(key)); }
        public String seconds(String key) { return display(number(key) / 20); }

        public long spiritCost(long maximum) {
            // Use decimal arithmetic so a whole-point cost never rounds up due to binary noise.
            return scaledSpirit(maximum, number("qi_cost"), RoundingMode.CEILING);
        }

        public String twoDescription() {
            String percent = percentage(two);
            return switch (kind) {
                case TINGYU -> "游泳速度 +" + percent;
                case MOQING -> "地面疾跑速度 +" + percent;
                case CHIXIA -> "生命上限 +" + display(two);
                case WUYAO -> "爆炸伤害减少 " + percent;
                case BAIQING -> "安全落差 +" + display(two) + " 格";
                case YUHENG -> "灵力上限 +" + display(two);
                case JINWU -> "火属性抗性 +" + percent;
                case ZIXIAO -> "韧性上限 +" + percent;
                case TAIYIN -> "水属性抗性 +" + percent;
                case XINGHE -> "每次自然回灵 +" + display(two);
                case JIUSE -> "五行抗性各 +" + percent;
                case QINGDI -> "丹药和主动治疗的受疗量 +" + percent;
                case XUANJI -> "最终伤害减少 " + percent;
                case TAIXU -> "敌方迟滞的减速幅度降低 " + percent;
                case DARI -> "着火和灼痕伤害减少 " + percent;
            };
        }

        public List<String> fourDescription() {
            return switch (kind) {
                case TINGYU -> List.of("潜行接箭时减免 " + percent("reduction") + "，最多抵最大生命的 " + percent("health_cap"),
                        "露天淋雨时冷却 " + seconds("rain_cooldown") + " 秒");
                case MOQING -> List.of("身法实际避开攻击后，地面移速 +" + percent("speed"),
                        "持续 " + seconds("duration") + " 秒");
                case CHIXIA -> List.of("被敌方直接攻击打掉生命后给自己和附近伤势最重的队友护盾",
                        "每人吸收自身最大生命的 " + percent("shield") + "，持续 " + seconds("duration") + " 秒");
                case WUYAO -> List.of("背靠实墙接正面近战时减免 " + percent("reduction"),
                        "最多抵最大生命的 " + percent("health_cap"));
                case BAIQING -> List.of("从 " + value("fall_distance") + " 格落差着地后 " + seconds("duration") + " 秒内",
                        "下次地面身法距离 +" + percent("distance_bonus") + "，最多多移 " + value("extra_distance_cap") + " 格");
                case YUHENG -> List.of(seconds("duration") + " 秒内两门不同的付费绝技先后命中",
                        "返第二门耗灵的 " + percent("refund") + "，最多返最大灵力的 " + percent("qi_cap"));
                case JINWU -> List.of(seconds("record_window") + " 秒内两次火法命中后，下次近战放出火浪",
                        "火浪造成基础攻击 " + percent("attack_fraction") + " 的火伤");
                case ZIXIAO -> List.of("一击失去至少 " + percent("loss_threshold") + " 最大生命后",
                        seconds("duration") + " 秒内用绝技反击该敌人，首击倍率 +" + percent("skill_bonus"));
                case TAIYIN -> List.of("水法命中后 " + seconds("record_window") + " 秒内向后闪避，在起点留下霜地",
                        "首个踏入的敌人受到 " + seconds("slow_duration") + " 秒水系迟滞");
                case XINGHE -> List.of("在两处相距 " + value("minimum_range") + " 至 " + value("range") + " 格的落脚点按技能键",
                        "星门维持 " + seconds("duration") + " 秒，自己和队友潜行空手右击各可通行一次");
                case JIUSE -> List.of(seconds("record_window") + " 秒内用两种不同五行法术命中",
                        "获得最大生命 " + percent("shield") + " 的五行护盾，持续 " + seconds("duration") + " 秒");
                case QINGDI -> List.of("种下灵芽，每 " + seconds("pulse") + " 秒治疗附近伤势最重的友方",
                        "每跳治疗自身最大生命的 " + percent("heal") + "，持续 " + seconds("duration") + " 秒");
                case XUANJI -> List.of("架守 " + seconds("duration") + " 秒，抵挡下一次正面攻击的 " + percent("reduction") + " 伤害",
                        "也可替身后友方承担这部分伤害，上限为自身最大生命的 " + percent("health_cap"),
                        "架守成功时，受击者这一击不损失韧性");
                case TAIXU -> List.of("开启后 " + seconds("duration") + " 秒内，首击的 " + percent("fraction") + " 失血延后 " + seconds("delay") + " 秒",
                        "上限为自身最大生命的 " + percent("health_cap") + "，实际闪避可消去暂缓部分的一半");
                case DARI -> List.of("蓄热期间储存 " + percent("heat_fraction") + " 的失血，最多为最大生命的 " + percent("health_cap"),
                        "再次按键释放火浪，倍率随蓄热从基础攻击的 " + percent("attack_fraction") + " 到 " + percent("max_attack_fraction"));
            };
        }
    }

    private record Data(Curve curve, Map<Kind, Definition> sets, Map<ResourceLocation, Definition> skills) { }
    private static final class Bundled {
        private static final Data DATA = load();
    }

    private ArmorSetRules() { }

    public static Curve curve() { return Bundled.DATA.curve(); }
    public static Definition get(Kind kind) { return Bundled.DATA.sets().get(kind); }
    public static Optional<Definition> skill(ResourceLocation id) { return Optional.ofNullable(Bundled.DATA.skills().get(id)); }
    public static List<Definition> skills() {
        return java.util.Arrays.stream(Kind.values()).map(ArmorSetRules::get).filter(Definition::active).toList();
    }

    static long scaledSpirit(long maximum, double fraction, RoundingMode rounding) {
        return BigDecimal.valueOf(maximum).multiply(BigDecimal.valueOf(fraction)).setScale(0, rounding).longValueExact();
    }

    public static String percentage(double fraction) { return display(fraction * 100) + "%"; }

    private static String display(double n) {
        return BigDecimal.valueOf(n).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private static Data load() {
        var sets = new EnumMap<Kind, Definition>(Kind.class);
        var skills = new HashMap<ResourceLocation, Definition>();
        try (var stream = ArmorSetRules.class.getResourceAsStream(PATH)) {
            if (stream == null) throw new IllegalStateException("缺少五境套装规则");
            var root = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            var curveData = root.getAsJsonObject("armor_curve");
            var curve = new Curve(curveData.get("armor_limit").getAsInt(), curveData.get("toughness_limit").getAsInt(),
                    number(curveData, "reduction_limit"), number(curveData, "overflow_softness"),
                    number(curveData, "pressure_weight"));
            if (curve.armorLimit() < Curve.VANILLA_ARMOR_LIMIT || curve.toughnessLimit() < 20
                    || curve.reductionLimit() < .8 || curve.reductionLimit() >= 1 || curve.overflowSoftness() <= 0)
                throw new IllegalArgumentException("高阶护甲曲线非法");
            for (var row : root.getAsJsonArray("sets")) {
                var set = row.getAsJsonObject();
                var kind = Kind.fromId(set.get("id").getAsString());
                var bonuses = set.getAsJsonObject("bonuses");
                var fourData = bonuses.getAsJsonObject("four");
                var four = new HashMap<String, Double>();
                for (String key : fourData.keySet()) four.put(key, number(fourData, key));
                var definition = new Definition(kind, set.get("name").getAsString(), set.get("level").getAsInt(),
                        number(bonuses, "two"), four);
                if (sets.put(kind, definition) != null) throw new IllegalArgumentException("重复套装 " + kind.id);
                if (definition.active()) skills.put(kind.source(), definition);
            }
            if (sets.size() != Kind.values().length) throw new IllegalArgumentException("套装规则不齐全");
            return new Data(curve, Map.copyOf(sets), Map.copyOf(skills));
        } catch (IOException | RuntimeException exception) {
            throw new IllegalStateException("无法读取五境套装规则", exception);
        }
    }

    private static double number(JsonObject object, String key) {
        double value = object.get(key).getAsDouble();
        if (!Double.isFinite(value) || value < 0) throw new IllegalArgumentException("套装数值非法 " + key);
        return value;
    }
}
