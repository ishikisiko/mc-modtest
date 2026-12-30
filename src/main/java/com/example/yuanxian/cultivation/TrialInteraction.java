package com.example.yuanxian.cultivation;

import net.minecraft.world.entity.player.Player;

/** 客户端只接管空手对空操作，服务器按实际持物和角色状态复查。 */
public final class TrialInteraction {
    private TrialInteraction() {}

    public static boolean available(Player player) {
        return player.isAlive() && !player.isSpectator() && !player.isPassenger()
                && !player.isSleeping() && !player.isUsingItem() && player.containerMenu == player.inventoryMenu
                && player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty();
    }
}
