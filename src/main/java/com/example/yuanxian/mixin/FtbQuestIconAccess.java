package com.example.yuanxian.mixin;

import java.util.List;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

@Pseudo
@Mixin(targets = "dev.ftb.mods.ftbquests.quest.QuestObjectBase", remap = false)
public interface FtbQuestIconAccess {
    String YUANXIAN_TIP = "yuanxian_tip";

    @Accessor("rawIcon") ItemStack yuanxian$questIcon();
    @Accessor("tags") List<String> yuanxian$questTags();
}
