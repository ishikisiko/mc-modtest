package com.example.yuanxian.sim.runtime.commerce;

import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;

/** 只为把背包内容同步到客户端，不在界面上画出，也不响应鼠标。 */
public final class HiddenSlot extends Slot {
    public HiddenSlot(Container inventory, int index) { super(inventory, index, 0, 0); }
    @Override public boolean isActive() { return false; }
}
