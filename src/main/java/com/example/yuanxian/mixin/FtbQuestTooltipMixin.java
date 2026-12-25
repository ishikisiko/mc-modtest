package com.example.yuanxian.mixin;

import com.example.yuanxian.client.cultivation.panel.TechniquePreview;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** FTB 的节点只交给 GuiGraphics 一串文字。在它收集提示时保留原图标，避免从本地化标题猜功法。 */
@Pseudo
@Mixin(targets = "dev.ftb.mods.ftbquests.client.gui.quests.QuestScreen", remap = false)
abstract class FtbQuestTooltipMixin {
    @Inject(method = "addInfoTooltip", at = @At("HEAD"))
    private void yuanxian$rememberIcon(@Coerce Object lines, @Coerce Object quest, CallbackInfo ci) {
        if (quest instanceof FtbQuestIconAccess icon)
            TechniquePreview.quest(icon.yuanxian$questIcon(), icon.yuanxian$questTags());
    }
}
