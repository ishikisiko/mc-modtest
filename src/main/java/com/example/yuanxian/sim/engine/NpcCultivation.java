package com.example.yuanxian.sim.engine;

import com.example.yuanxian.sim.cultivation.SpiritualPowerMath;
import com.example.yuanxian.sim.model.Person;
import com.example.yuanxian.sim.combat.NpcCombatProfile;
import com.example.yuanxian.stats.CultivationStatsRules;
import com.example.yuanxian.stats.RealmKey;

/** 命簿拥有身份、品质和当前灵力；化身不会重新抽取或补满。 */
public final class NpcCultivation {
    private NpcCultivation() { }

    public static void initialize(SimContext ctx, Person p) {
        if (p.fates != null) return;
        p.prodigy = prodigy(ctx, p.id, p.root);
        p.fates = ctx.data.npcFates().roll(p.root, p.prodigy, ctx.rng(p.id, Purpose.NPC_FATES));
        reached(ctx, p);
        p.spiritualPower = powerCap(ctx,p);
    }

    public static CultivationStatsRules.Body body(SimContext ctx, Person p) {
        return CultivationStatsRules.bundled().at(key(ctx, p), p.foundationQuality, p.goldenCoreQuality);
    }
    public static long powerCap(SimContext ctx,Person p) {
        return SpiritualPowerMath.capacity(body(ctx,p).power(), ctx.data.npcFates().effect(p.fates,"power_cap_bonus"),
                ctx.data.npcHearts().capacity(p.hearts.spirit()));
    }

    public static RealmKey key(SimContext ctx, Person p) {
        String realm = ctx.realm(p).id();
        return new RealmKey(realm.indexOf(':') < 0 ? "yuanxian:" + realm : realm, p.stage);
    }

    static boolean prodigy(SimContext ctx, int id, int[] root) {
        return Roots.gradeIndex(ctx.rules.roots(), root) == 0
                || ctx.rng(id, Purpose.NPC_PRODIGY).chance(CultivationStatsRules.bundled().npcProdigyChance());
    }

    /** 品质取决于人物身份，炼气期配装与日后筑基读取同一次判定。 */
    public static int quality(long seed, long person, boolean prodigy, int purpose) {
        if (!prodigy) return 1;
        return com.example.yuanxian.sim.SimRng.at(seed, 0, person, purpose)
                .chance(CultivationStatsRules.bundled().npcUpperQualityChance()) ? 3 : 2;
    }

    /** 只在成功达到阶段时补上尚未确定的品质，小阶段与刷新不重抽。 */
    public static void reached(SimContext ctx, Person p) {
        if (p.realm < ctx.realms.indexOf("foundation_establishment")) p.foundationQuality = 0;
        if (p.realm < ctx.realms.indexOf("golden_core")) p.goldenCoreQuality = 0;
        if (p.realm >= ctx.realms.indexOf("foundation_establishment") && p.foundationQuality == 0)
            p.foundationQuality = quality(ctx.state.seed, p.id, p.prodigy, Purpose.NPC_FOUNDATION_QUALITY);
        if (p.realm >= ctx.realms.indexOf("golden_core") && p.goldenCoreQuality == 0)
            p.goldenCoreQuality = quality(ctx.state.seed, p.id, p.prodigy, Purpose.NPC_GOLDEN_QUALITY);
        var body = body(ctx, p);
        p.spiritualPower = SpiritualPowerMath.clamp(p.spiritualPower, powerCap(ctx,p));
    }

    /** 境界只增加自身贡献，战斗档案中的装备生命贡献仍然保留。 */
    public static void advanced(SimContext ctx, Person p, CultivationStatsRules.Body previous) {
        reached(ctx, p);
        resizeCombatHealth(ctx, p, body(ctx, p).health() - previous.health(), true);
        NpcHeartTraining.study(ctx, p);
    }

    static void resizeCombatHealth(SimContext ctx, Person p, double delta, boolean realmChange) {
        if (delta == 0) return;
        var old = ctx.state.combat.profiles.get(p.id);
        if (old == null) return;
        double healthBonus = ctx.data.npcFates().effect(p.fates, "health");
        if (realmChange) healthBonus += ctx.data.npcFates().effect(p.fates, "body_health_bonus");
        double maximum = Math.clamp(old.maximumHealth() + delta * (1 + healthBonus), 1,
                CultivationStatsRules.bundled().maximumHealth());
        if (maximum != old.maximumHealth()) ctx.state.combat.profiles.put(p.id,
                new NpcCombatProfile(Math.min(old.health(), maximum), maximum, old.weapon(), old.recoveryUntil(),
                        Math.incrementExact(old.revision()), old.lastAttacker(), old.lastDamageTick(), old.body(),
                        old.cooldowns(), old.landingDelay()));
    }

    public static boolean spend(SimContext ctx, int id, long cost) {
        if (cost < 0) throw new IllegalArgumentException("灵力消耗不能为负");
        Person p = ctx.state.persons.get(id);
        if (p == null) return false;
        var next = SpiritualPowerMath.spend(p.spiritualPower, powerCap(ctx,p), cost);
        if (next.isEmpty()) return false;
        p.spiritualPower = next.getAsLong();
        return true;
    }

    public static boolean recover(SimContext ctx, int id, long amount) {
        if (amount < 0) throw new IllegalArgumentException("灵力恢复不能为负");
        Person p = ctx.state.persons.get(id);
        if (p == null) return false;
        long next = SpiritualPowerMath.recover(p.spiritualPower, powerCap(ctx,p), amount);
        if (next == p.spiritualPower) return false;
        p.spiritualPower = next;
        return true;
    }

    public static int recoveryFactor(SimContext ctx, int id) {
        Person p = ctx.state.persons.get(id);
        if (p == null || ctx.technique(p) == null) return 10_000;
        return (int) Math.min(Integer.MAX_VALUE, Math.round(Cultivation.techniqueFactor(ctx, p, true) * 10_000));
    }

    public static void validate(com.example.yuanxian.sim.data.RealmTable realms, Person p) {
        validate(realms,p,com.example.yuanxian.sim.fate.NpcFatePool.bundled());
    }
    public static void validate(com.example.yuanxian.sim.data.RealmTable realms, Person p,com.example.yuanxian.sim.fate.NpcFatePool pool) {
        validate(realms, p, pool, 0);
    }
    public static void validate(com.example.yuanxian.sim.data.RealmTable realms, Person p,
            com.example.yuanxian.sim.fate.NpcFatePool pool, int heartCapacity) {
        boolean foundation = p.realm >= realms.indexOf("foundation_establishment");
        boolean golden = p.realm >= realms.indexOf("golden_core");
        if (!(foundation ? validQuality(p.prodigy, p.foundationQuality) : p.foundationQuality == 0)
                || !(golden ? validQuality(p.prodigy, p.goldenCoreQuality) : p.goldenCoreQuality == 0))
            throw new com.example.yuanxian.sim.SimFormatException("person " + p.id + " has invalid cultivation qualities");
        long cap = CultivationStatsRules.bundled().at(new RealmKey("yuanxian:" + realms.get(p.realm).id(), p.stage),
                p.foundationQuality, p.goldenCoreQuality).power();
        cap=SpiritualPowerMath.capacity(cap,pool.effect(p.fates,"power_cap_bonus"),heartCapacity);
        if (p.spiritualPower < 0 || p.spiritualPower > cap)
            throw new com.example.yuanxian.sim.SimFormatException("person " + p.id + " has invalid spiritual power");
    }
    private static boolean validQuality(boolean prodigy, int quality) {
        return prodigy ? quality == 2 || quality == 3 : quality == 1;
    }
}
