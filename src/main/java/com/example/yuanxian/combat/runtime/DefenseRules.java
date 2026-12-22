package com.example.yuanxian.combat.runtime;

import com.example.yuanxian.combat.art.ArtCooldowns;
import com.example.yuanxian.cultivation.growth.TechniqueGrowthRuntime;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.entity.npc.NpcSkillRuntime;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** 通用规则、附加效果和基础闪身的冷却分别结算；更换栏位不刷新已用效果。 */
public record DefenseRules(int perfectTicks, double combatDistance, int quickCooldown, int rescueTicks,
                           int echoTicks, int echoHits, int phaseTicks, double guardCap, double capPerCharge,
                           double absorbedPerQi, double guardPoise, double guardHeal, int parryTicks,
                           int parryPoise, double fireRadius, double firePush,
                           int bodyTicks, double bodyDamageLimit, Map<String, Special> specials) {
    private static final ArtCooldowns COOLDOWNS = new ArtCooldowns();
    private static final DefenseRules DATA = load();

    public record Special(int cost, int cooldown) {
        public Special {
            if (cost < 0 || cooldown <= 0) throw new IllegalArgumentException("身法触发条件无效");
        }
    }

    public DefenseRules {
        if (perfectTicks < 1 || combatDistance <= 0 || quickCooldown < 1 || rescueTicks < 1
                || echoTicks < 1 || echoHits < 1 || phaseTicks < 1 || guardCap <= 0 || capPerCharge < 0
                || absorbedPerQi <= 0 || guardPoise < 0 || guardPoise > 1 || guardHeal < 0
                || parryTicks < 1 || parryPoise <= 0
                || fireRadius <= 0 || firePush <= 0 || bodyTicks < 1
                || bodyDamageLimit <= 0 || bodyDamageLimit >= 1) throw new IllegalArgumentException("身法参数无效");
        specials = Map.copyOf(specials);
    }

    public static DefenseRules get() { return DATA; }

    private static DefenseRules load() {
        try (var stream = DefenseRules.class.getResourceAsStream("/data/yuanxian/combat/defense.json")) {
            if (stream == null) throw new IllegalStateException("缺少闪身护身配置");
            return new Gson().fromJson(new InputStreamReader(stream, StandardCharsets.UTF_8), DefenseRules.class);
        } catch (IOException exception) {
            throw new IllegalStateException("无法读取身法配置", exception);
        }
    }

    static int remaining(LivingEntity actor, ResourceLocation id) {
        int time = COOLDOWNS.remaining(actor.getUUID(), id.toString(), actor.level().getGameTime());
        return actor instanceof NpcEntity npc ? Math.max(time, NpcSkillRuntime.cooldown(npc, id)) : time;
    }

    static boolean trigger(LivingEntity actor, ResourceLocation id) {
        var effect = DATA.specials.get(id.getPath());
        if (effect == null || remaining(actor, id) > 0 || effect.cost() > 0 && !CombatCaster.spend(actor, effect.cost()))
            return false;
        long now = actor.level().getGameTime();
        COOLDOWNS.start(actor.getUUID(), id.toString(), now, effect.cooldown());
        if (actor instanceof NpcEntity npc) NpcSkillRuntime.cooldown(npc, id, now + effect.cooldown());
        return true;
    }

    static void award(LivingEntity actor, ResourceLocation id) {
        if (actor instanceof ServerPlayer player) TechniqueGrowthRuntime.award(player, id);
        else if (actor instanceof NpcEntity npc) NpcSkillRuntime.award(npc, id, 1);
    }

    static void prune(long now) { COOLDOWNS.prune(now); }
    static void clear() { COOLDOWNS.clear(); }
}
