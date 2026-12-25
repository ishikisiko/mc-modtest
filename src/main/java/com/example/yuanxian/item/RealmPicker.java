package com.example.yuanxian.item;

import com.example.yuanxian.cultivation.CultivationMemory;
import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.RealmStageDefinition;
import com.example.yuanxian.cultivation.fate.PhoenixRuntime;
import com.example.yuanxian.cultivation.meditation.MeditationManager;
import com.example.yuanxian.cultivation.root.SpiritualRootAwakeningService;
import com.example.yuanxian.cultivation.tribulation.SpiritTrial;
import com.example.yuanxian.cultivation.tribulation.TribulationManager;
import com.example.yuanxian.network.RealmPickerPayload;
import com.example.yuanxian.stats.StatsRules;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/** 取物器的境界编辑只作用于持有者。普通突破和复境仍使用各自的结算入口。 */
public final class RealmPicker {
    private RealmPicker() {}

    public record Option(int slot, ResourceLocation realm, String realmKey, RealmStageDefinition stage, int order) {
        public boolean unawakened() {
            return stage.id().equals(ModCultivationRegistries.MORTAL_UNAWAKENED_STAGE_ID);
        }

        public long progressAfter(CultivationProfile profile) {
            return Math.min(profile.cultivationProgress(), stage.cultivationCap().orElse(0L));
        }

        public int stabilityAfter(CultivationProfile profile) {
            return Math.min(profile.stability(), stage.stabilityCap().orElse(0));
        }
    }

    public record Choice(int slot, int foundation, int golden, int nascent, int spirit) {
        public Choice through(int order) {
            return new Choice(slot, order >= 1 ? foundation : 0, order >= 2 ? golden : 0,
                    order >= 3 ? nascent : 0, order >= 4 ? spirit : 0);
        }

        boolean validFor(Option target) {
            return !target.unawakened() && slot == target.slot()
                    && validGrade(foundation, target.order() >= 1, 4)
                    && validGrade(golden, target.order() >= 2, 3)
                    && validGrade(nascent, target.order() >= 3, 3)
                    && validGrade(spirit, target.order() >= 4, 3);
        }

        private static boolean validGrade(int grade, boolean reached, int maximum) {
            return reached ? grade >= 1 && grade <= maximum : grade == 0;
        }
    }

    /** 两端按同一数表顺序枚举，只列出当前世界已注册且有玩家属性的阶段。 */
    public static List<Option> options(RegistryAccess access) {
        var registry = access.registryOrThrow(ModCultivationRegistries.REALMS);
        var rules = StatsRules.bundled();
        var result = new ArrayList<Option>();
        for (var entry : rules.realms()) {
            var id = ResourceLocation.parse(entry.id());
            var realm = registry.get(id);
            if (realm == null) continue;
            for (var stage : realm.stages()) {
                var key = rules.playerAliases().get(stage.id().toString());
                if (key != null && key.realmId().equals(entry.id()))
                    result.add(new Option(result.size(), id, realm.translationKey(), stage, entry.order()));
            }
        }
        return List.copyOf(result);
    }

    public static Choice current(List<Option> options, CultivationProfile profile) {
        int slot = options.stream().filter(option -> option.realm().equals(profile.realmId())
                        && option.stage().id().equals(profile.stageId()))
                .mapToInt(Option::slot).findFirst().orElse(-1);
        return new Choice(slot, profile.foundationQuality(), profile.goldenCoreQuality(),
                profile.memory().nascentQuality(), profile.memory().spiritQuality());
    }

    public static void request(ServerPlayer player, RealmPickerPayload request) {
        if (!QualityPicker.canEdit(player)) return;
        String message = apply(player, request);
        PacketDistributor.sendToPlayer(player, new RealmPickerPayload.Feedback(request.selection(), message));
    }

    static String rejection(List<Option> options, CultivationProfile profile, RealmPickerPayload request) {
        var original = current(options, profile);
        if (original.slot() < 0 || !original.equals(request.expected())) return "境界或突破记录已变动，请重新选择。";
        var choice = request.selection();
        if (choice.slot() < 0 || choice.slot() >= options.size()) return "该阶段不可用。";
        if (!choice.validFor(options.get(choice.slot()))) return "该阶段不支持所选的突破类型。";
        return null;
    }

    private static String apply(ServerPlayer player, RealmPickerPayload request) {
        if (PhoenixRuntime.active(player)) return "余烬凝聚期间不能修改境界。";
        if (MeditationManager.active(player) || TribulationManager.isActive(player) || TribulationManager.recovering(player))
            return "请等修炼、突破或劫后调息结束。";
        var profile = CultivationService.getProfile(player);
        var options = options(player.registryAccess());
        String reason = rejection(options, profile, request);
        if (reason != null) return reason;
        var choice = request.selection();
        var target = options.get(choice.slot());
        if (!profile.awakened()) {
            var result = SpiritualRootAwakeningService.awaken(player, awakened -> edit(awakened, target, choice));
            return result.success() ? "已觉醒灵根并应用修改。" : "觉醒失败，境界未改动。";
        }
        var replacement = edit(profile, target, choice);
        if (replacement.equals(profile)) return "已经是所选境界和突破类型。";
        return CultivationService.replaceProfile(player, replacement).success() ? "已应用修改。" : "未能更新修炼档案。";
    }

    static CultivationProfile edit(CultivationProfile profile, Option target, Choice choice) {
        var stage = target.stage();
        if (!target.realm().equals(profile.realmId()) || !stage.id().equals(profile.stageId())) {
            profile = profile.withRealmAndStage(target.realm(), stage.id())
                    .withCultivationProgress(target.progressAfter(profile)).withStability(target.stabilityAfter(profile));
        }
        // 降境保留高阶突破记录。只改已有品级时，不补发护境，也不清掉重凝进度。
        if (choice.foundation() > 0) profile = profile.withFoundationQuality(choice.foundation());
        if (choice.golden() > 0) profile = profile.withGoldenCoreQuality(choice.golden());
        if (choice.nascent() == 0) return profile;
        var memory = profile.memory();
        boolean firstSpirit = choice.spirit() > 0 && memory.spiritQuality() == 0;
        if (memory.nascentQuality() == 0 || firstSpirit) {
            memory = memory.form(choice.nascent());
        } else if (memory.nascentQuality() != choice.nascent()) {
            memory = new CultivationMemory(memory.highest(), choice.nascent(), memory.intact(),
                    memory.reformation(), memory.spiritQuality(), memory.seedLost());
        }
        if (firstSpirit) {
            memory = choice.spirit() == SpiritTrial.Route.HIGH.quality() ? memory.disperseSeed() : memory.shatter();
        }
        if (choice.spirit() > 0) memory = memory.spirit(choice.spirit());
        return profile.withMemory(memory);
    }
}
