package com.example.yuanxian.arrayterminal;

import com.example.yuanxian.qiankun.QiankunCoreEntity;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

final class QiankunTerminalMark {
    private static final String KEY = "yuanxian_qiankun_mark";

    private QiankunTerminalMark() { }

    static void write(ItemStack terminal, ServerLevel level, QiankunCoreEntity core) {
        var mark = new CompoundTag();
        mark.putString("dimension", level.dimension().location().toString());
        mark.putLong("root", core.getBlockPos().asLong());
        mark.putUUID("id", core.identity());
        CustomData.update(DataComponents.CUSTOM_DATA, terminal, data -> data.put(KEY, mark));
    }

    static boolean matches(ItemStack terminal, ServerLevel level, QiankunCoreEntity core) {
        var mark = data(terminal);
        return mark.hasUUID("id") && mark.getUUID("id").equals(core.identity())
                && mark.getString("dimension").equals(level.dimension().location().toString())
                && mark.getLong("root") == core.getBlockPos().asLong();
    }

    static CompoundTag data(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound(KEY);
    }
}
