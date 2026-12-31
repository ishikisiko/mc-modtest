package com.example.yuanxian.qianji;

import com.example.yuanxian.manor.ManorCatalog;
import com.google.gson.*;
import com.example.yuanxian.manor.ArchitectureCatalog;
import java.util.*;

/** 总舵构件由作者几何生成，材质、模型与碰撞共用同一目录。 */
public final class QianjiCatalog {
    public record Material(String id,String name,String role,boolean collides,boolean opaque,String sound,int light,boolean maple) { }
    public record Bank(String id,List<ManorCatalog.Profile> profiles,List<Integer> lights,Map<Integer,ProceduralBookcaseOutline> bookcases) {
        public ManorCatalog.Profile profile(int shape){return profiles.get(shape);}
    }
    public final List<Material> materials;
    public final List<Bank> banks;
    public final float strength,resistance;
    public final JsonObject layout;
    private QianjiCatalog(String family, JsonObject root) {
        if(root.get("schema").getAsInt()!=1)throw new IllegalArgumentException("千机阁构件目录格式错误");
        strength=root.get("strength").getAsFloat();resistance=root.get("explosion_resistance").getAsFloat();
        layout=root.getAsJsonObject("layout").deepCopy();
        List<Material> mm=new ArrayList<>();List<Bank> bb=new ArrayList<>();Set<String> ids=new HashSet<>();
        for(var e:root.getAsJsonArray("materials")){
            var m=e.getAsJsonObject();String id=m.get("id").getAsString();if(!ids.add(id))throw new IllegalArgumentException("千机阁材质重复");
            mm.add(new Material(id,m.get("name").getAsString(),m.get("role").getAsString(),m.get("collides").getAsBoolean(),
                    m.get("opaque").getAsBoolean(),m.get("sound").getAsString(),m.get("light_level").getAsInt(),
                    m.has("maple") && m.get("maple").getAsBoolean()));
        }
        for(var e:root.getAsJsonArray("banks")){
            var b=e.getAsJsonObject();String id=b.get("id").getAsString();if(!ids.add(id))throw new IllegalArgumentException("千机阁构件重复");
            var profiles = ArchitectureCatalog.get().profiles(id);
            var lights = new ArrayList<Integer>();
            var bookcases = new HashMap<Integer, ProceduralBookcaseOutline>();
            for (var row : b.getAsJsonArray("profiles")) {
                var part = profiles.get(lights.size());
                if (!part.books().isEmpty())
                    bookcases.put(lights.size(), new ProceduralBookcaseOutline(part.outline(), part.books()));
                int light = row.getAsJsonObject().get("light_level").getAsInt();
                if (light < 0 || light > 15) throw new IllegalArgumentException("建筑构件光照越界");
                lights.add(light);
            }
            if (profiles.size() != lights.size()) throw new IllegalArgumentException("建筑造型与亮度不齐：" + id);
            bb.add(new Bank(id, profiles, List.copyOf(lights), Map.copyOf(bookcases)));
        }
        if (mm.isEmpty() || bb.size() > 2048 || bb.isEmpty() && !family.equals("tianheng")) {
            throw new IllegalArgumentException("建筑材料或构件规模无效：" + family);
        }
        materials = List.copyOf(mm);
        banks = List.copyOf(bb);
    }
    private static final class Holder {static final QianjiCatalog INSTANCE=read("qianji");}
    private static final class TianhengHolder {static final QianjiCatalog INSTANCE=read("tianheng");}
    private static final class DungeonHolder {static final QianjiCatalog INSTANCE=read("dungeon");}
    public static QianjiCatalog get(){return Holder.INSTANCE;}
    public static QianjiCatalog tianheng(){return TianhengHolder.INSTANCE;}
    public static QianjiCatalog dungeons(){return DungeonHolder.INSTANCE;}
    private static QianjiCatalog read(String place) {
        return new QianjiCatalog(place, ArchitectureCatalog.get().family(place));
    }
}
