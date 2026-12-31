package com.example.yuanxian.client.entity.beast;

import java.util.Arrays;
import net.minecraft.world.phys.Vec3;

/** 毛束之间的局部遮蔽。光空间深度只覆盖当前模型，不取世界帧缓冲，兼容软件渲染与常规着色器。 */
final class FoxShadow {
    private static final int SIZE = 320;
    private final float[] depth = new float[SIZE * SIZE];
    private final float[] projected;

    FoxShadow(int vertices) {
        projected = new float[3 * vertices];
    }

    void project(float[] positions, int[] indices, Vec3 direction, float size, float[] visibility) {
        var xAxis = new Vec3(direction.z, 0, -direction.x).normalize();
        var yAxis = direction.cross(xAxis);
        float scale = SIZE / (10.8F * size);
        for (int i = 0; i < positions.length; i += 3) {
            float x = positions[i], y = positions[i + 1] - 2 * size, z = positions[i + 2];
            projected[i] = (float) ((x * xAxis.x + z * xAxis.z) * scale + SIZE * .5);
            projected[i + 1] = (float) ((x * yAxis.x + y * yAxis.y + z * yAxis.z) * scale + SIZE * .5);
            projected[i + 2] = (float) (x * direction.x + y * direction.y + z * direction.z);
        }
        Arrays.fill(depth, Float.NEGATIVE_INFINITY);
        for (int i = 0; i < indices.length; i += 3)
            raster(indices[i] * 3, indices[i + 1] * 3, indices[i + 2] * 3);
        for (int i = 0, k = 0; i < projected.length; i += 3, k++) {
            int x = (int) projected[i], y = (int) projected[i + 1];
            if (x < 1 || y < 1 || x >= SIZE - 1 || y >= SIZE - 1) {
                visibility[k] = 1;
                continue;
            }
            int counter = 0;
            float z = projected[i + 2] + .054F * size;
            for (int row = y - 1; row <= y + 1; row++) {
                int start = row * SIZE + x;
                for (int cell = start - 1; cell <= start + 1; cell++) if (depth[cell] < z) counter++;
            }
            visibility[k] = counter / 9F;
        }
    }

    private void raster(int i, int j, int k) {
        float x = projected[i], y = projected[i + 1], z = projected[i + 2];
        float bx = projected[j] - x, by = projected[j + 1] - y, bz = projected[j + 2] - z;
        float cx = projected[k] - x, cy = projected[k + 1] - y, cz = projected[k + 2] - z;
        float det = bx * cy - by * cx;
        if (Math.abs(det) < .00001F) return;
        int left = Math.max(0, (int) Math.ceil(x + Math.min(0, Math.min(bx, cx)) - .5));
        int right = Math.min(SIZE - 1, (int) Math.floor(x + Math.max(0, Math.max(bx, cx)) - .5));
        if (left > right) return;
        int top = Math.max(0, (int) Math.ceil(y + Math.min(0, Math.min(by, cy)) - .5));
        int bottom = Math.min(SIZE - 1, (int) Math.floor(y + Math.max(0, Math.max(by, cy)) - .5));
        float du = cy / det, dv = -by / det;
        for (int row = top; row <= bottom; row++) {
            float u = (left + .5F - x) * du - (row + .5F - y) * cx / det;
            float v = (left + .5F - x) * dv + (row + .5F - y) * bx / det;
            int end = row * SIZE + right;
            for (int p = row * SIZE + left; p <= end; p++, u += du, v += dv) {
                if (u < 0 || v < 0 || u + v > 1) continue;
                depth[p] = Math.max(depth[p], z + u * bz + v * cz);
            }
        }
    }
}
