package com.example.yuanxian.manor;

import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;

/** 一个方块下有多款造型时，准星提示和物品栏按造型编号取同一个名字。 */
public interface ShapeNames {
    Component shapeName(BlockState state);
}
