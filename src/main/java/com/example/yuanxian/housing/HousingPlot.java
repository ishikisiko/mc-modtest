package com.example.yuanxian.housing;

import com.example.yuanxian.estate.EstateBounds;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;

public record HousingPlot(String id,String name,EstateBounds bounds,int floor,BlockPos steward,BlockPos entry) {
    public int width(){return (int)(bounds.maxX()-bounds.minX());}
    public int depth(){return (int)(bounds.maxZ()-bounds.minZ());}
    public int minX(){return (int)bounds.minX();}
    public int minZ(){return (int)bounds.minZ();}
    public static HousingPlot read(JsonObject root,int width,int height,int depth){
        String id=root.get("id").getAsString(),name=root.get("name").getAsString();var a=root.getAsJsonArray("bounds");
        if(!id.matches("[a-z_]{1,64}")||name.length()>64||a.size()!=4)throw new IllegalArgumentException("街坊留地身份错误");
        var bounds=new EstateBounds(a.get(0).getAsInt(),a.get(1).getAsInt(),a.get(2).getAsInt(),a.get(3).getAsInt());
        int w=(int)(bounds.maxX()-bounds.minX()),d=(int)(bounds.maxZ()-bounds.minZ()),floor=root.get("floor_y").getAsInt();
        var ward = root.getAsJsonArray("ward_bounds");
        int x = ward.get(0).getAsInt(), z = ward.get(1).getAsInt();
        int endX = ward.get(2).getAsInt(), endZ = ward.get(3).getAsInt();
        if (x < 0 || z < 0 || endX > width || endZ > depth || floor < 3 || floor >= height-32
                || bounds.minX() < x || bounds.minZ() < z || bounds.maxX() > endX || bounds.maxZ() > endZ
                || !((w == 32 && d == 36) || (w == 36 && d == 32)) || (endX-x)*(endZ-z) != 4*w*d)
            throw new IllegalArgumentException("街坊留地尺寸或标高错误");
        BlockPos steward=point(root,"steward"),entry=point(root,"entry");
        for(var p:new BlockPos[]{steward,entry})if(p.getX()<0||p.getX()>=width||p.getZ()<0||p.getZ()>=depth||p.getY()<1||p.getY()>=height-2||bounds.overlaps(p.getX()+.5,p.getZ()+.5,.3))throw new IllegalArgumentException("户籍执事和路口须在公共街面");
        return new HousingPlot(id,name,bounds,floor,steward,entry);
    }
    private static BlockPos point(JsonObject root,String key){var a=root.getAsJsonArray(key);if(a.size()!=3)throw new IllegalArgumentException("街坊坐标错误");return new BlockPos(a.get(0).getAsInt(),a.get(1).getAsInt(),a.get(2).getAsInt());}
}
