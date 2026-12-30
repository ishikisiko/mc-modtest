package com.example.yuanxian.client.hmenu;

import java.awt.Shape;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;

/** 设计稿坐标里的常用图形。角度是弧度，从右侧起顺时针。 */
final class Draw {
    private Draw() { }

    static Shape round(double x, double y, double w, double h, double r) { return new RoundRectangle2D.Double(x, y, w, h, 2 * r, 2 * r); }
    static Shape circle(double x, double y, double r) { return new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r); }
    static Shape oval(double x, double y, double rx, double ry) { return new Ellipse2D.Double(x - rx, y - ry, 2 * rx, 2 * ry); }

    static Shape arc(double x, double y, double r, double from, double to) {
        return new Arc2D.Double(x - r, y - r, 2 * r, 2 * r, -Math.toDegrees(from), -Math.toDegrees(to - from), Arc2D.OPEN);
    }

    /** 从正上方起顺时针画满 share 圈。 */
    static Shape gauge(double x, double y, double r, double share) {
        return arc(x, y, r, -Math.PI / 2, -Math.PI / 2 + 2 * Math.PI * Math.clamp(share, 0, 1));
    }

    static Path2D line(double... p) {
        var path = new Path2D.Double();
        path.moveTo(p[0], p[1]);
        for (int i = 2; i < p.length; i += 2) path.lineTo(p[i], p[i + 1]);
        return path;
    }

    /** 镜背上的位置：角度从正上方起顺时针。 */
    static double[] around(double x, double y, double r, double angle) { return new double[]{x + Math.sin(angle) * r, y - Math.cos(angle) * r}; }

    /** 栉齿纹。 */
    static Path2D comb(double x, double y, int count, double inner, double outer) {
        var path = new Path2D.Double();
        for (int i = 0; i < count; i++) {
            double a = 2 * Math.PI * i / count;
            double[] p = around(x, y, inner, a), q = around(x, y, outer, a);
            path.moveTo(p[0], p[1]);
            path.lineTo(q[0], q[1]);
        }
        return path;
    }

    /** 锯齿纹。 */
    static Path2D saw(double x, double y, int count, double inner, double outer) {
        var path = new Path2D.Double();
        for (int i = 0; i < count; i++) {
            double[] p = around(x, y, inner, 2 * Math.PI * i / count), q = around(x, y, outer, 2 * Math.PI * (i + .5) / count),
                    r = around(x, y, inner, 2 * Math.PI * (i + 1) / count);
            path.moveTo(p[0], p[1]);
            path.lineTo(q[0], q[1]);
            path.lineTo(r[0], r[1]);
            path.closePath();
        }
        return path;
    }
}
