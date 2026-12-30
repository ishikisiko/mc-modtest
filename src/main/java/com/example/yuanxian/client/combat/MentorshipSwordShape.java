package com.example.yuanxian.client.combat;

import com.example.yuanxian.combat.art.MentorshipSwordArt;
import com.example.yuanxian.combat.art.MentorshipSwordArt.Kind;
import java.util.ArrayList;
import java.util.List;

/** 实战与功法演示使用相同的阵眼、周界和落剑节拍。 */
public final class MentorshipSwordShape {
    private MentorshipSwordShape() {}

    public static List<ArtRibbonShape.Quad> mesh(MentorshipSwordArt spec, double radius, double age) {
        var mesh = new ArrayList<ArtRibbonShape.Quad>();
        if (spec.kind() == Kind.SWEEP) return List.of();
        boolean falling = spec.kind() == Kind.BARRAGE;
        boolean orbit = spec.kind() == Kind.ORBIT;
        int count = falling ? spec.targets() : spec.arrows();
        double cycle = age / spec.intervalTicks();
        double pulse = cycle - Math.floor(cycle);
        double lift = falling ? Math.sin(Math.PI * pulse) * 2.4 : 0;
        double turn = orbit ? age * .14 : falling ? cycle * Math.PI / count : 0;
        LockedSwordShape.ring(mesh, radius, orbit ? .65 : .09, .065, 36);
        if (!orbit) LockedSwordShape.ring(mesh, radius * .88, .11, .035, 36);
        for (int i = 0; i < count; i++) {
            double angle = turn + Math.PI * 2 * i / count;
            double distance = falling ? radius * (i % 2 == 0 ? .82 : .44) : radius;
            double top = falling ? 1.9 + lift : orbit ? 1.6 + Math.sin(2 * angle) * .2 : 2.45;
            LockedSwordShape.sword(mesh, Math.sin(angle) * distance, Math.cos(angle) * distance,
                    top, orbit ? 1.2 : falling ? 1.85 : 2.35, orbit ? .075 : .105);
        }
        return mesh;
    }
}
