package com.example.yuanxian.worldplan.atlas;

/** 舆图镜头。画面尺寸和指针都用界面设计稿的像素，与窗口大小、GUI 缩放无关。 */
public final class AtlasViewport {
    public static final double MAX_ZOOM = 16;
    private double width = 1, height = 1, core = 1, base = 1, scale = 1, x, z;

    /** 倍率 1 时上下刚好容下整片州域。改变窗口大小时保留倍率和中心。 */
    public void resize(double width, double height, double core) {
        double zoom = zoom();
        this.width = width;
        this.height = height;
        this.core = core;
        base = height / (2 * (core + 330));
        look(x, z, zoom);
    }

    public double zoom() { return scale / base; }
    /** 每格方块占多少设计稿像素。 */
    public double scale() { return scale; }
    public double x() { return x; }
    public double z() { return z; }
    public double screenX(double worldX) { return (worldX - x) * scale + width / 2; }
    public double screenY(double worldZ) { return (worldZ - z) * scale + height / 2; }
    public double worldX(double screenX) { return (screenX - width / 2) / scale + x; }
    public double worldZ(double screenY) { return (screenY - height / 2) / scale + z; }

    public void look(double x, double z, double zoom) {
        scale = base * Math.clamp(zoom, 1, MAX_ZOOM);
        double reach = core + 500;
        double sideX = Math.max(0, reach - width / 2 / scale * .86), sideZ = Math.max(0, reach - height / 2 / scale * .96);
        this.x = Math.clamp(x, -sideX, sideX);
        this.z = Math.clamp(z, -sideZ, sideZ);
    }

    public void pan(double dx, double dy) { look(x - dx / scale, z - dy / scale, zoom()); }

    /** 缩放时指针下的地点不动。 */
    public void zoomAt(double factor, double screenX, double screenY) {
        double atX = worldX(screenX), atZ = worldZ(screenY);
        double next = base * Math.clamp(zoom() * factor, 1, MAX_ZOOM);
        look(atX - (screenX - width / 2) / next, atZ - (screenY - height / 2) / next, next / base);
    }
}
