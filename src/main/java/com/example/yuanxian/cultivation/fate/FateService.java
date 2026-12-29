package com.example.yuanxian.cultivation.fate;

import com.example.yuanxian.cultivation.CultivationAttachments;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.time.CultivationServerConfig;
import net.minecraft.core.RegistryAccess;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import java.util.*;

public final class FateService {
    private static final Map<UUID, Long> REQUESTS = new HashMap<>();
    private FateService() { }
    public static FateState state(ServerPlayer player) { return player.getData(CultivationAttachments.FATES.get()); }
    public static FateState state(net.minecraft.world.entity.LivingEntity actor) {
        return actor instanceof ServerPlayer player ? state(player)
                : actor instanceof com.example.yuanxian.entity.npc.NpcEntity npc
                    ? com.example.yuanxian.entity.npc.NpcFateRuntime.state(npc) : FateState.empty();
    }
    public static boolean has(net.minecraft.world.entity.LivingEntity actor, String id) {
        return activeDefinition(actor, id).isPresent();
    }
    static Optional<FateDefinition> activeDefinition(net.minecraft.world.entity.LivingEntity actor, String id) {
        var fates = state(actor);
        if (!fates.confirmed() || !fates.selected().contains(id)) return Optional.empty();
        var key = ResourceLocation.parse(id);
        return actor.registryAccess().registry(ModCultivationRegistries.INNATE_FATES)
                .flatMap(registry -> registry.getOptional(key))
                .filter(def -> actor instanceof ServerPlayer player ? def.active(CultivationService.getProfile(player).spiritualRoot())
                        : def.enabled() && def.npcEligible());
    }
    public static int budget() { return CultivationServerConfig.fateBudget(); }
    public static Map<String, FateDefinition> definitions(RegistryAccess registries) {
        Map<String, FateDefinition> result = new TreeMap<>();
        registries.registry(ModCultivationRegistries.INNATE_FATES).ifPresent(r ->
                r.keySet().forEach(id -> result.put(id.toString(), r.get(id))));
        return Collections.unmodifiableMap(result);
    }
    public static Map<String, FateDefinition> active(ServerPlayer player) {
        if (!state(player).confirmed()) return Map.of();
        var root = CultivationService.getProfile(player).spiritualRoot();
        Map<String, FateDefinition> result = new TreeMap<>();
        definitions(player.registryAccess()).forEach((id, def) -> { if (def.active(root)) result.put(id, def); });
        return result;
    }
    public static Map<String, FateDefinition> active(net.minecraft.world.entity.LivingEntity actor) {
        if (actor instanceof ServerPlayer player) return active(player);
        if (!FateActors.supported(actor) || !state(actor).confirmed()) return Map.of();
        Map<String,FateDefinition> result = new TreeMap<>();
        definitions(actor.registryAccess()).forEach((id,definition) -> { if (definition.enabled()&&definition.npcEligible()) result.put(id,definition); });
        return result;
    }
    public static double effect(net.minecraft.world.entity.LivingEntity actor, String effect) {
        if (!FateActors.supported(actor) || actor.level().isClientSide()) return 0;
        var state = state(actor);
        if (!state.confirmed()) return 0;
        var registry = actor.registryAccess().registry(ModCultivationRegistries.INNATE_FATES).orElse(null);
        if (registry == null) return 0;
        double amount = 0;
        for (String id : state.selected()) {
            var definition = registry.get(ResourceLocation.parse(id));
            if (definition == null || !definition.enabled()) continue;
            if (actor instanceof ServerPlayer player
                    ? definition.active(CultivationService.getProfile(player).spiritualRoot()) : definition.npcEligible())
                amount += definition.effect(effect);
        }
        return "earth_bonus".equals(effect) ? amount + SacredHeart.earthDamage(actor) : amount;
    }
    public static boolean intent(ServerPlayer player, long revision, List<String> selected, long token,
                                 String school, int weapon) {
        return request(player, revision, selected, SteleAwakeningSessions.valid(player, token), school, weapon);
    }

    /** 仅供有权限的管理员对指定角色进行诊断。 */
    public static boolean diagnosticIntent(CommandSourceStack source, ServerPlayer player, long revision,
                                           List<String> selected, String school, int weapon) {
        if (!source.hasPermission(2)) return false;
        return request(player, revision, selected, true, school, weapon);
    }

    private static boolean request(ServerPlayer player, long revision, List<String> selected,
                                   boolean authorized, String school, int weapon) {
        long now = player.getServer().overworld().getGameTime();
        if (now < REQUESTS.getOrDefault(player.getUUID(), Long.MIN_VALUE)) return false;
        REQUESTS.put(player.getUUID(), now + FateRules.bundled().requestTicks());
        String error;
        try {
            if (!authorized) error = "session";
            else if (!player.isAlive() || player.isRemoved() || player.isSpectator()) error = "state";
            else if (CultivationService.getProfile(player).spiritualRoot().isEmpty()) error = "root";
            else {
                var definitions = definitions(player.registryAccess());
                var replacement = FateSelection.transition(state(player), revision, selected, definitions, budget());
                OpeningGift.validate(replacement, weapon);
                var insight = SchoolInsight.confirm(replacement.selected(), definitions, school,
                        SchoolInsightRuntime.schools(player.registryAccess()).keySet());
                CultivationService.confirmFates(player, replacement, insight, weapon);
                OpeningGift.claim(player);
                CompanionSwordRuntime.claim(player);
                MartialRuntime.claim(player);
                return true;
            }
        } catch (IllegalArgumentException | ArithmeticException e) {
            error = Set.of("school", "weapon", "confirmed", "stale", "count", "budget", "unavailable")
                    .contains(String.valueOf(e.getMessage())) ? e.getMessage() : "unavailable";
        }
        player.displayClientMessage(Component.translatable("fate.yuanxian.error." + error), false);
        CultivationService.syncToClient(player);
        return false;
    }
    public static void forget(ServerPlayer player) {
        REQUESTS.remove(player.getUUID());
        FateSenses.forget(player);
        CompanionSwordRuntime.forget(player);
        TemperedBonesRuntime.forget(player);
        SwordObsessionRuntime.forget(player);
        SwordHeartRuntime.forget(player);
        WindStepRuntime.clear(player);
        FireSpiritRuntime.forget(player);
        SteleAwakeningSessions.forget(player);
    }
    public static void stop() { REQUESTS.clear(); FateSenses.clear(); HeavyHandRuntime.clear(); CompanionSwordRuntime.clear(); TemperedBonesRuntime.stop(); SwordObsessionRuntime.clear();
        SwordHeartRuntime.stop(); WindStepRuntime.clearAll(); FireSpiritRuntime.clear(); }
}
