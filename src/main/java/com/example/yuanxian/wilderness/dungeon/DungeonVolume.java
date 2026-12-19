package com.example.yuanxian.wilderness.dungeon;

import com.example.yuanxian.resources.BuiltinResources;
import com.mojang.brigadier.StringReader;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.zip.GZIPInputStream;

/** Column offsets into the immutable grid. Air between the first and last cell is authored air. */
final class DungeonVolume {
    private static final int LIMIT = 12 << 20;
    private final int x0, z0, width, depth;
    private final int[] offsets;
    private final byte[] bytes;
    private final List<String> palette;
    private final BlockState[][] rotated = new BlockState[4][];

    static DungeonVolume read(DungeonRules.Form form, int margin) {
        return decode(form, margin, form.id() + ".bin.gz", null);
    }

    DungeonVolume overlay(DungeonRules.Form form, int margin) {
        return decode(form, margin, form.id() + "_" + form.layout() + ".xor.gz", bytes);
    }

    private static DungeonVolume decode(DungeonRules.Form form, int margin, String name, byte[] base) {
        String file = DungeonRules.ROOT + name;
        try (var input = BuiltinResources.open(file)) {
            if (input == null) throw new IOException("缺少 " + file);
            try (var stream = new GZIPInputStream(input)) {
                byte[] raw = stream.readNBytes(LIMIT + 1);
                if (raw.length > LIMIT) throw new IOException("施工数据过大 " + file);
                if (base != null) {
                    if (raw.length != base.length) throw new IOException("古陵差量长度与基图不符");
                    // 原图保持不变；只在解压后的数组内还原包括显式空气在内的施工列。
                    for (int i = 0; i < raw.length; i++) raw[i] ^= base[i];
                }
                return new DungeonVolume(form, margin, raw);
            }
        } catch (IOException | NoSuchAlgorithmException e) {
            throw new IllegalStateException("古迹施工数据无法读取 " + file, e);
        }
    }

    private DungeonVolume(DungeonRules.Form form, int margin, byte[] bytes) throws IOException, NoSuchAlgorithmException {
        if (!HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)).equals(form.columnsSha256()))
            throw new IOException("施工数据摘要不符：" + form.id() + "/" + form.layout());
        this.bytes = bytes;
        palette = form.palette();
        x0 = form.origin().get(0) - margin;
        z0 = form.origin().get(1) - margin;
        width = form.size().get(0) + margin * 2;
        depth = form.size().get(2) + margin * 2;
        offsets = new int[width * depth];
        int pos = 0, count = 0;
        for (int i = 0; i < offsets.length; i++) {
            offsets[i] = pos;
            if (pos + 4 > bytes.length || start(pos) > end(pos) || end(pos) > form.size().get(1))
                throw new IOException("古迹列范围无效 " + i);
            int next = pos + 4 + 2 * (end(pos) - start(pos));
            if (next > bytes.length) throw new IOException("施工列截断");
            for (int offset = pos + 4; offset < next; offset += 2) {
                int index = state(offset);
                if (index >= palette.size()) throw new IOException("施工材质索引无效");
                if (index != 0) count++;
            }
            pos = next;
        }
        if (pos != bytes.length || count != form.blockCount()) throw new IOException("施工方块数量不符");
    }

    int offset(int x, int z) {
        if (x < x0 || x >= x0 + width || z < z0 || z >= z0 + depth) return -1;
        return offsets[(z - z0) * width + x - x0];
    }

    int ground(int offset) { return bytes[offset] & 255; }
    int weight(int offset) { return bytes[offset + 1] & 255; }
    int start(int offset) { return bytes[offset + 2] & 255; }
    int end(int offset) { return bytes[offset + 3] & 255; }
    int state(int offset) { return (bytes[offset] & 255) << 8 | (bytes[offset + 1] & 255); }

    // Registries are not available during generator codec construction. Resolve once on first decoration.
    synchronized BlockState[] states(RegistryAccess registries, Rotation rotation) {
        int turn = rotation.ordinal();
        if (rotated[turn] == null) {
            var blocks = registries.lookupOrThrow(Registries.BLOCK);
            var result = new BlockState[palette.size()];
            for (int i = 0; i < result.length; i++) {
                String key = palette.get(i);
                try {
                    result[i] = BlockStateParser.parseForBlock(blocks,new StringReader(key),false)
                            .blockState().rotate(rotation);
                } catch (Exception e) {
                    throw new IllegalArgumentException("无效的古迹方块 " + key, e);
                }
            }
            rotated[turn] = result;
        }
        return rotated[turn];
    }
}
