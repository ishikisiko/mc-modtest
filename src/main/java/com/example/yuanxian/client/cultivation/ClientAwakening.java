package com.example.yuanxian.client.cultivation;

import com.example.yuanxian.client.hmenu.HMenuScreen;
import com.example.yuanxian.cultivation.network.AwakeningOpenPayload;
import net.minecraft.client.Minecraft;

/** No pending opener: an invalid lifecycle cannot reopen an old awakening screen later. */
public final class ClientAwakening {
    private static long latestToken;
    private ClientAwakening() { }
    static void open(AwakeningOpenPayload payload) {
        if (payload.sessionToken() <= latestToken || payload.sessionToken() <= 0) return;
        latestToken = payload.sessionToken();
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null || !minecraft.player.isAlive()
                || minecraft.getConnection() == null || !atStele(minecraft, payload.stelePos())
                || (payload.stelePos().isEmpty() && !(minecraft.screen instanceof HMenuScreen))) {
            ClientCultivationIntentSender.sendAwakeningClose(payload.sessionToken());
            return;
        }
        minecraft.setScreen(new AwakeningScreen(payload.stelePos(), payload.sessionToken()));
    }
    static boolean atStele(Minecraft minecraft, java.util.Optional<net.minecraft.core.BlockPos> stele) {
        if (stele.isEmpty()) return true;
        var pos = stele.get();
        return minecraft.player.canInteractWithBlock(pos, 0) && minecraft.level.hasChunkAt(pos)
                && minecraft.level.getBlockState(pos).is(com.example.yuanxian.block.ModBlocks.SPIRIT_TESTING_STELE.get());
    }
    static void clear() { latestToken = 0; }
}
