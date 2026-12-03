package com.example.yuanxian.resources;

import java.io.IOException;
import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.zip.CRC32;
import com.jcraft.jzlib.JZlib;
import java.util.zip.Deflater;

/** 根据当前切片的调色板、共享横排及方块实体原文恢复结构管理器读取的 NBT。 */
final class CapitalTileRows {
    private static final byte[] POS = {9, 0, 3, 'p', 'o', 's', 3, 0, 0, 0, 3};
    private static final byte[] STATE = {3, 0, 5, 's', 't', 'a', 't', 'e'};
    private static final int ROW_BYTES = 16 * Short.BYTES;

    private CapitalTileRows() {}

    static byte[] restore(byte[] shapes, byte[] record, int expectedSize, int maxNbt, String expectedSha) throws IOException {
        if (record.length == 0 || shapes.length % ROW_BYTES != 0) throw invalid();
        if (record[0] == 'L') {
            if (record.length - 1 != expectedSize) throw invalid();
            return Arrays.copyOfRange(record, 1, record.length);
        }
        if (record[0] != 'R' || record.length < 15 || expectedSize < 18) throw invalid();
        var in = ByteBuffer.wrap(record);
        in.position(11); // 标记和拥有者的 10 字节 gzip 头。
        int size = in.getInt();
        if (size < 0 || size > maxNbt) throw invalid();
        try {
            var raw = ByteBuffer.allocate(size);
            writeBlocks(ByteBuffer.wrap(shapes), in, raw);
            if (raw.hasRemaining() || in.hasRemaining()) throw invalid();
            return gzip(record, raw.array(), expectedSize, expectedSha);
        } catch (BufferUnderflowException | BufferOverflowException ex) {
            throw new IOException("省城切片 NBT 字段截断或长度越界", ex);
        }
    }

    private static void writeBlocks(ByteBuffer shapes, ByteBuffer in, ByteBuffer raw) throws IOException {
        var prefix = frame(in);
        var suffix = frame(in);
        var rows = frame(in);
        if (prefix.remaining() < 4 || rows.remaining() % 4 != 0) throw invalid();
        int count = prefix.getInt(prefix.limit() - 4);
        int extras = in.getInt();
        if (count < 0 || count > raw.capacity() / 36 || extras < 0 || extras > count) throw invalid();
        int ordinal = 0;
        int next = extras == 0 ? -1 : in.getInt();
        raw.put(prefix);
        while (rows.hasRemaining()) {
            int place = Short.toUnsignedInt(rows.getShort());
            int strip = Short.toUnsignedInt(rows.getShort()) * ROW_BYTES;
            if (strip + ROW_BYTES > shapes.limit()) throw invalid();
            for (int x = 0; x < 16; x++) {
                int state = Short.toUnsignedInt(shapes.getShort(strip + 2 * x));
                if (state == 0) continue;
                raw.put(POS).putInt(x).putInt(place >>> 4).putInt(place & 15);
                raw.put(STATE).putInt(state - 1);
                if (ordinal == next) {
                    raw.put(frame(in));
                    next = --extras == 0 ? -1 : in.getInt();
                    if (extras != 0 && (next <= ordinal || next >= count)) throw invalid();
                }
                raw.put((byte) 0);
                ordinal++;
            }
        }
        if (ordinal != count || extras != 0) throw invalid();
        raw.put(suffix);
    }

    private static ByteBuffer frame(ByteBuffer source) throws IOException {
        int n = source.getInt();
        if (n < 0 || n > source.remaining()) throw invalid();
        ByteBuffer value = source.slice(source.position(), n);
        source.position(source.position() + n);
        return value;
    }

    private static byte[] gzip(byte[] record, byte[] raw, int expected, String expectedSha) throws IOException {
        byte[] result = new byte[expected];
        System.arraycopy(record, 1, result, 0, 10);
        var crc = new CRC32();
        crc.update(raw);
        int length;
        var nativeCodec = new Deflater(Deflater.BEST_COMPRESSION, true);
        try {
            nativeCodec.setInput(raw);
            nativeCodec.finish();
            length = nativeCodec.deflate(result, 10, expected - 10);
            if (!nativeCodec.finished()) length = -1;
        } finally {
            nativeCodec.end();
        }
        if (length == expected - 18) {
            writeTrailer(result, crc.getValue(), raw.length);
            if (PackedResourceStore.sha(result).equals(expectedSha)) return result;
        }
        // 不同 JDK 的系统 zlib 可以生成不同的合法位流。构建已用同版本纯 Java 实现逐个核对这些切片。
        var reference = new com.jcraft.jzlib.Deflater(9, true);
        try {
            reference.setInput(raw);
            reference.setOutput(result, 10, expected - 10);
            if (reference.deflate(JZlib.Z_FINISH) != JZlib.Z_STREAM_END || reference.next_out_index != expected - 8)
                throw invalid();
        } finally {
            reference.end();
        }
        writeTrailer(result, crc.getValue(), raw.length);
        return result; // PackedResourceStore.open 核对最终文件长度与 SHA。
    }

    private static void writeTrailer(byte[] result, long crc, int size) {
        ByteBuffer.wrap(result).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(result.length - 8, (int) crc).putInt(result.length - 4, size);
    }

    private static IOException invalid() { return new IOException("省城结构横排、附加标签或长度无效"); }
}
