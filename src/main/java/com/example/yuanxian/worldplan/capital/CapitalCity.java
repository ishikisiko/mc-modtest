package com.example.yuanxian.worldplan.capital;

import com.example.yuanxian.worldplan.WorldPlan;
import com.google.gson.JsonObject;

/** One real city origin; every consumer shares this placement, terrain and reservation. */
public record CapitalCity(CapitalGameBundle bundle, int x, int originY, int z, int structureBuffer) {
    public String cityId() { return bundle.cityId; }
    public String regionId() { return bundle.regionId; }
    public int margin() { return bundle.blendMargin + structureBuffer; }
    public boolean contains(int wx, int wz, int extra) {
        return wx >= x - extra && wx < x + bundle.width + extra && wz >= z - extra && wz < z + bundle.depth + extra;
    }
    public boolean intersects(int minX, int minZ, int maxX, int maxZ, int extra) {
        return minX < x + bundle.width + extra && maxX >= x - extra && minZ < z + bundle.depth + extra && maxZ >= z - extra;
    }
    public double distance(double wx, double wz) {
        double dx = Math.max(Math.max(x - wx, wx - (x + bundle.width - 1)), 0);
        double dz = Math.max(Math.max(z - wz, wz - (z + bundle.depth - 1)), 0);
        return StrictMath.hypot(dx, dz);
    }
    public int surface(int wx, int wz) { return originY + bundle.topSolid(wx - x, wz - z) + 1; }
    /** A broad shoulder outside the mapped city. Fine detail along the edge fades out with distance. */
    public double blendedEdgeSurface(int wx, int wz) {
        double distance = distance(wx, wz);
        if (distance == 0) return surface(wx,wz);
        int reach = (int)Math.ceil(Math.min(distance,bundle.blendMargin)*.5);
        double center = surface(wx,wz);
        int edgeX = Math.clamp(wx,x,x+bundle.width-1), edgeZ = Math.clamp(wz,z,z+bundle.depth-1);
        double nearby = (surface(edgeX-reach,edgeZ)+surface(edgeX+reach,edgeZ)
                +surface(edgeX,edgeZ-reach)+surface(edgeX,edgeZ+reach)+4*center)*.125;
        double t = Math.clamp(2*distance/bundle.blendMargin,0,1);
        return center+(nearby-center)*t*t*(3-2*t);
    }
    public int perimeterCliffDepth(int wx, int wz, long seed) {
        var cliff = bundle.perimeterCliff;
        if (cliff == null) return 0;
        int lx = wx-x, lz = wz-z;
        double d = distance(wx,wz);
        if (d<=0 || d>=bundle.blendMargin) return 0;
        double noise = com.example.yuanxian.region.runtime.RegionGeometry.noise(seed ^ 0x62ABF561L, wx/38.0, wz/38.0);
        double fade = Math.clamp(d / (bundle.blendMargin*(.82+noise*.18)),0,1);
        int spread = (int)(d*.45);
        double rock = 0;
        if (lz<0 || lz>=bundle.depth) rock = support(cliff.edges().get(lz<0?0:1),lx,spread);
        if (lx<0 || lx>=bundle.width) rock = Math.max(rock,support(cliff.edges().get(lx<0?2:3),lz,spread));
        return (int)Math.round(cliff.depth()*rock*(1-fade*fade*(3-2*fade)));
    }
    private static double support(String edge, int p, int span) {
        int i = Math.clamp(p,0,edge.length()-1);
        int a = Math.clamp(p-span,0,edge.length()-1), b = Math.clamp(p+span,0,edge.length()-1);
        return (2*(edge.charAt(i)-'0')+(edge.charAt(a)-'0')+(edge.charAt(b)-'0'))*.25;
    }
    public WorldPlan.Position entrance() {
        var e = bundle.entrance(); return new WorldPlan.Position(x + e.x(), originY + e.y(), z + e.z());
    }
    public JsonObject manifest() {
        var json = new JsonObject(); json.addProperty("city_id", cityId()); json.addProperty("region_id", regionId());
        json.addProperty("display_name", bundle.displayName); json.addProperty("x", x); json.addProperty("origin_y", originY); json.addProperty("z", z);
        json.addProperty("width", bundle.width); json.addProperty("height", bundle.height); json.addProperty("depth", bundle.depth);
        json.addProperty("blend_margin", bundle.blendMargin); json.addProperty("structure_buffer", structureBuffer);
        json.addProperty("layout_family_id", bundle.layoutFamily); json.addProperty("layout_id", bundle.lifeLayout);
        json.addProperty("layout_sha256", bundle.bundleHash); json.addProperty("tiles", bundle.tiles.size());
        var at = entrance(); var entry = new JsonObject(); entry.addProperty("x", at.x()); entry.addProperty("y", at.y()); entry.addProperty("z", at.z());
        json.add("entry", entry); return json;
    }
}
