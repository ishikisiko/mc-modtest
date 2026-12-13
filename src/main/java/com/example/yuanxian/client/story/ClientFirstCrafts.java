package com.example.yuanxian.client.story;

import com.example.yuanxian.client.cultivation.CultivationProfileScreen;
import com.example.yuanxian.story.craft.CraftHint;
import com.example.yuanxian.story.craft.FirstCraft;
import com.example.yuanxian.story.craft.FirstCraftProgress;
import com.example.yuanxian.story.net.FirstCraftViewPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

/** One owning-player snapshot shared by the journal, world HUD and real workstation screens. */
public final class ClientFirstCrafts {
    private static LocalPlayer owner;
    private static FirstCraftProgress progress = FirstCraftProgress.EMPTY;
    private static CraftHint hint = CraftHint.NONE;
    private static boolean hidden;
    private static int fullUntil;

    private ClientFirstCrafts() { }

    static void clear() {
        owner = null;
        progress = FirstCraftProgress.EMPTY;
        hint = CraftHint.NONE;
        hidden = false;
        fullUntil = 0;
    }

    static void receive(FirstCraftViewPayload view) {
        var mc = Minecraft.getInstance();
        var before = progress();
        var previous = before.tracked();
        owner = mc.player;
        progress = view.progress();
        hint = view.hint();
        if (previous != progress.tracked()) hidden = false;
        if (previous != null && progress.done(previous)) {
            owner.displayClientMessage(Component.literal(previous.title + "已完成，按 ")
                    .append(StoryClient.JOURNAL.getTranslatedKeyMessage()).append(" 领取奖励"), true);
        }
        if (view.inventoryFull()) fullUntil = owner.tickCount + 60;
        else if (!before.equals(progress)) fullUntil = 0;
    }

    static boolean inventoryFull() { return owner != null && owner.tickCount < fullUntil; }

    static FirstCraftProgress progress() {
        return owner == Minecraft.getInstance().player ? progress : FirstCraftProgress.EMPTY;
    }

    public static boolean hasReward() {
        var current = progress();
        return current.completed() != current.claimed();
    }

    public static boolean tracking(FirstCraft task) {
        return !hidden && progress().tracked() == task && owner != null && owner.isAlive() && !owner.isSpectator();
    }

    public static CraftHint hint() {
        return hidden || progress().tracked() == null ? CraftHint.NONE : hint;
    }

    static boolean toggleHud() {
        if (progress().tracked() == null) return false;
        hidden = !hidden;
        return true;
    }

    static void journal() {
        if (progress().tracked() != null || hasReward()) FirstCraftScreen.open(null);
        else Minecraft.getInstance().setScreen(CultivationProfileScreen.journey());
    }
}
