package com.example.myvillage.wilderness.landmark;

import com.example.myvillage.worldplan.FieldBiomeLayout;
import com.mojang.brigadier.StringReader;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;

/** Placement during FEATURES. Every block and raft belongs to the current generating chunk. */
public final class LandmarkPlacement {
    private LandmarkPlacement() {}

    public static void place(LandmarkLayout layout,FieldBiomeLayout terrain,WorldGenLevel level,ChunkAccess chunk) {
        if(layout.at(chunk.getPos()).isEmpty())return;
        var registry=level.registryAccess().lookupOrThrow(Registries.BLOCK);
        Map<String,BlockState> states=new HashMap<>();
        for(var site:layout.at(chunk.getPos())) {
            grade(site,terrain,layout.rules(),chunk);
            if(site.form().terrain()==LandmarkRules.Terrain.LIFT)cutLiftPath(site,chunk);
            for(var cell:site.form().blocks()) {
                BlockPos pos=site.block(cell.pos());
                if(!owns(chunk,pos))continue;
                String key=site.form().palette().get(cell.state());
                BlockState state=states.computeIfAbsent(key,name->{
                    try{return BlockStateParser.parseForBlock(registry,new StringReader(name),false).blockState();}
                    catch(Exception error){throw new IllegalArgumentException("野外结构方块无效 "+name,error);}
                }).rotate(site.rotation());
                if(site.form().terrain()==LandmarkRules.Terrain.SHORE&&state.is(Blocks.GRAVEL))
                    supportShoreTread(chunk,pos,layout.rules().terrain("maximum_foundation_depth"));
                chunk.setBlockState(pos,state,false);
                if(state.getBlock() instanceof SignBlock) {
                    chunk.setBlockEntityNbt(signData(site,pos,level.registryAccess()));
                }else if(state.getBlock() instanceof EntityBlock factory) {
                    var entity=factory.newBlockEntity(pos,state);
                    if(entity!=null)chunk.setBlockEntity(entity);
                }
            }
            placeBerth(site,level,chunk);
        }
    }

    private static void supportShoreTread(ChunkAccess chunk,BlockPos tread,int depth){
        for(int offset=1;offset<=depth;offset++){
            BlockPos below=tread.below(offset);
            if(!chunk.getBlockState(below).canBeReplaced())break;
            chunk.setBlockState(below,Blocks.PACKED_MUD.defaultBlockState(),false);
        }
    }

    private static void grade(LandmarkLayout.Site site,FieldBiomeLayout terrain,LandmarkRules rules,ChunkAccess chunk) {
        if(site.form().terrain()!=LandmarkRules.Terrain.LAND)return;
        var columns=new HashSet<Long>();
        int maxCut=rules.terrain("maximum_terrain_cut"),maxFill=rules.terrain("maximum_foundation_depth");
        for(var cell:site.form().blocks()) {
            var local=cell.pos();
            BlockPos p=site.block(local);
            if(!owns(chunk,p)||!columns.add(((long)local.getX()<<32)^(local.getZ()&0xffffffffL)))continue;
            int actual=terrain.height(p.getX(),p.getZ());
            int goal=site.origin().getY()+site.form().surfaceAt(local.getX(),local.getZ());
            int low=actual;
            int high=Math.clamp(goal,actual-maxCut,actual+maxFill);
            for(int y=Math.min(low,high);y<Math.max(low,high);y++)
                chunk.setBlockState(p.atY(y), y<high?Blocks.DIRT.defaultBlockState():Blocks.AIR.defaultBlockState(),false);
        }
    }

    private static void cutLiftPath(LandmarkLayout.Site site,ChunkAccess chunk){
        // The sweep is narrow. Existing rock remains outside the width of the deck.
        BlockPos lower=site.marker("lift_low_center"),upper=site.marker("lift_high_center");
        int steps=(upper.getY()-lower.getY())*8;
        for(int n=0;n<=steps;n++){
            double t=(double)n/steps;
            double x=lower.getX()+.5+(upper.getX()-lower.getX())*t;
            double z=lower.getZ()+.5+(upper.getZ()-lower.getZ())*t;
            double y=lower.getY()+(upper.getY()-lower.getY())*t;
            for(int wx=(int)Math.floor(x-1.499);wx<=(int)Math.floor(x+1.499);wx++)
                for(int wz=(int)Math.floor(z-1.499);wz<=(int)Math.floor(z+1.499);wz++)
                    for(int wy=(int)Math.floor(y-.25);wy<=(int)Math.floor(y+2.01);wy++) {
                BlockPos p=new BlockPos(wx,wy,wz);
                if(owns(chunk,p))chunk.setBlockState(p,Blocks.AIR.defaultBlockState(),false);
            }
        }
    }

    private static CompoundTag signData(LandmarkLayout.Site site,BlockPos pos,RegistryAccess registries){
        String action=switch(site.form().id()){
            case "creek_rest"->"木桶可换熟食";
            case "shell_beacon"->"拨铜柄观察灯罩";
            case "river_note_bridge"->"拿纸右击留一笺";
            case "snow_watch_tower"->"登廊回望官道";
            default->"";
        };
        String direction=site.road()==null?"循岸边小径返回":
            "官道在"+LandmarkRuntime.direction(pos,site.road().x(),site.road().z());
        var text=new SignText().setMessage(0,Component.literal(site.form().name()))
            .setMessage(1,Component.literal(action)).setMessage(2,Component.literal(direction));
        var nbt=new CompoundTag();
        nbt.putString("id","minecraft:sign");
        nbt.putInt("x",pos.getX());
        nbt.putInt("y",pos.getY());
        nbt.putInt("z",pos.getZ());
        nbt.put("front_text",SignText.DIRECT_CODEC.encodeStart(RegistryOps.create(NbtOps.INSTANCE,registries),text).getOrThrow());
        nbt.putBoolean("is_waxed",true);
        return nbt;
    }

    private static void placeBerth(LandmarkLayout.Site site,WorldGenLevel level,ChunkAccess chunk) {
        BlockPos marker=site.marker("raft");
        if(marker==null)return;
        // The planner checks this whole water patch. Set its surface before the raft is serialized.
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++){
            BlockPos at=marker.offset(dx,0,dz);
            if(!owns(chunk,at))continue;
            chunk.setBlockState(at.below(),Blocks.WATER.defaultBlockState(),false);
            chunk.setBlockState(at,Blocks.AIR.defaultBlockState(),false);
            chunk.setBlockState(at.above(),Blocks.AIR.defaultBlockState(),false);
        }
        if(!owns(chunk,marker))return;
        Boat raft=EntityType.BOAT.create(level.getLevel());
        if(raft==null)return;
        raft.setVariant(Boat.Type.BAMBOO);
        raft.setUUID(UUID.nameUUIDFromBytes((level.getSeed()+"/yuanxian/landmark/"+site.id())
            .getBytes(StandardCharsets.UTF_8)));
        raft.moveTo(marker.getX()+.5,marker.getY()-.12,marker.getZ()+.5,
            site.rotation().rotate(net.minecraft.core.Direction.SOUTH).toYRot(),0);
        raft.addTag("yuanxian_landmark_"+site.id());
        level.addFreshEntity(raft);
    }

    private static boolean owns(ChunkAccess chunk,BlockPos pos){
        return (pos.getX()>>4)==chunk.getPos().x&&(pos.getZ()>>4)==chunk.getPos().z;
    }
}
