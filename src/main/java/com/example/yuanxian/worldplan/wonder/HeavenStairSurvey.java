package com.example.yuanxian.worldplan.wonder;

import com.example.yuanxian.region.runtime.RegionGeometry.Reservation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.SplittableRandom;

/** 在州内找地势平缓的整块空地。只读规划数据，结果按起伏从小到大排列。 */
public final class HeavenStairSurvey {
    private static final long SALT = 0x48454156454e5354L;
    private static final int STEP = 16;

    /** ground 返回自然地面高，不在本州或低于海面时返回 Integer.MIN_VALUE。 */
    public interface Ground { int height(int x, int z); }

    private record Site(HeavenStair stair, int relief) {}

    private HeavenStairSurvey() {}

    /**
     * @param center  本州中心
     * @param capital 州城入口。镇口尽量朝着州城开
     * @param gap     与已有城镇之间另外留出的宽度
     */
    public static List<HeavenStair> find(long seed, HeavenStair.Rules rules, double[] center, int[] capital,
                                         List<Reservation> taken, int gap, Ground ground, int maxY) {
        var model = HeavenStairModel.load(rules.sha256());
        var random = new SplittableRandom(seed ^ SALT);
        int pad = rules.clearance();
        var found = new ArrayList<Site>();
        for (int i = 0; i < rules.attempts(); i++) {
            double angle = random.nextDouble() * 2 * StrictMath.PI;
            double distance = StrictMath.sqrt(random.nextDouble()) * rules.siteRadius();
            boolean sideways = random.nextBoolean();
            int x = Math.floorDiv((int)Math.round(center[0] + distance * StrictMath.cos(angle)), 16) * 16;
            int z = Math.floorDiv((int)Math.round(center[1] + distance * StrictMath.sin(angle)), 16) * 16;
            int rotation = sideways ? (capital[0] > x ? 1 : 3) : (capital[1] > z ? 2 : 0);
            int[] box = HeavenStair.box(model, x, z, rotation);
            if (taken.stream().anyMatch(r -> box[0] - pad - gap <= r.maxX() && box[2] + pad + gap >= r.minX()
                    && box[1] - pad - gap <= r.maxZ() && box[3] + pad + gap >= r.minZ())) continue;
            int[] heights = new int[((box[2] - box[0] + 2 * pad) / STEP + 1) * ((box[3] - box[1] + 2 * pad) / STEP + 1)];
            if (!survey(heights, box, pad, ground)) continue;
            Arrays.sort(heights);
            int relief = heights[heights.length - 1] - heights[0];
            if (relief > rules.relief()) continue;
            var stair = HeavenStair.at(seed, x, z, heights[heights.length / 2], rotation, model);
            if (stair.baseY() + model.top < maxY) found.add(new Site(stair, relief));
        }
        found.sort(Comparator.comparingInt(Site::relief));
        var result = new ArrayList<HeavenStair>();
        for (var site : found) {
            if (result.stream().allMatch(s -> apart(s, site.stair.x(), site.stair.z(), rules))) result.add(site.stair);
        }
        return List.copyOf(result);
    }

    public static boolean apart(HeavenStair site, int x, int z, HeavenStair.Rules rules) {
        return StrictMath.hypot(site.x() - x, site.z() - z) >= rules.spacing();
    }

    private static boolean survey(int[] heights, int[] box, int pad, Ground ground) {
        int n = 0;
        for (int z = box[1] - pad; z <= box[3] + pad; z += STEP) {
            for (int x = box[0] - pad; x <= box[2] + pad; x += STEP) {
                int height = ground.height(x, z);
                if (height == Integer.MIN_VALUE) return false;
                heights[n++] = height;
            }
        }
        return true;
    }
}
