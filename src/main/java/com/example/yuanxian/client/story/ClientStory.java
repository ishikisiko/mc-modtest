package com.example.yuanxian.client.story;

import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.story.net.FirstCraftViewPayload;
import com.example.yuanxian.story.net.StoryDialoguePayload;
import com.example.yuanxian.story.net.StorySnapshotPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Client presentation only. Never calculates an objective, evidence, reward, or next story stage. */
public final class ClientStory {
    private static final Logger LOGGER = LoggerFactory.getLogger(ClientStory.class);
    private static ClientLevel level;
    private static StorySnapshotPayload snapshot;
    private static LocalPlayer snapshotPlayer;
    private static StoryLayout.TrackerMode mode = StoryLayout.TrackerMode.COMPACT;
    private ClientStory() { }
    static void install() {
        FirstCraftViewPayload.installReceiver(view -> {
            if (currentWorld()) ClientFirstCrafts.receive(view);
        });
        StorySnapshotPayload.installReceiver(ClientStory::receiveSnapshot);
        StoryDialoguePayload.installReceiver(ClientStory::receiveDialogue);
    }
    public static StorySnapshotPayload snapshot() {
        var mc = Minecraft.getInstance();
        return level == mc.level && snapshotPlayer == mc.player ? snapshot : null;
    }
    static StoryLayout.TrackerMode mode() { return mode; }

    /** Bind before receiving as well as ticking, so a first snapshot after dimension travel survives. */
    private static boolean currentWorld() {
        var mc = Minecraft.getInstance();
        if (mc.level != level) { clear(); level = mc.level; }
        return mc.level != null && mc.player != null;
    }
    public static void clear() {
        snapshot = null;
        snapshotPlayer = null;
        level = null;
        StoryMarker.clear();
        ClientFirstCrafts.clear();
        var mc = Minecraft.getInstance();
        if (mc.screen instanceof FirstCraftScreen) mc.setScreen(null);
        else if (mc.screen instanceof StoryDialogueScreen dialogue) dialogue.dismiss();
        else if (mc.screen instanceof com.example.yuanxian.client.cultivation.CultivationProfileScreen panel && panel.journeyOpen()) mc.setScreen(null);
    }
    static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
        mode = StoryLayout.TrackerMode.COMPACT;
    }
    private static void receiveSnapshot(StorySnapshotPayload next) {
        if (!currentWorld()) { clear(); return; }
        if (snapshot != null && snapshotPlayer == Minecraft.getInstance().player
                && next.revision() < snapshot.revision()) return;
        snapshot = next;
        snapshotPlayer = Minecraft.getInstance().player;
        LOGGER.info("QIANZHEN_STORY_VIEW revision={} available={} accepted={} completed={} chapter={} title={} objective={} targetPersonId={} targetLabel={} dimension={} target={}",
                next.revision(), next.available(), next.accepted(), next.completed(), next.chapter(), next.title(), next.objective(),
                next.targetPersonId(), next.targetLabel(), next.dimension(), next.target());
        var mc = Minecraft.getInstance();
        if (!next.available() && mc.screen instanceof StoryDialogueScreen dialogue) dialogue.dismiss();
    }
    private static NpcEntity avatar(int entityId) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !mc.player.isAlive() || mc.player.isSpectator()) return null;
        var entity = mc.level.getEntity(entityId);
        if (!(entity instanceof NpcEntity npc) || !npc.isAlive() || npc.isRemoved() || !npc.isLedgerAvatar()
                || npc.distanceToSqr(mc.player) > 100) return null;
        return npc;
    }
    static boolean valid(StoryDialogueScreen open) {
        var npc = avatar(open.entityId());
        return npc != null && npc.getUUID().equals(open.avatar()) && npc.ledgerPersonId() == open.personId();
    }
    private static void receiveDialogue(StoryDialoguePayload page) {
        if (!currentWorld()) { clear(); return; }
        var npc = avatar(page.entityId());
        if (npc == null) {
            LOGGER.warn("QIANZHEN_DIALOGUE rejected stale/invalid entity={}", page.entityId());
            return;
        }
        var mc = Minecraft.getInstance();
        if (mc.screen instanceof StoryDialogueScreen open) {
            if (!valid(open)) {
                open.dismiss();
                mc.setScreen(new StoryDialogueScreen(page, npc.getUUID(), npc.ledgerPersonId()));
            } else if (open.entityId() == page.entityId() && open.avatar().equals(npc.getUUID())) open.update(page);
            else mc.setScreen(new StoryDialogueScreen(page, npc.getUUID(), npc.ledgerPersonId()));
        } else if (mc.screen == null) {
            mc.setScreen(new StoryDialogueScreen(page, npc.getUUID(), npc.ledgerPersonId()));
        }
    }
    static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (!currentWorld()) { if (snapshot != null) clear(); return; }
        // A rescued actor can be withdrawn while the player's next objective remains valid.
        // Body/session invalidation must not erase the freshly received chapter snapshot.
        if (mc.screen instanceof StoryDialogueScreen open && !valid(open)) open.dismiss();
        while (StoryClient.TRACKER.consumeClick()) {
            if (mc.screen == null) {
                if (ClientFirstCrafts.toggleHud()) continue;
                mode = mode.next();
                LOGGER.info("QIANZHEN_STORY_TRACKER mode={}", mode);
            }
        }
        while (StoryClient.JOURNAL.consumeClick()) {
            if (mc.screen == null && mc.player.isAlive()) ClientFirstCrafts.journal();
        }
    }
}
