package com.example.yuanxian.story.craft;

import static com.example.yuanxian.story.craft.FirstCraft.*;
import static org.junit.jupiter.api.Assertions.*;

import com.example.yuanxian.forging.Workpiece;
import com.example.yuanxian.forging.WorkshopRules;
import com.example.yuanxian.story.net.FirstCraftIntentPayload;
import com.example.yuanxian.story.net.FirstCraftViewPayload;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.Test;

class FirstCraftTest {
    @Test void trackingIsExclusiveAndIndependentOfActualCompletion() {
        var initial = FirstCraftProgress.EMPTY;
        assertNull(initial.tracked());
        var switched = initial.track(PICKAXE).track(PILL).stop(PICKAXE);
        assertSame(PILL, switched.tracked());
        assertEquals(initial, switched.stop(PILL));
        var other = switched.finish(TALISMAN);
        assertSame(PILL, other.tracked());
        assertTrue(other.done(TALISMAN));
        assertFalse(other.done(PILL));
        var finished = other.finish(PILL);
        assertNull(finished.tracked());
        assertSame(finished, finished.track(PILL));
        assertSame(finished, finished.finish(PILL));
    }

    @Test void onlyTheFirstClaimForEachCompletedTaskChangesTheSavedRecord() {
        var state = FirstCraftProgress.EMPTY;
        for (var task : FirstCraft.values()) {
            assertSame(state, state.claim(task));
            var pending = state.finish(task);
            assertFalse(pending.paid(task));
            state = pending.claim(task);
            assertTrue(state.paid(task));
            assertSame(state, state.claim(task));
            assertFalse(task.rewards().isEmpty());
            var tag = FirstCraftProgress.CODEC.encodeStart(JsonOps.INSTANCE, state).getOrThrow();
            state = FirstCraftProgress.CODEC.parse(JsonOps.INSTANCE, tag).getOrThrow();
            assertSame(state, state.claim(task));
        }
        assertEquals(state.completed(), state.claimed());
        assertThrows(IllegalArgumentException.class, () -> new FirstCraftProgress(null, 0, 1));
    }

    @Test void aShapedButUnfinishedPickaxeStillNeedsHammering() {
        var rules = WorkshopRules.get();
        int shape = rules.shapeAt(PICKAXE.id);
        int full = rules.formingPoints(PICKAXE.id);
        var shaped = new Workpiece(PICKAXE.id, 0, 0, 0).work(shape, rules);
        assertEquals(1, shaped.stage());
        assertTrue(CraftGuidance.needsStrikes(shaped));
        assertFalse(CraftGuidance.needsStrikes(shaped.work(full - shape, rules)));
    }

    @Test void intentionsAreBoundedAndTheOwnerViewRoundTrips() {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
        try {
            for (var action : FirstCraftIntentPayload.Action.values()) {
                var intent = new FirstCraftIntentPayload(TALISMAN, action);
                FirstCraftIntentPayload.STREAM_CODEC.encode(buffer, intent);
                assertEquals(intent, FirstCraftIntentPayload.STREAM_CODEC.decode(buffer));
            }
            var state = FirstCraftProgress.EMPTY.finish(PICKAXE).claim(PICKAXE).track(TALISMAN);
            var cue = new CraftHint(CraftHint.Step.RESUME, new BlockPos(-42, 70, 123));
            var view = new FirstCraftViewPayload(state, cue, true);
            FirstCraftViewPayload.STREAM_CODEC.encode(buffer, view);
            assertEquals(view, FirstCraftViewPayload.STREAM_CODEC.decode(buffer));
            assertEquals(0, buffer.readableBytes());
            buffer.writeVarInt(FirstCraft.values().length);
            assertThrows(DecoderException.class, () -> FirstCraftIntentPayload.STREAM_CODEC.decode(buffer));
            buffer.writeVarInt(0);
            buffer.writeVarInt(-1);
            assertThrows(DecoderException.class, () -> FirstCraftIntentPayload.STREAM_CODEC.decode(buffer));
        } finally {
            buffer.release();
        }
    }
}
