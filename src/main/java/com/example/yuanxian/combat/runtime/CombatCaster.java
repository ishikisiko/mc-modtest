package com.example.yuanxian.combat.runtime;

import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.data.TechniqueCategory;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.technique.TechniqueRequirementEvaluator;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.entity.npc.NpcSkillRuntime;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** 主体适配。玩家档案仍由 CultivationService 修改，普通测试 NPC 保存自己的配置。 */
public final class CombatCaster {
    private CombatCaster() { }
    public static ServerLevel level(LivingEntity actor) { return (ServerLevel) actor.level(); }
    public static int slot(LivingEntity actor) { return actor instanceof ServerPlayer p ? p.getInventory().selected : -1; }
    public static String name(LivingEntity actor) { return actor.getName().getString(); }
    public static boolean inventoryFree(LivingEntity actor) { return !(actor instanceof ServerPlayer p) || p.containerMenu == p.inventoryMenu; }
    public static void message(LivingEntity actor, Component text) { if (actor instanceof ServerPlayer p) p.displayClientMessage(text, true); }
    public static void message(LivingEntity actor, Component text, boolean overlay) { if (actor instanceof ServerPlayer p) p.displayClientMessage(text, overlay); }
    public static boolean active(LivingEntity actor) {
        return actor instanceof ServerPlayer p ? p.isAlive() && !p.isRemoved() && !p.isSpectator()
                && com.example.yuanxian.combat.CombatService.getMode(p) == com.example.yuanxian.combat.CombatMode.CULTIVATION
                : actor instanceof NpcEntity npc && com.example.yuanxian.entity.npc.NpcCombatRuntime.canAct(npc);
    }
    public static CultivationProfile profile(LivingEntity actor) {
        if (actor instanceof ServerPlayer p) return CultivationService.getProfile(p);
        if (actor instanceof NpcEntity npc) return NpcSkillRuntime.profile(npc);
        throw new IllegalArgumentException("此身体没有修炼档案");
    }
    public static boolean eligible(LivingEntity actor, TechniqueDefinition technique) {
        return eligible(actor, profile(actor), technique);
    }
    static boolean eligible(LivingEntity actor, CultivationProfile profile, TechniqueDefinition technique) {
        if (technique.category() == TechniqueCategory.MOVEMENT && technique.previous().isPresent()
                && !profile.learnedTechniques().containsKey(technique.previous().get())) return false;
        return actor instanceof NpcEntity npc
                ? TechniqueRequirementEvaluator.evaluate(profile, technique, id -> NpcSkillRuntime.realm(npc, id)).satisfied()
                : TechniqueRequirementEvaluator.evaluate(actor.registryAccess(), profile, technique).satisfied();
    }
    public static long power(LivingEntity actor) {
        return actor instanceof ServerPlayer p ? CultivationService.getProfile(p).currentSpiritualPower()
                : com.example.yuanxian.entity.npc.NpcCultivationRuntime.current((NpcEntity) actor);
    }
    public static long capacity(LivingEntity actor) {
        return actor instanceof ServerPlayer p ? CultivationService.spiritualPowerCap(p)
                : com.example.yuanxian.entity.npc.NpcCultivationRuntime.cap((NpcEntity) actor);
    }
    public static boolean spend(LivingEntity actor, long amount) {
        boolean spent = com.example.yuanxian.cultivation.qi.SpiritualPowerRuntime.spend(actor, amount);
        if (spent) com.example.yuanxian.equipment.traits.InnateGearCombat.paid(actor, amount);
        return spent;
    }
    public static boolean recover(LivingEntity actor, long amount) {
        return com.example.yuanxian.cultivation.fate.FateActors.recoverPower(actor, amount);
    }
}
