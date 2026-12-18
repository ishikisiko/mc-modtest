package com.example.yuanxian.worldplan.roads;

import java.util.*;
import net.minecraft.core.Direction;

/** 踏面以半格为单位记录。feet2 取内侧路带踏面的上沿，石缘可能占据更高的一层。 */
public record RoadPlan(String from, String to, String worldHash, String rulesHash, int width,
                       Map<String,Integer> gateWidths,List<WorldRoadPlanner.Box> obstacles,List<RoadAStar.Point> centerline, List<Cell> cells) {
    public enum Fixture implements net.minecraft.util.StringRepresentable {
        NONE, SIGNPOST, LOW_LAMP, TALL_LAMP, BOLLARD, WALL_X, WALL_Z, BENCH_X, BENCH_Z;

        @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    public record Cell(int x, int z, int feet2, boolean existing, int band, int rail, Direction stairFacing,
                       RoadCut cut, Fixture fixture) {
        public Cell(int x, int z, int feet2, boolean existing, int band, int rail, Direction stairFacing, RoadCut cut) {
            this(x, z, feet2, existing, band, rail, stairFacing, cut, Fixture.NONE);
        }
        public Cell(int x,int z,int feet2,boolean existing,int band,int rail,Direction stairFacing) {
            this(x,z,feet2,existing,band,rail,stairFacing,RoadCut.PLAIN);
        }
        public Cell(int x,int z,int feet2,boolean existing,int band,int rail){this(x,z,feet2,existing,band,rail,null);}
        public Cell(int x,int z,int feet2,boolean existing,int band){this(x,z,feet2,existing,band,-1);}
        public Cell(int x,int z,int feet2,boolean existing){this(x,z,feet2,existing,0);}
        public Cell {
            if(band<0||band>3||existing&&band!=0||rail< -1||rail>255||rail>=0&&(existing||band!=2||((rail>>>4)&~rail)!=0))
                throw new IllegalArgumentException("驿道路带不合法");
            if (stairFacing != null && (!stairFacing.getAxis().isHorizontal() || existing || band >= 2 || (feet2 & 1) != 0))
                throw new IllegalArgumentException("官道楼梯必须位于可施工的整格通行面");
            if (!cut.supports(band, feet2) || cut != RoadCut.PLAIN && (existing || stairFacing != null))
                throw new IllegalArgumentException("斜切断面与路带不符");
            if (fixture == null || fixture != Fixture.NONE && (band != 2 || (feet2 & 1) != 0 || cut != RoadCut.PLAIN
                    || rail >= 0 && (fixture != Fixture.SIGNPOST || !straightRail(rail))))
                throw new IllegalArgumentException("路口设施需要整石基座，只有指路牌可以借用直栏柱");
        }
        static boolean straightRail(int rail) {
            return rail == 5 || rail == 10;
        }
        public long key(){return key(x,z);}
        public static long key(int x,int z){return ((long)x<<32)^(z&0xffffffffL);}
        public long chunk(){return (Math.floorDiv(x,16)&0xffffffffL)|((long)Math.floorDiv(z,16)<<32);}
        public int top2() { return cut.upper2(band, feet2); }
        public int bottom2() { return cut.lower2(band, feet2); }
        public int floorY() { return Math.floorDiv(top2() - 1, 2); }
        public int baseY() { return Math.floorDiv(bottom2() - 1, 2); }
        public int edge2(Direction side) { return cut.height2(band, feet2, side); }
        public Cell withRail(int mask) {
            return mask == rail ? this : new Cell(x, z, feet2, existing, band, mask, stairFacing, cut, fixture);
        }
        public boolean obstructed() {
            return rail >= 0 || fixture != Fixture.NONE;
        }
    }
    public RoadPlan {
        gateWidths=Map.copyOf(gateWidths);obstacles=List.copyOf(obstacles);centerline=List.copyOf(centerline);cells=List.copyOf(cells);
        if(cells.isEmpty()||centerline.size()<2)throw new IllegalArgumentException("空驿道");
    }
    public double horizontalLength() {
        double length=0;
        for(int i=1;i<centerline.size();i++){
            var before=centerline.get(i-1);var after=centerline.get(i);
            length+=StrictMath.hypot(after.x()-before.x(),after.z()-before.z());
        }
        return length;
    }
    public Map<Long,List<Cell>> chunks() {
        return chunks(cells);
    }
    public static Map<Long,List<Cell>> chunks(List<Cell> cells) {
        Map<Long,List<Cell>> result=new LinkedHashMap<>();
        for(var cell:cells)result.computeIfAbsent(cell.chunk(),k->new ArrayList<>()).add(cell);
        return result;
    }
}
