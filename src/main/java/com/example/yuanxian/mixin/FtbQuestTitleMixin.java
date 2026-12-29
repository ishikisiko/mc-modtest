package com.example.yuanxian.mixin;

import com.example.yuanxian.client.combat.TechniqueDemo;
import com.example.yuanxian.client.cultivation.panel.TechniquePreview;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 打开单条任务后，标题和左侧图标是直接绘制的，没有物品提示事件。 */
@Pseudo
@Mixin(targets = "dev.ftb.mods.ftbquests.client.gui.quests.ViewQuestPanel", remap = false)
abstract class FtbQuestTitleMixin {
    @Unique private static final int YUANXIAN_TIP_TOP = 14;
    @Unique private FtbQuestIconAccess yuanxian$viewed;
    @Unique private TechniqueDemo yuanxian$demo;
    @Unique private long yuanxian$started;
    @Unique private int yuanxian$top;
    @Unique private int yuanxian$height;

    @Shadow public abstract boolean canEdit();

    @Unique private boolean yuanxian$readingTip() {
        return yuanxian$viewed != null && yuanxian$viewed.yuanxian$questTags().contains(TechniquePreview.TIP_TAG)
                && !canEdit();
    }

    // 保留 FTB 原生正文、书页链接和滚动。仅在阅读贴士时省去空任务栏、奖励栏和分隔线。
    @WrapOperation(method = "addWidgets", at = @At(value = "INVOKE",
            target = "Ldev/ftb/mods/ftblibrary/ui/BlankPanel;add(Ldev/ftb/mods/ftblibrary/ui/Widget;)V"))
    private void yuanxian$tipContent(@Coerce Object parent, @Coerce Object widget, Operation<Void> original) {
        if (yuanxian$readingTip() && parent instanceof FtbBlankPanelAccess panel && "ContentPanel".equals(panel.yuanxian$panelId())
                && !(widget instanceof FtbBlankPanelAccess child && "TextPanel".equals(child.yuanxian$panelId()))) return;
        original.call(parent, widget);
    }

    // 四个面板依次为内容、任务、奖励和正文。正文上方只给两侧导航按钮留位置。
    @ModifyArg(method = "addWidgets", index = 1, at = @At(value = "INVOKE", ordinal = 3,
            target = "Ldev/ftb/mods/ftblibrary/ui/BlankPanel;setPosAndSize(IIII)Ldev/ftb/mods/ftblibrary/ui/Widget;"))
    private int yuanxian$tipTextY(int y) {
        return yuanxian$readingTip() ? YUANXIAN_TIP_TOP : y;
    }

    // 内容高度从首个子控件起算。移除网格后，需要把正文上方的空隙计回窗口，避免裁掉指南按钮。
    @ModifyExpressionValue(method = "addWidgets", at = @At(value = "INVOKE", ordinal = 3,
            target = "Ldev/ftb/mods/ftblibrary/ui/BlankPanel;getContentHeight()I"))
    private int yuanxian$tipHeight(int height) {
        return yuanxian$readingTip() ? height + YUANXIAN_TIP_TOP : height;
    }

    @Inject(method = "setViewedQuest", at = @At("HEAD"))
    private void yuanxian$updateTitle(@Coerce Object quest, CallbackInfo ci) {
        if (quest == yuanxian$viewed) return;
        yuanxian$viewed = quest instanceof FtbQuestIconAccess icon ? icon : null;
        yuanxian$demo = null;
        yuanxian$height = 0;
    }

    // 图鉴没有任务或奖励。FTB 取两个网格高度的较大值排版，在第一个网格为演示留出空间。
    @ModifyExpressionValue(method = "addWidgets", at = @At(value = "INVOKE", ordinal = 0,
            target = "Ldev/ftb/mods/ftblibrary/ui/BlankPanel;align(Ldev/ftb/mods/ftblibrary/ui/WidgetLayout;)I"))
    private int yuanxian$demoSpace(int original) {
        yuanxian$height = 0;
        if (yuanxian$viewed == null || !yuanxian$viewed.yuanxian$questTags().contains(TechniquePreview.ATLAS_TAG)
                || canEdit()) return original;
        if (yuanxian$demo == null) {
            yuanxian$demo = TechniquePreview.manualDemo(yuanxian$viewed.yuanxian$questIcon());
            yuanxian$started = Util.getMillis();
        }
        if (yuanxian$demo == null) return original;
        int grid = Math.max(52, original);
        yuanxian$height = grid + 21; // 网格上方的栏目标题和下方留白，止于正文分隔线。
        return grid;
    }

    @ModifyExpressionValue(method = "drawBackground", at = @At(value = "INVOKE",
            target = "Ldev/ftb/mods/ftblibrary/ui/BlankPanel;getY()I"))
    private int yuanxian$bodyTop(int top) {
        yuanxian$top = top + 1;
        return top;
    }

    @Inject(method = "draw", at = @At("TAIL"))
    private void yuanxian$hoverTitle(GuiGraphics graphics, @Coerce Object theme, int x, int y, int width, int height,
                                    CallbackInfo ci) {
        if (yuanxian$viewed == null) return;
        if (yuanxian$height > 0 && yuanxian$top >= y && yuanxian$top + yuanxian$height <= y + height) {
            graphics.pose().pushPose();
            try {
                graphics.pose().translate(0, 0, 80);
                // 保留两侧的章节导航按钮。
                yuanxian$demo.draw(graphics, x + 16, yuanxian$top, width - 32, yuanxian$height,
                        (Util.getMillis() - yuanxian$started) / 50.0);
            } finally {
                graphics.pose().popPose();
            }
        }
        var mc = Minecraft.getInstance();
        var window = mc.getWindow();
        double mx = mc.mouseHandler.xpos() * graphics.guiWidth() / window.getScreenWidth();
        double my = mc.mouseHandler.ypos() * graphics.guiHeight() / window.getScreenHeight();
        if (mx >= x + 3 && mx < x + width - 32 && my >= y + 2 && my < y + 17)
            TechniquePreview.questTitle(graphics, yuanxian$viewed.yuanxian$questIcon(), yuanxian$viewed.yuanxian$questTags(),
                    (int) mx, (int) my, x + width, yuanxian$height > 0);
    }
}
