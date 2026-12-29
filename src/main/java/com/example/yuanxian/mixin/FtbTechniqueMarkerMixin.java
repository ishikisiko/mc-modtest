package com.example.yuanxian.mixin;

import com.example.yuanxian.client.cultivation.ClientCultivationState;
import com.example.yuanxian.client.cultivation.panel.TechniquePreview;
import com.example.yuanxian.item.ModDataComponents;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

/** 空任务默认全部打勾。贴士不打勾，功法图鉴按本人已学显示，不改团队进度。 */
@Pseudo
@Mixin(targets = "dev.ftb.mods.ftbquests.client.gui.quests.QuestButton", remap = false)
abstract class FtbTechniqueMarkerMixin {
    @WrapOperation(method = "draw", at = {
            @At(value = "INVOKE", target = "Ldev/ftb/mods/ftbquests/quest/TeamData;isCompleted(Ldev/ftb/mods/ftbquests/quest/QuestObject;)Z"),
            @At(value = "INVOKE", target = "Ldev/ftb/mods/ftbquests/quest/TeamData;isStarted(Ldev/ftb/mods/ftbquests/quest/QuestObject;)Z")
    })
    private boolean yuanxian$learned(@Coerce Object team, @Coerce Object quest, Operation<Boolean> original) {
        if (quest instanceof FtbQuestIconAccess icon) {
            var tags = icon.yuanxian$questTags();
            if (tags.contains(FtbQuestIconAccess.YUANXIAN_TIP)) return false;
            if (tags.contains(TechniquePreview.ATLAS_TAG)) {
                var id = icon.yuanxian$questIcon().get(ModDataComponents.TECHNIQUE.get());
                return id != null && ClientCultivationState.latest().map(p -> p.learnedTechniques().containsKey(id)).orElse(false);
            }
        }
        return original.call(team, quest);
    }
}
