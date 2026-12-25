package com.example.yuanxian.mixin;

import com.example.yuanxian.client.cultivation.panel.TechniquePreview;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 打开单条任务后，标题和左侧图标是直接绘制的，没有物品提示事件。 */
@Pseudo
@Mixin(targets = "dev.ftb.mods.ftbquests.client.gui.quests.ViewQuestPanel", remap = false)
abstract class FtbQuestTitleMixin {
    @Unique private FtbQuestIconAccess yuanxian$viewed;

    @Inject(method = "setViewedQuest", at = @At("RETURN"))
    private void yuanxian$updateTitle(@Coerce Object quest, CallbackInfo ci) {
        yuanxian$viewed = quest instanceof FtbQuestIconAccess icon ? icon : null;
    }

    @Inject(method = "draw", at = @At("TAIL"))
    private void yuanxian$hoverTitle(GuiGraphics graphics, @Coerce Object theme, int x, int y, int width, int height,
                                    CallbackInfo ci) {
        if (yuanxian$viewed == null) return;
        var mc = Minecraft.getInstance();
        var window = mc.getWindow();
        double mx = mc.mouseHandler.xpos() * graphics.guiWidth() / window.getScreenWidth();
        double my = mc.mouseHandler.ypos() * graphics.guiHeight() / window.getScreenHeight();
        if (mx >= x + 3 && mx < x + width - 32 && my >= y + 2 && my < y + 17)
            TechniquePreview.quest(yuanxian$viewed.yuanxian$questIcon(), yuanxian$viewed.yuanxian$questTags());
    }
}
