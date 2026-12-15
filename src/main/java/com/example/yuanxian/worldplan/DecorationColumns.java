package com.example.yuanxian.worldplan;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.BitSet;
import java.util.zip.GZIPInputStream;

/** 施工器导出的装饰保留列，按本地 Z、X 排列。 */
public final class DecorationColumns {
    private final int width, depth;
    private final BitSet blocked;

    public DecorationColumns(int width, int depth, String encoded) {
        this.width = width;
        this.depth = depth;
        int length = Math.ceilDiv(Math.multiplyExact(width, depth), Byte.SIZE);
        try (var gzip = new GZIPInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(encoded)))) {
            byte[] data = gzip.readNBytes(length + 1);
            if (data.length != length) throw new IllegalArgumentException("施工保留列尺寸不符");
            blocked = BitSet.valueOf(data);
        } catch (IOException e) {
            throw new IllegalArgumentException("无法解码施工保留列", e);
        }
    }

    public boolean contains(int x, int z) {
        return x >= 0 && x < width && z >= 0 && z < depth && blocked.get(z * width + x);
    }
}
