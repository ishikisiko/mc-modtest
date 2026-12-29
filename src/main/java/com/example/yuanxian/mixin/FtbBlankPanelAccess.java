package com.example.yuanxian.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 按 FTB 的面板 ID 区分正文和任务网格，不依赖本地化标题。 */
@Pseudo
@Mixin(targets = "dev.ftb.mods.ftblibrary.ui.BlankPanel", remap = false)
public interface FtbBlankPanelAccess {
    @Accessor("id") String yuanxian$panelId();
}
