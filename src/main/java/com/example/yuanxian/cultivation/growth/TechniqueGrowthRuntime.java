package com.example.yuanxian.cultivation.growth;

import com.example.yuanxian.combat.session.CombatSessionManager;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.TechniqueCategory;
import com.example.yuanxian.cultivation.fate.SchoolInsight;
import com.example.yuanxian.cultivation.fate.SchoolInsightRuntime;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.meditation.InventoryBatchRemoval;
import com.example.yuanxian.cultivation.meditation.MeditationManager;
import com.example.yuanxian.cultivation.technique.TechniqueRequirementEvaluator;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import java.util.function.Function;

/** Bounded player intentions and committed combat outcomes enter the existing profile service here. */
public final class TechniqueGrowthRuntime {
    private TechniqueGrowthRuntime() { }
    public static Function<ResourceLocation, TechniqueDefinition> lookup(ServerPlayer player) {
        return id -> ModCultivationRegistries.technique(player.registryAccess(), id).orElse(null);
    }
    public static boolean eligible(ServerPlayer player, ResourceLocation id) {
        if (!player.isAlive() || player.isRemoved() || !player.gameMode.isSurvival()) return false;
        var profile = CultivationService.getProfile(player);
        var definition = lookup(player).apply(id);
        return profile.awakened() && profile.learnedTechniques().containsKey(id)
                && TechniqueGrowth.definition(TechniqueGrowthRules.bundled(), id, lookup(player)).isPresent()
                && TechniqueRequirementEvaluator.evaluate(profile, definition, MeditationManager.realmLookup(player),
                        MeditationManager.elementLookup(player)).status() == TechniqueRequirementEvaluator.Status.SATISFIED;
    }
    public static void intent(ServerPlayer player, ResourceLocation id, int action, long revision) {
        if (!eligible(player, id)) { message(player, "当前不能修习这门功法，请检查已学功法和修习条件。"); return; }
        var profile = CultivationService.getProfile(player);
        if (profile.learnedTechniques().get(id).revision() != revision) { message(player, "功法状态已更新，请重新选择。"); return; }
        if (action == 0) { MeditationManager.requestPractice(player, id); return; }
        if (action == 3) { MeditationManager.requestRefinement(player, id, revision); return; }
        if (action < 1 || action > 2 || MeditationManager.active(player) || CombatSessionManager.hudBusy(player)
                || player.containerMenu != player.inventoryMenu) {
            message(player, "请结束当前修习、战斗动作或容器操作后再参悟。"); return;
        }
        var rules = TechniqueGrowthRules.bundled();
        var choice = TechniqueGrowth.choose(rules, id, action - 1, revision, profile, lookup(player)).orElse(null);
        if (choice == null) { message(player, "参悟条件不足、状态已更新，或已选择此方向。"); return; }
        if (!InventoryBatchRemoval.payForProfile(player, choice.stoneCost(), choice.replacement())) {
            message(player, "下品灵石不足或提交失败，本次参悟未生效。"); return;
        }
        message(player, "已参悟「" + rules.find(id).orElseThrow().insights().get(action - 1).name() + "」，同门其他参悟方向已替换。");
    }
    public static void hit(ServerPlayer player, ResourceLocation id) {
        var definition = lookup(player).apply(id);
        if (definition != null && definition.category() == TechniqueCategory.ACTIVE) award(player, id);
    }

    public static void award(ServerPlayer player, ResourceLocation id) {
        if (id == null || !eligible(player, id)) return;
        var lookup = lookup(player);
        var rules = TechniqueGrowthRules.bundled();
        var spec = TechniqueGrowth.definition(rules, id, lookup).orElseThrow();
        int amount = spec.category() == TechniqueCategory.ACTIVE && rules.find(id).isEmpty()
                ? rules.defaultActiveHitGain() : Math.max(1, spec.hitGain());
        if (spec.category() == TechniqueCategory.ACTIVE && spec.hitGain() == 0) return;
        var profile = CultivationService.getProfile(player);
        var progress = profile.learnedTechniques().get(id);
        var next = SchoolInsight.gain(progress, amount,
                SchoolInsightRuntime.bonus(player, lookup.apply(id), "school_mastery"), spec.cap());
        if (!next.equals(progress)) CultivationService.replaceProfile(player, profile.withTechniqueProgress(id, next));
    }

    // Keys are the server action, projectile, or damage source, not a time window.
    private static final ThreadLocal<Object> VARIANT_ACTION = new ThreadLocal<>();
    public static void withCombatAction(Object action, Runnable effect) {
        var previous = VARIANT_ACTION.get();
        if (action != null) VARIANT_ACTION.set(action);
        try { effect.run(); } finally {
            if (previous == null) VARIANT_ACTION.remove(); else VARIANT_ACTION.set(previous);
        }
    }

    private static final java.util.Map<Object, CombatAwards> COMBAT_AWARDS = new java.util.WeakHashMap<>();
    private static final class CombatAwards {
        boolean attack;
        final java.util.Set<java.util.UUID> defenders = new java.util.HashSet<>();
    }

    public static void damageReceipt(net.minecraft.world.entity.LivingEntity target,
            net.minecraft.world.damagesource.DamageSource source, boolean healthDamage, boolean absorbed) {
        if (!(source.getEntity() instanceof net.minecraft.world.entity.LivingEntity attacker)
                || !(healthDamage || absorbed) || !com.example.yuanxian.combat.runtime.CombatActors.mayHarm(attacker, target)
                || !(attacker instanceof ServerPlayer || target instanceof ServerPlayer)) return;
        Object key = VARIANT_ACTION.get();
        if (key == null) key = CombatSessionManager.masteryContact(attacker);
        if (key == null) key = source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.Projectile shot ? shot : source;
        var awards = COMBAT_AWARDS.computeIfAbsent(key, ignored -> new CombatAwards());
        var slots = com.example.yuanxian.cultivation.data.HeartMethod.Slot.ATTACK;
        if (healthDamage && attacker instanceof ServerPlayer player
                && com.example.yuanxian.combat.runtime.CombatImpact.direct(target, source))
            com.example.yuanxian.combat.runtime.AirMovement.contact(player);
        if (healthDamage && attacker instanceof ServerPlayer player && !awards.attack) {
            awards.attack = true;
            award(player, CultivationService.getProfile(player).equippedHeart(slots).orElse(null));
        }
        if (target instanceof ServerPlayer player && target.isAlive() && awards.defenders.add(player.getUUID()))
            award(player, CultivationService.getProfile(player)
                    .equippedHeart(com.example.yuanxian.cultivation.data.HeartMethod.Slot.DEFENSE).orElse(null));
    }

    public static int multiplier(ServerPlayer player, ResourceLocation id, TechniqueGrowthRules.Effect effect) {
        var profile = CultivationService.getProfile(player);
        return TechniqueGrowthRules.UNIT + TechniqueGrowth.bonus(
                TechniqueGrowth.definition(TechniqueGrowthRules.bundled(), id, lookup(player)).orElse(null),
                profile.learnedTechniques().get(id), effect);
    }
    public static int multiplier(net.minecraft.world.entity.LivingEntity actor, ResourceLocation id, TechniqueGrowthRules.Effect effect) {
        return actor instanceof ServerPlayer player ? multiplier(player,id,effect)
                : actor instanceof com.example.yuanxian.entity.npc.NpcEntity npc
                    ? com.example.yuanxian.entity.npc.NpcSkillRuntime.multiplier(npc,id,effect) : TechniqueGrowthRules.UNIT;
    }
    public static void hit(net.minecraft.world.entity.LivingEntity actor, ResourceLocation id) {
        if (actor instanceof ServerPlayer player) hit(player,id);
        else if(actor instanceof com.example.yuanxian.entity.npc.NpcEntity npc)
            com.example.yuanxian.entity.npc.NpcSkillRuntime.hit(npc,id);
    }
    public static void message(ServerPlayer player, String text) { player.sendSystemMessage(Component.literal(text)); }
}
