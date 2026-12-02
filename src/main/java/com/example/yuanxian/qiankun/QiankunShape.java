package com.example.yuanxian.qiankun;

/** A four-connected set of parcels in a seven-by-seven grid about the core. */
public final class QiankunShape {
    public static final int SIDE = 7;
    public static final int RADIUS = SIDE / 2;
    public static final long CORE = 1L << (SIDE * SIDE / 2);
    public static final long FULL = (1L << (SIDE * SIDE)) - 1;
    private static final long LEFT = column(0);
    private static final long RIGHT = column(SIDE - 1);

    private QiankunShape() { }

    public static long bit(int x, int z) {
        if (x < -RADIUS || x > RADIUS || z < -RADIUS || z > RADIUS) return 0;
        return 1L << ((z + RADIUS) * SIDE + x + RADIUS);
    }

    public static long adjacent(long shape) {
        return ((shape & ~LEFT) >>> 1 | (shape & ~RIGHT) << 1 | shape >>> SIDE | shape << SIDE) & FULL;
    }

    public static boolean valid(long shape) {
        if ((shape & ~FULL) != 0 || (shape & CORE) == 0) return false;
        long reached = CORE;
        while (true) {
            long spread = reached | adjacent(reached) & shape;
            if (spread == reached) return reached == shape;
            reached = spread;
        }
    }

    /** Builds in a reproducible order, nearest to the core first among available parcels. */
    public static long next(long installed, long target) {
        long available = target & ~installed & adjacent(installed);
        long next = 0;
        int distance = Integer.MAX_VALUE;
        for (int z = -RADIUS; z <= RADIUS; z++) {
            for (int x = -RADIUS; x <= RADIUS; x++) {
                long cell = bit(x, z);
                int length = Math.abs(x) + Math.abs(z);
                if ((available & cell) != 0 && length < distance) {
                    next = cell;
                    distance = length;
                }
            }
        }
        return installed | next;
    }

    /** Choose a rectangle containing the installed parcels; even widths may be offset. */
    public static long rectangle(int width, int depth, long installed) {
        if (width < 1 || width > SIDE || depth < 1 || depth > SIDE || !valid(installed)) return 0;
        var extents = bounds(installed);
        int x = start(width, extents.minX, extents.maxX);
        int z = start(depth, extents.minZ, extents.maxZ);
        if (x > RADIUS || z > RADIUS) return 0;
        long shape = 0;
        for (int row = z; row < z + depth; row++)
            for (int col = x; col < x + width; col++) shape |= bit(col, row);
        return shape;
    }

    public static Bounds bounds(long mask) {
        int minX = 0, maxX = 0, minZ = 0, maxZ = 0;
        for (int z = -RADIUS; z <= RADIUS; z++) {
            for (int x = -RADIUS; x <= RADIUS; x++) {
                if ((mask & bit(x, z)) == 0) continue;
                minX = Math.min(x, minX);
                maxX = Math.max(x, maxX);
                minZ = Math.min(z, minZ);
                maxZ = Math.max(z, maxZ);
            }
        }
        return new Bounds(minX, maxX, minZ, maxZ);
    }

    private static int start(int span, int min, int max) {
        int lower = Math.max(-RADIUS, max - span + 1);
        int upper = Math.min(min, RADIUS - span + 1);
        return lower > upper ? RADIUS + 1 : Math.clamp(-(span - 1) / 2, lower, upper);
    }

    private static long column(int column) {
        long mask = 0;
        for (int row = 0; row < SIDE; row++) mask |= 1L << (row * SIDE + column);
        return mask;
    }

    public record Bounds(int minX, int maxX, int minZ, int maxZ) {
        public int width() { return maxX - minX + 1; }
        public int depth() { return maxZ - minZ + 1; }
    }
}
