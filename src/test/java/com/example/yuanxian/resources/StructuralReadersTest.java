package com.example.yuanxian.resources;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StructuralReadersTest {
    @Test void objReferencesPreserveLineEndingsAndRejectIncompleteOrInvalidRuns() throws Exception {
        var recipe = ByteBuffer.allocate(54);
        byte[][] parts = new byte[9][];
        Arrays.setAll(parts, i -> new byte[0]);
        for (int slot = 0; slot < parts.length; slot++) recipe.putInt(1).putShort((short)slot);
        parts[0] = "v 0 1 2\r\n".getBytes(StandardCharsets.UTF_8);
        parts[7] = "future-token".getBytes(StandardCharsets.UTF_8);
        parts[8] = ByteBuffer.allocate(10).put((byte)0).putInt(1).put((byte)7).putInt(1).array();
        byte[] expected = "v 0 1 2\r\nfuture-token".getBytes(StandardCharsets.UTF_8);
        SharedObj.Parts lookup = (group, index) -> parts[index];
        assertArrayEquals(expected, SharedObj.restore(recipe.array(), expected.length, lookup));
        parts[8][0] = 8;
        assertThrows(IOException.class, () -> SharedObj.restore(recipe.array(), expected.length, lookup));
        parts[8][0] = 0;
        parts[8][4] = 2;
        assertThrows(IOException.class, () -> SharedObj.restore(recipe.array(), expected.length, lookup));
    }

    @Test void literalCityRecordPreservesOpaqueDataAndBoundsAreCheckedBeforeAllocation() throws Exception {
        byte[] value = {1, 2, 3};
        assertArrayEquals(value, CapitalTileRows.restore(new byte[0], new byte[]{'L',1,2,3}, 3, 256, ""));
        assertThrows(IOException.class, () -> CapitalTileRows.restore(new byte[1], new byte[]{'L',1}, 1, 256, ""));
        var oversized = ByteBuffer.allocate(15);
        oversized.put((byte)'R').position(11);
        oversized.putInt(Integer.MAX_VALUE);
        assertThrows(IOException.class, () -> CapitalTileRows.restore(new byte[32], oversized.array(), 20, 256, ""));
    }
}
