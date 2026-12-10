package com.example.yuanxian.client.landmark;

import com.example.yuanxian.resources.BuiltinResources;
import com.example.yuanxian.worldplan.landmark.LandmarkSurfaceBlock;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.zip.GZIPInputStream;
import net.minecraft.core.Direction;

final class LandmarkMesh {
    private static final Direction[] DIRECTIONS = {
            Direction.WEST, Direction.EAST, Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH
    };
    static final List<Art> LANDMARKS = read();

    record Vertex(float x, float y, float z, float u, float v) {}
    record Face(Direction direction, List<Vertex> vertices) {}
    record Part(int x, int y, int z, int glowLayers, List<Face> faces) {}
    record Art(String id, int minX, int maxX, int maxY, List<Part> parts, List<Part> glowing) {}

    private static List<Art> read() {
        String path = "assets/yuanxian/capital_landmark/mesh.bin.gz";
        try (var stream = Objects.requireNonNull(BuiltinResources.open(path), path);
             var input = new DataInputStream(new GZIPInputStream(stream))) {
            if (input.readInt() != 0x594c4d31 || input.readUnsignedByte() != 2) {
                throw new IOException("省城地标模型格式无效");
            }
            List<Art> arts = new ArrayList<>();
            int parts = 0;
            for (String id : List.of("donghuang", "lingyue")) {
                int minX = input.readByte(), minY = input.readByte();
                int maxX = input.readByte(), maxY = input.readByte();
                int count = input.readUnsignedShort();
                if (minX >= maxX || minY >= maxY || count < 1 || count + parts > LandmarkSurfaceBlock.partCount()) {
                    throw new IOException("省城地标模型范围无效");
                }
                List<Part> entries = new ArrayList<>(count);
                List<Part> glowing = new ArrayList<>();
                for (int i = 0; i < count; i++) {
                    int x = input.readByte(), y = input.readByte(), z = input.readByte();
                    int faces = input.readUnsignedByte(), layers = input.readUnsignedByte();
                    if (x < minX || x >= maxX || y < minY || y >= maxY) {
                        throw new IOException("省城地标构件越界");
                    }
                    List<Face> quads = new ArrayList<>(faces);
                    for (int j = 0; j < faces; j++) {
                        int direction = input.readUnsignedByte(), plane = input.readUnsignedByte();
                        int a = input.readUnsignedByte(), b = input.readUnsignedByte();
                        int c = input.readUnsignedByte(), d = input.readUnsignedByte();
                        if (direction >= 6 || plane > 4 || a >= b || c >= d || b > 4 || d > 4) {
                            throw new IOException("省城地标模型切面无效");
                        }
                        quads.add(quad(direction,plane,a,b,c,d,x,y,minX,minY,maxX,maxY));
                    }
                    Part part = new Part(x,y,z,layers,List.copyOf(quads));
                    entries.add(part);
                    if (layers != 0 && !quads.isEmpty()) glowing.add(part);
                }
                parts += count;
                arts.add(new Art(id,minX,maxX,maxY,List.copyOf(entries),List.copyOf(glowing)));
            }
            if (parts != LandmarkSurfaceBlock.partCount() || input.read() != -1) {
                throw new IOException("省城地标模型与碰撞索引不一致");
            }
            return List.copyOf(arts);
        } catch (IOException error) {
            throw new UncheckedIOException("无法读取省城地标模型", error);
        }
    }

    private static Face quad(int direction, int plane, int a, int b, int c, int d,
                             int x, int y, int minX, int minY, int maxX, int maxY) {
        int axis = direction / 2;
        boolean forward = ((direction & 1) == 1) != (axis == 1);
        List<Vertex> vertices = new ArrayList<>(4);
        for (int i = 0; i < 4; i++) {
            int j = forward ? i : (4-i)%4;
            float first = (j == 0 || j == 3 ? a : b)*.25f;
            float second = (j < 2 ? c : d)*.25f;
            float fixed = plane*.25f;
            float px = axis == 0 ? fixed : first;
            float py = axis == 0 ? first : axis == 1 ? fixed : second;
            float pz = axis == 2 ? fixed : second;
            vertices.add(new Vertex(px,py,pz,(x+px-minX)/(maxX-minX),(y+py-minY)/(maxY-minY)));
        }
        return new Face(DIRECTIONS[direction],List.copyOf(vertices));
    }

    private LandmarkMesh() {}
}
