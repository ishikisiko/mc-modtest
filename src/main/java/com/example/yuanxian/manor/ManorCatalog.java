package com.example.yuanxian.manor;

import com.example.yuanxian.qianji.ProceduralBooks;
import java.util.*;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.*;

/** 模型与碰撞共同消费七府生成目录；不依赖客户端类型。 */
public final class ManorCatalog {
    public record Material(String id,String name,String role,boolean collides,boolean opaque,String sound,boolean directional) { }
    public record Profile(ArchitectureCatalog.Volume outline, ArchitectureCatalog.Volume collision,
                          ArchitectureCatalog.Volume occlusion, Map<String, ArchitectureCatalog.Volume> translucent,
                          ArchitectureCatalog.Model model, List<ProceduralBooks.Region> books) {
        public Set<String> translucentMaterials() { return translucent.keySet(); }
        public VoxelShape occlusionShape(Direction facing) { return occlusion.shape(facing); }
        public VoxelShape translucentShape(String material, Direction facing) {
            var volume = translucent.get(material);
            return volume == null ? Shapes.empty() : volume.shape(facing);
        }
        public VoxelShape shape(int kind, Direction facing) {
            return switch (kind) {
                case 0 -> outline.shape(facing);
                case 1 -> collision.shape(facing);
                case 2 -> occlusion.shape(facing);
                default -> throw new IllegalArgumentException("构件体积类型错误");
            };
        }
    }
    public record Bank(String id,String name,List<Profile> profiles) { public Profile profile(int shape){return profiles.get(shape);} }
    public record Manor(String city,String name,int width,int height,int depth,int blocks,int[] sourceMin) { }
    public record Gallery(String dimension,int spacing,int columns,int floorY,int blocksPerTick,double cameraScale) { }
    public final List<Material> materials;
    public final List<Bank> banks;
    public final List<Manor> manors;
    public final Gallery gallery;
    public final float strength,resistance;
    private ManorCatalog(List<Material> materials,List<Bank> banks,List<Manor> manors,Gallery gallery,float strength,float resistance) {
        this.materials=List.copyOf(materials);this.banks=List.copyOf(banks);this.manors=List.copyOf(manors);this.gallery=gallery;this.strength=strength;this.resistance=resistance;
    }
    private static final class Holder {static final ManorCatalog DATA=load();}
    public static ManorCatalog get(){return Holder.DATA;}
    public Manor manor(String city){return manors.stream().filter(m->m.city().equals(city)).findFirst().orElseThrow(()->new IllegalArgumentException("未知府邸："+city));}
    public static int turn(Direction facing) {
        return switch (facing) {
            case NORTH -> 0;
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> throw new IllegalArgumentException("需要水平朝向");
        };
    }
    private static ManorCatalog load() {
        var catalog = ArchitectureCatalog.get();
        var root = catalog.family("lord_manors");
        if(root.get("schema").getAsInt()!=1)throw new IllegalArgumentException("七府目录格式错误");
        List<Material> materials=new ArrayList<>();List<Bank> banks=new ArrayList<>();List<Manor> manors=new ArrayList<>();Set<String> ids=new HashSet<>();
        for(var e:root.getAsJsonArray("materials")) {
            var m=e.getAsJsonObject();String id=m.get("id").getAsString();if(!ids.add(id))throw new IllegalArgumentException("七府物品重复");
            materials.add(new Material(id,m.get("name").getAsString(),m.get("role").getAsString(),m.get("collides").getAsBoolean(),m.get("opaque").getAsBoolean(),m.get("sound").getAsString(),m.has("directional")&&m.get("directional").getAsBoolean()));
        }
        for(var e:root.getAsJsonArray("banks")) {
            var b=e.getAsJsonObject();String id=b.get("id").getAsString();if(!ids.add(id))throw new IllegalArgumentException("七府雕构重复");
            banks.add(new Bank(id, b.get("name").getAsString(), catalog.profiles(id)));
        }
        for(var e:root.getAsJsonArray("manors")) {
            var m=e.getAsJsonObject();var size=m.getAsJsonArray("size");var min=m.getAsJsonArray("source_min");
            int w=size.get(0).getAsInt(),h=size.get(1).getAsInt(),d=size.get(2).getAsInt();if(w<1||w>512||h<1||h>256||d<1||d>512)throw new IllegalArgumentException("七府体量越界");
            manors.add(new Manor(m.get("city").getAsString(),m.get("name").getAsString(),w,h,d,m.get("blocks").getAsInt(),new int[]{min.get(0).getAsInt(),min.get(1).getAsInt(),min.get(2).getAsInt()}));
        }
        var g=root.getAsJsonObject("gallery");var gallery=new Gallery(g.get("dimension").getAsString(),g.get("spacing").getAsInt(),g.get("columns").getAsInt(),g.get("floor_y").getAsInt(),g.get("blocks_per_tick").getAsInt(),g.get("camera_scale").getAsDouble());
        if(manors.size()!=7||banks.size()>2048||materials.size()>512||gallery.spacing()<256||gallery.columns()<1||gallery.columns()>8||gallery.blocksPerTick()<1||gallery.blocksPerTick()>16384)throw new IllegalArgumentException("七府目录规模错误");
        return new ManorCatalog(materials,banks,manors,gallery,root.get("strength").getAsFloat(),root.get("explosion_resistance").getAsFloat());
    }
    private ManorCatalog(){throw new AssertionError();}
}
