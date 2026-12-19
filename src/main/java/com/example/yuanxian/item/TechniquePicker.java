package com.example.yuanxian.item;

import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.fate.FateReworkRules;
import com.example.yuanxian.cultivation.growth.TechniqueGrowth;
import com.example.yuanxian.cultivation.growth.TechniqueGrowthRules;
import com.example.yuanxian.network.TechniquePickerPayload;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** Only the holder's own inventory and profile are editable through the picker. */
public final class TechniquePicker {
    private TechniquePicker() {}

    public static ItemStack manual(RegistryAccess registries, ResourceLocation id) {
        if (id.equals(ModCultivationRegistries.BASIC_BREATHING_TECHNIQUE_ID))
            return new ItemStack(ModItems.BASIC_BREATHING_MANUAL.get());
        return TechniqueManualItem.manualFor(registries, id);
    }

    public static void request(ServerPlayer player, TechniquePickerPayload request) {
        if (!player.isAlive() || player.isRemoved() || player.isSpectator() || !QualityPicker.held(player)) return;
        var id = request.technique();
        var definition = ModCultivationRegistries.technique(player.registryAccess(), id).orElse(null);
        if (definition == null || request.action() != TechniquePickerPayload.Action.MASTERY && request.points() != 0) return;
        String result = switch (request.action()) {
            case MANUAL -> giveManual(player, id);
            case LEARN -> learn(player, id, definition);
            case MASTERY -> setMastery(player, id, definition, request.points());
        };
        PacketDistributor.sendToPlayer(player, new TechniquePickerPayload.Feedback(id, result));
    }

    private static String giveManual(ServerPlayer player, ResourceLocation id) {
        var stack = manual(player.registryAccess(), id);
        if (stack.isEmpty()) return "这门功法没有秘籍。";
        return QualityPicker.insert(player, stack) ? "秘籍已放入背包。" : "背包空间不足。";
    }

    private static String learn(ServerPlayer player, ResourceLocation id, TechniqueDefinition definition) {
        if (CultivationService.getProfile(player).learnedTechniques().containsKey(id)) return "已学会这门功法。";
        if (FateReworkRules.HEART_ID.equals(id)) return "由厚土圣胎传承。";
        // 取物器跳过研读和资质门槛，普通学习入口仍按原规则执行。
        var result = CultivationService.updateProfile(player, profile -> profile.learnTechnique(id, definition));
        return result.success() ? "已学会这门功法。" : "功法未能写入修炼档案。";
    }

    private static String setMastery(ServerPlayer player, ResourceLocation id, TechniqueDefinition definition, int points) {
        if (!CultivationService.getProfile(player).learnedTechniques().containsKey(id)) return "请先学会这门功法。";
        var spec = TechniqueGrowth.definition(TechniqueGrowthRules.bundled(), id, ignored -> definition).orElse(null);
        if (spec == null || points < 0 || points > spec.cap()) return "熟练度超出范围。";
        var result = CultivationService.setTechniqueMastery(player, id, points);
        return result.success() ? "熟练度已设为 " + points + "。" : "未能调整熟练度。";
    }
}
