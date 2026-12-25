package com.example.yuanxian.mixin;

import com.example.yuanxian.client.cultivation.panel.TechniquePreview;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 节点和下方的可点名称都是独立的悬停目标；直接取它们绑定的数据，不匹配本地化文字。 */
@Pseudo
@Mixin(targets = {"dev.ftb.mods.ftbquests.client.gui.quests.QuestButton",
        "dev.ftb.mods.ftbquests.client.gui.quests.ChapterImageButton"}, remap = false)
abstract class FtbQuestTooltipMixin {
    @Unique private FtbQuestIconAccess yuanxian$entry;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void yuanxian$rememberEntry(@Coerce Object panel, @Coerce Object entry, CallbackInfo ci) {
        if (entry instanceof FtbQuestIconAccess icon) yuanxian$entry = icon;
    }

    @Inject(method = "addMouseOverText", at = @At("HEAD"))
    private void yuanxian$hoverEntry(CallbackInfo ci) {
        if (yuanxian$entry != null)
            TechniquePreview.quest(yuanxian$entry.yuanxian$questIcon(), yuanxian$entry.yuanxian$questTags());
    }
}
