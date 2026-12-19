package com.example.yuanxian.client.landmark;

import com.example.yuanxian.resources.AppearanceResources;
import com.example.yuanxian.worldplan.landmark.LandmarkPattern;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;
import net.minecraft.core.Direction;

/** 客户端只常驻六字节的矩形描述，按正在编网的区块展开。 */
final class LandmarkMesh {
    private static final Direction[] NORMALS = {
            Direction.WEST, Direction.EAST, Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH
    };
    static final int FACE_BYTES = 6;
    static final LandmarkMesh INSTANCE = read();

    private final byte[] data;
    private final int width;
    private final int height;
    private final int[] offsets;
    private final List<List<LandmarkPattern.Cell>> glowing = new ArrayList<>();

    private static LandmarkMesh read() {
        String path = "assets/yuanxian/capital_landmark/mesh.bin.gz";
        try (var stream = new GZIPInputStream(AppearanceResources.open(path))) {
            int limit = 16 * 1024 * 1024;
            byte[] bytes = stream.readNBytes(limit + 1);
            if (bytes.length > limit || bytes.length < 76) throw new IOException("地标雕面长度异常");
            return new LandmarkMesh(bytes);
        } catch (IOException error) {
            throw new UncheckedIOException("无法读取地标雕面", error);
        }
    }

    private LandmarkMesh(byte[] bytes) throws IOException {
        data = bytes;
        var input = ByteBuffer.wrap(bytes);
        if (input.getInt() != 0x594c4d32) throw new IOException("地标雕面版本无效");
        width = Short.toUnsignedInt(input.getShort());
        height = Short.toUnsignedInt(input.getShort());
        int count = input.getInt();
        if (width == 0 || height == 0 || count != LandmarkPattern.count())
            throw new IOException("地标格表与雕面不符");
        offsets = new int[count];
        input.position(12 + 16 * 4);
        for (var pattern : LandmarkPattern.all()) {
            var lights = new ArrayList<LandmarkPattern.Cell>();
            for (var cell : pattern.cells()) {
                int index = cell.index();
                if (input.remaining() < 2) throw new IOException("缺少地标构件");
                int layers = input.get() & 255;
                int faces = input.get() & 255;
                if (layers != 0 && faces != 0) lights.add(cell);
                offsets[index] = input.position();
                if (faces * FACE_BYTES > input.remaining()) throw new IOException("缺少地标切面");
                for (int i = 0; i < faces; i++) {
                    int code = input.get() & 255;
                    int rect = input.get() & 255;
                    int u = Short.toUnsignedInt(input.getShort());
                    int v = Short.toUnsignedInt(input.getShort());
                    int du = ((rect >> 4) & 3) + 1;
                    int dv = (rect & 3) + 1;
                    if (code >= 30 || (rect >> 6) + du > 4 || (rect >> 2 & 3) + dv > 4
                            || u + du * 4 > width || v + dv * 4 > height)
                        throw new IOException("地标切面越界");
                }
            }
            glowing.add(List.copyOf(lights));
        }
        if (input.hasRemaining()) throw new IOException("地标雕面末尾有多余数据");
    }

    List<LandmarkPattern.Cell> glowing(int kind) {
        return glowing.get(kind);
    }

    int glow(int index) {
        return data[offsets[index] - 2] & 255;
    }

    int start(int index) {
        return offsets[index];
    }

    int end(int index) {
        return offsets[index] + (data[offsets[index] - 1] & 255) * FACE_BYTES;
    }

    private int pixel(int at) {
        return (data[at] & 255) << 8 | (data[at+1] & 255);
    }

    Face face(int at) {
        return new Face(data[at], data[at+1] & 255, pixel(at+2), pixel(at+4));
    }

    Face rough(int role, int direction) {
        int at = 12 + (role - 1) * 4;
        return new Face(direction * 5 + (direction & 1) * 4, 0x33, pixel(at), pixel(at+2));
    }

    record Vertex(float x, float y, float z, float u, float v) {}

    record Face(int code, int rect, int u, int v) {
        Direction direction() {
            return NORMALS[code / 5];
        }

        Vertex vertex(int corner) {
            int side = code / 5, axis = side / 2;
            boolean forward = ((side & 1) == 1) != (axis == 1);
            int j = forward ? corner : (4 - corner) % 4;
            int du = j == 1 || j == 2 ? (rect >> 4 & 3) + 1 : 0;
            int dv = j >= 2 ? (rect & 3) + 1 : 0;
            float fixed = code % 5 * .25f;
            float first = ((rect >> 6) + du) * .25f;
            float second = ((rect >> 2 & 3) + dv) * .25f;
            return new Vertex(axis == 0 ? fixed : first, axis == 0 ? first : axis == 1 ? fixed : second,
                    axis == 2 ? fixed : second, (u + 4f * du) / INSTANCE.width, (v + 4f * dv) / INSTANCE.height);
        }
    }
}
