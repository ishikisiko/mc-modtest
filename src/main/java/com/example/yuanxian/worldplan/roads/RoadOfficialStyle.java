package com.example.yuanxian.worldplan.roads;

import java.util.*;
import java.util.function.*;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import static com.example.yuanxian.worldplan.roads.RoadPlan.Cell;

/** 先按全路网并集划出完整施工列。45° 直段随后在这些列内斜切，不向保护区扩张。 */
public final class RoadOfficialStyle {
    @FunctionalInterface interface Permission { boolean allows(Cell source, int x, int z); }
    private record Reach(int distance,int feet2,int x,int z,Cell source) {}
    private RoadOfficialStyle() {}
    public static List<Cell> apply(List<Cell> carriage,RoadRules rules,int seaLevel,ToIntBiFunction<Integer,Integer> ground,BiPredicate<Integer,Integer> allowed) {
        return apply(carriage,rules,seaLevel,ground,allowed,rules.maxColumns);
    }
    public static List<Cell> apply(List<Cell> carriage,RoadRules rules,int seaLevel,ToIntBiFunction<Integer,Integer> ground,BiPredicate<Integer,Integer> allowed,int maxColumns) {
        return shape(carriage, rules, seaLevel, ground, (source,x,z) -> allowed.test(x,z), maxColumns, false);
    }
    static List<Cell> shape(List<Cell> carriage, RoadRules rules, int seaLevel, ToIntBiFunction<Integer,Integer> ground,
                            Permission allowed, int maxColumns, boolean engineering) {
        var body = new Long2ObjectOpenHashMap<Cell>(carriage.size());
        for(Cell c:carriage)body.put(c.key(),c);
        List<Cell> result=new ArrayList<>();int[][] cardinal={{1,0},{-1,0},{0,1},{0,-1}};
        for(Cell c:carriage) {
            boolean edge=false;for(int[] d:cardinal)if(!body.containsKey(Cell.key(c.x()+d[0],c.z()+d[1]))){edge=true;break;}
            result.add(new Cell(c.x(),c.z(),c.feet2(),false,edge?1:0));
        }
        // 外缘每次只扩一圈。同一圈的较低候选在出队前替换旧值，无须给每个格点维护全网优先堆。
        var queue = new ArrayDeque<Reach>();
        var best = new Long2ObjectOpenHashMap<Reach>(carriage.size());
        for(Cell c:carriage){var r=new Reach(0,c.feet2(),c.x(),c.z(),c);best.put(c.key(),r);queue.add(r);}
        int extent=rules.style.curbWidth()+rules.style.gradeWidth();
        int limit = 2 * rules.maxEarthwork;
        while(!queue.isEmpty()) {
            Reach r=queue.remove();long key=Cell.key(r.x,r.z);if(best.get(key)!=r)continue;
            if(r.distance>0&&allowed.allows(r.source,r.x,r.z)) {
                int groundY=ground.applyAsInt(r.x,r.z),ground2=groundY*2;
                boolean isCurb=r.distance<=rules.style.curbWidth();
                int feet;
                RoadCut cut = RoadCut.PLAIN;
                if (isCurb) {
                    // 同时靠着两面路砖的内角和只在对角相邻的外角都铺平；
                    // 接触不同高程的路面时取中间高程，避免在较高一侧露出整格路基。
                    int touching = 0;
                    int minTread = Integer.MAX_VALUE;
                    int maxTread = Integer.MIN_VALUE;
                    for (int[] side : cardinal) {
                        var neighbor = body.get(Cell.key(r.x + side[0], r.z + side[1]));
                        if (neighbor == null) continue;
                        touching++;
                        minTread = Math.min(minTread, neighbor.feet2());
                        maxTread = Math.max(maxTread, neighbor.feet2());
                    }
                    if (touching != 1) cut = RoadCut.FLUSH;
                    feet = touching == 0 ? r.feet2 : (minTread + maxTread) / 2;
                    if (cut != RoadCut.FLUSH) feet += rules.style.curbRise2();
                    if (groundY < seaLevel) feet = Math.max(feet, (seaLevel + 1) * 2);
                } else {
                    feet = grade(r.feet2 + rules.style.curbRise2(), ground2,
                            r.distance - rules.style.curbWidth(), rules.style.gradeWidth());
                }
                // 山口若只跳过超限的石缘，周围缓坡仍然挖下去，就会留下一根原地形的尖柱。
                // 陆地改用就近能施工的整格边坡，仍受上方用地许可和原挖填上限约束。
                if (engineering && isCurb) {
                    // 桥栏或洞廊的侧壁必须跟着踏面，不能退化成峡底或山顶的一格泥土。
                    result.add(new Cell(r.x, r.z, feet, false, 2, -1, null, cut));
                } else if (engineering && (r.feet2 - ground2 >= rules.engineering.trestleDrop() * 2
                        || ground2 - r.feet2 >= rules.engineering.galleryCover() * 2)) {
                    // 桥下、洞顶保留天然地形，不做外侧整坡。
                } else if (groundY > seaLevel && Math.abs(feet - ground2) > limit) {
                    int bank = Math.clamp(feet, ground2 - limit, ground2 + limit);
                    result.add(new Cell(r.x, r.z, bank, false, 3));
                } else if (groundY > seaLevel || isCurb && seaLevel - groundY <= rules.bridgeMaxDepth
                        && Math.abs(feet - (seaLevel + 1) * 2) <= limit) {
                    result.add(new Cell(r.x, r.z, feet, false, isCurb ? 2 : 3, -1, null, cut));
                }
            }
            if(r.distance==extent)continue;
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++) {
                if(dx==0&&dz==0)continue;int x=r.x+dx,z=r.z+dz;long k=Cell.key(x,z);
                if(body.containsKey(k))continue;
                Reach old = best.get(k);
                if (old == null || old.distance == r.distance + 1 && old.feet2 > r.feet2) {
                    var next = new Reach(r.distance + 1, r.feet2, x, z, r.source);
                    best.put(k,next);
                    queue.add(next);
                }
            }
        }
        if (engineering && result.size() > maxColumns) result.removeIf(c -> c.band() == 3);
        if(result.size()>maxColumns)throw new IllegalStateException("官道完整施工范围超过配置预算");
        return List.copyOf(result);
    }

    static int grade(int curb2, int ground2, int distance, int width) {
        return (int) Math.round((curb2 + (ground2 - curb2) * (double)distance / width) / 2) * 2;
    }
}
