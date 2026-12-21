package com.example.yuanxian.quickuse;

import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class QuickUseTest {
    @Test void ownerStateKeepsAnEmptySlotButNeverAStack() {
        var slots = QuickSlots.DEFAULT.mark(0, true).mark(8, true).select(7)
                .withGhost(8, ResourceLocation.parse("yuanxian:pill_ningshen_2"));
        var encoded = QuickSlots.CODEC.encodeStart(JsonOps.INSTANCE, slots).getOrThrow();
        assertEquals(slots, QuickSlots.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow());
        assertTrue(slots.reserved(8));
        assertFalse(slots.reserved(0));
        assertFalse(slots.mark(8, false).mark(8, true).reserved(8));
        assertTrue(slots.mark(8, false).marked(0));
        assertFalse(slots.marked(32));
        assertThrows(IllegalArgumentException.class, () -> slots.mark(9, true));
        assertThrows(IllegalArgumentException.class, () -> slots.select(8));
        var view = new QuickUseSnapshot(4, ResourceLocation.parse("minecraft:overworld"), slots,
                QuickUseSnapshot.WHEEL, 7, 10);
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
        try {
            QuickUseSnapshot.CODEC.encode(buf, view);
            assertEquals(view, QuickUseSnapshot.CODEC.decode(buf));
            assertEquals(0, buf.readableBytes());
        } finally {
            buf.release();
        }
    }

    @Test void onlyBoundedPositionsCrossTheWire() {
        for (var action : QuickUseIntent.Action.values()) {
            int limit = action == QuickUseIntent.Action.WHEEL ? 8 : 9;
            assertThrows(IllegalArgumentException.class, () -> new QuickUseIntent(action, -1));
            assertThrows(IllegalArgumentException.class, () -> new QuickUseIntent(action, limit));
            var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
            try {
                var intent = new QuickUseIntent(action, limit - 1);
                QuickUseIntent.CODEC.encode(buf, intent);
                assertEquals(2, buf.readableBytes());
                assertEquals(intent, QuickUseIntent.CODEC.decode(buf));
                buf.writeEnum(action);
                buf.writeByte(255);
                assertThrows(IllegalArgumentException.class, () -> QuickUseIntent.CODEC.decode(buf));
            } finally {
                buf.release();
            }
        }
    }
}
