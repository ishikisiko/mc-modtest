package com.example.yuanxian.resources;

import java.io.IOException;
import java.nio.ByteBuffer;

/** 装备模型按行种类引用公共分量，按拥有者的顺序组装原始 OBJ。 */
final class SharedObj {
    private static final int TEXT_STREAMS = 8; // v, vt, vn, f, usemtl, mtllib, 注释和其他原文
    private static final int REFERENCE_BYTES = Integer.BYTES + Short.BYTES;
    private static final int RUN_BYTES = 1 + Integer.BYTES;

    @FunctionalInterface
    interface Parts {
        byte[] read(int group, int index) throws IOException;
    }

    private SharedObj() {}

    static byte[] restore(byte[] recipe, int expectedSize, Parts parts) throws IOException {
        if (recipe.length != (TEXT_STREAMS + 1) * REFERENCE_BYTES) throw invalid();
        var refs = ByteBuffer.wrap(recipe);
        byte[][] text = new byte[TEXT_STREAMS][];
        long size = 0;
        for (int slot = 0; slot < text.length; slot++) {
            text[slot] = parts.read(refs.getInt(), Short.toUnsignedInt(refs.getShort()));
            size += text[slot].length;
        }
        if (size != expectedSize) throw invalid();
        var order = ByteBuffer.wrap(parts.read(refs.getInt(), Short.toUnsignedInt(refs.getShort())));
        if (order.remaining() % RUN_BYTES != 0) throw invalid();

        int[] cursors = new int[TEXT_STREAMS];
        byte[] result = new byte[expectedSize];
        int written = 0;
        while (order.hasRemaining()) {
            int slot = Byte.toUnsignedInt(order.get());
            int lines = order.getInt();
            if (slot >= text.length || lines <= 0) throw invalid();
            byte[] value = text[slot];
            int start = cursors[slot], end = start;
            if (lines > value.length - start) throw invalid();
            for (int i = 0; i < lines; i++) {
                if (end == value.length) throw invalid();
                while (end < value.length && value[end++] != '\n') { /* 原文可用 CRLF 或无尾换行 */ }
            }
            System.arraycopy(value, start, result, written, end - start);
            written += end - start;
            cursors[slot] = end;
        }
        if (written != expectedSize) throw invalid();
        return result;
    }

    private static IOException invalid() { return new IOException("OBJ 分量或行顺序无效"); }
}
