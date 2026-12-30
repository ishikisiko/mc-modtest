package com.example.yuanxian.wilderness.landmark;

import com.example.yuanxian.worldplan.runtime.WorldPlanRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** Vanilla equipment and ordinary right-clicks, resolved against the server's current world plan. */
public final class LandmarkRuntime {
    private record Hint(String name,BlockPos pos,long until) {}
    private record NoteChoice(String site,int index) {}
    private static final Map<ServerLevel,Map<UUID,Hint>> HINTS=new WeakHashMap<>();
    private static final Map<ServerLevel,Map<UUID,NoteChoice>> CHOICES=new WeakHashMap<>();
    private static final List<String> LIGHTS=List.of("light_left","light_center","light_right");
    private static final List<String> STOPS=List.of("左","中","右");
    private LandmarkRuntime(){}

    public static void use(PlayerInteractEvent.RightClickBlock event){
        if(event.isCanceled()||event.getHand()!=InteractionHand.MAIN_HAND||!(event.getEntity() instanceof ServerPlayer player)
            ||!(event.getLevel() instanceof ServerLevel level)||player.isSpectator())return;
        var layout=layout(level);
        if(layout==null||!level.hasChunkAt(event.getPos())||!level.mayInteract(player,event.getPos()))return;
        BlockPos pos=event.getPos();
        var state=level.getBlockState(pos);
        for(var site:layout.at(new ChunkPos(pos))){
            if(pos.equals(site.marker("exchange"))&&state.is(Blocks.BARREL)){
                rest(level,layout,site,player);
            }else if(pos.equals(site.marker("beacon"))&&state.is(Blocks.LEVER)){
                beacon(level,layout,site,player);
            }else if(level.getBlockEntity(pos) instanceof SignBlockEntity&&
                    (pos.equals(site.marker("note_a"))||pos.equals(site.marker("note_b")))){
                note(level,layout,site,player,pos);
            }else if(level.getBlockEntity(pos) instanceof SignBlockEntity&&pos.equals(site.marker("guide"))){
                guide(level,layout,site,player);
            }else continue;
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
            return;
        }
    }

    private static LandmarkLayout layout(ServerLevel level) {
        if(!level.getServer().getWorldData().worldGenOptions().generateStructures())return null;
        return WorldPlanRuntime.generator(level).map(g->g.landmarks()).filter(s->s.rules()!=null).orElse(null);
    }

    public static boolean isTreasure(ServerLevel level, BlockPos pos) {
        var layout = layout(level);
        return layout != null && layout.at(new ChunkPos(pos)).stream()
                .anyMatch(site -> pos.equals(site.marker("treasure")));
    }

    public static BlockPos liftPartner(ServerLevel level,BlockPos terminal){
        var layout=layout(level);
        if(layout==null)return null;
        for(var site:layout.at(new ChunkPos(terminal))){
            if(terminal.equals(site.marker("lift_low")))return site.marker("lift_high");
            if(terminal.equals(site.marker("lift_high")))return site.marker("lift_low");
        }
        return null;
    }

    public static int liftDepartureTicks(ServerLevel level){
        var layout=layout(level);
        return layout==null?0:layout.rules().interaction("lift_departure_ticks");
    }

    private static void rest(ServerLevel level,LandmarkLayout layout,LandmarkLayout.Site site,ServerPlayer player){
        ItemStack hand=player.getMainHandItem();
        if(!hand.is(Items.BREAD)&&!hand.is(Items.BAKED_POTATO)){
            guide(level,layout,site,player);
            return;
        }
        var saved=LandmarkSavedData.get(level);
        var before=saved.get(site.id());
        long day=Math.max(before.day(),Math.floorDiv(level.getDayTime(),24000L));
        int exchanges=day==before.day()?before.exchanges():0;
        int max=layout.rules().interaction("rest_exchanges_per_day");
        if(exchanges>=max){feedback(player,"今天的熟食已经换完了。");return;}
        hand.shrink(1);
        var fish=new ItemStack(Items.COOKED_SALMON);
        if(!player.getInventory().add(fish))player.drop(fish,false);
        saved.set(site.id(),new LandmarkSavedData.Entry(day,exchanges+1,before.beam(),before.note(),before.expires()));
        feedback(player,"换得一份烤鲑鱼，今天还可换 "+(max-exchanges-1)+" 次。");
    }

    private static void guide(ServerLevel level,LandmarkLayout layout,LandmarkLayout.Site site,ServerPlayer player){
        if(site.form().id().equals("shell_beacon")&&site.target()!=null){
            feedback(player,"船首刻记朝"+direction(site.entrance(),site.target().getX(),site.target().getZ())+
                "，拨铜柄把灯拨到"+STOPS.get(correctStop(site))+"档。");
            return;
        }
        int distance=layout.rules().interaction("rest_guide_distance");
        if(site.form().id().equals("creek_rest")&&site.road()!=null){
            var destination=layout.sites().stream().filter(s->s!=site&&s.road()!=null
                    &&s.road().route().equals(site.road().route())
                    &&Math.abs(s.road().station()-site.road().station())<=distance)
                .min(Comparator.comparingDouble(s->Math.abs(s.road().station()-site.road().station()))).orElse(null);
            if(destination!=null) {
                hint(level,layout,player,destination.form().name(),destination.entrance());
                return;
            }
        }
        if(site.road()!=null)
            hint(level,layout,player,"回官道",new BlockPos(site.road().x(),site.entrance().getY(),site.road().z()));
        else feedback(player,"沿来路回到岸上或缓坡。");
    }

    private static void beacon(ServerLevel level,LandmarkLayout layout,LandmarkLayout.Site site,ServerPlayer player){
        if(site.target()==null) return;
        for(String light:LIGHTS){
            BlockPos at=site.marker(light);
            if(at==null||!level.hasChunkAt(at)||!level.getBlockState(at).is(Blocks.COPPER_BULB)){
                feedback(player,"灯罩缺了部件。");
                return;
            }
        }
        var saved=LandmarkSavedData.get(level);
        var before=saved.get(site.id());
        int next=(before.beam()+1)%LIGHTS.size();
        for(int i=0;i<LIGHTS.size();i++){
            BlockPos at=site.marker(LIGHTS.get(i));
            var state=level.getBlockState(at);
            level.setBlock(at,state.setValue(BlockStateProperties.LIT,i==next),Block.UPDATE_CLIENTS);
        }
        saved.set(site.id(),new LandmarkSavedData.Entry(before.day(),before.exchanges(),next,before.note(),before.expires()));
        if(next==correctStop(site)) hint(level,layout,player,"可上岸的位置",site.target());
        else feedback(player,"灯移到"+STOPS.get(next)+"档，照着近侧礁石。");
    }

    static int correctStop(LandmarkLayout.Site site){
        Direction front=site.rotation().rotate(Direction.SOUTH);
        var origin=site.entrance();
        int dx=site.target().getX()-origin.getX(),dz=site.target().getZ()-origin.getZ();
        int along=dx*front.getStepX()+dz*front.getStepZ();
        var right=front.getCounterClockWise();
        int side=dx*right.getStepX()+dz*right.getStepZ();
        return Math.abs(side)<=Math.max(1,Math.abs(along))/2?1:side<0?0:2;
    }

    private static void note(ServerLevel level,LandmarkLayout layout,LandmarkLayout.Site site,ServerPlayer player,BlockPos pos){
        var saved=LandmarkSavedData.get(level);
        var before=saved.get(site.id());
        long day=Math.floorDiv(level.getDayTime(),24000L);
        if(!player.getMainHandItem().is(Items.PAPER)){
            refreshNote(level,site,before,day);
            feedback(player,before.expires()>day?"桥笺记着"+before.note():"桥笺空着，拿纸右击可留一条行旅提示。");
            return;
        }
        var other=pos.equals(site.marker("note_a"))?site.marker("note_b"):site.marker("note_a");
        if(!level.hasChunkAt(other)||!(level.getBlockEntity(other) instanceof SignBlockEntity)){
            feedback(player,"桥两端的笺牌都能使用时才能留下提示。");
            return;
        }
        List<String> options=new ArrayList<>(List.of("向"+direction(pos,other.getX(),other.getZ())+"过桥可登岸","桥下有窄水汊"));
        if(site.road()!=null)options.add("官道在"+direction(pos,site.road().x(),site.road().z()));
        var choices=CHOICES.computeIfAbsent(level,l->new HashMap<>());
        var previous=choices.get(player.getUUID());
        int index=previous!=null&&previous.site().equals(site.id())?previous.index()%options.size():0;
        if(player.isShiftKeyDown()){
            int selected=(index+1)%options.size();
            choices.put(player.getUUID(),new NoteChoice(site.id(),selected));
            feedback(player,"已选「"+options.get(selected)+"」。松开潜行键右击写下。");
            return;
        }
        player.getMainHandItem().shrink(1);
        var after=new LandmarkSavedData.Entry(before.day(),before.exchanges(),before.beam(),options.get(index),
            day+layout.rules().interaction("bridge_note_days"));
        saved.set(site.id(),after);
        refreshNote(level,site,after,day);
        feedback(player,"已写下「"+after.note()+"」。");
    }

    private static void refreshNote(ServerLevel level,LandmarkLayout.Site site,LandmarkSavedData.Entry entry,long day){
        String message=entry.expires()>day?entry.note():"拿纸右击留一笺";
        for(String key:List.of("note_a","note_b")){
            BlockPos at=site.marker(key);
            if(level.hasChunkAt(at)&&level.getBlockEntity(at) instanceof SignBlockEntity sign
                &&!sign.getFrontText().getMessage(1,false).getString().equals(message)){
                sign.setText(sign.getFrontText().setMessage(1,Component.literal(message)),true);
                sign.setChanged();
                var block=level.getBlockState(at);
                level.sendBlockUpdated(at,block,block,Block.UPDATE_CLIENTS);
            }
        }
    }

    public static void tick(LevelTickEvent.Post event){
        if(!(event.getLevel() instanceof ServerLevel level)||level.getGameTime()%30!=0)return;
        var hints=HINTS.get(level);
        if(hints!=null){
            long now=level.getGameTime();
            Iterator<Map.Entry<UUID,Hint>> each=hints.entrySet().iterator();
            while(each.hasNext()){
                var row=each.next();var subject=level.getPlayerByUUID(row.getKey());
                if(!(subject instanceof ServerPlayer player)||row.getValue().until()<=now){each.remove();continue;}
                showHint(player,row.getValue());
            }
        }
        if(level.getGameTime()%120!=0)return;
        var choices=CHOICES.get(level);
        if(choices!=null)choices.keySet().removeIf(key->level.getPlayerByUUID(key)==null);
        var layout=layout(level);
        if(layout==null||level.players().isEmpty())return;
        var saved=LandmarkSavedData.get(level);
        long day=Math.floorDiv(level.getDayTime(),24000L);
        for(var site:layout.sites())if(site.form().id().equals("river_note_bridge")){
            var entry=saved.get(site.id());
            if(!entry.note().isEmpty()&&entry.expires()<=day){
                entry=new LandmarkSavedData.Entry(entry.day(),entry.exchanges(),entry.beam(),"",0);
                saved.set(site.id(),entry);
            }
            refreshNote(level,site,entry,day);
        }
    }

    private static void hint(ServerLevel level,LandmarkLayout layout,ServerPlayer player,String label,BlockPos at){
        var hint=new Hint(label,at,level.getGameTime()+layout.rules().interaction("hint_ticks"));
        HINTS.computeIfAbsent(level,k->new HashMap<>()).put(player.getUUID(),hint);
        showHint(player,hint);
    }
    private static void showHint(ServerPlayer player,Hint hint){
        BlockPos from=player.blockPosition(),at=hint.pos();
        long distance=Math.round(Math.hypot(at.getX()-from.getX(),at.getZ()-from.getZ()));
        feedback(player,hint.name()+"在"+direction(from,at.getX(),at.getZ())+"，约 "+distance+" 格。");
    }
    private static void feedback(ServerPlayer player,String message){player.displayClientMessage(Component.literal(message),true);}
    static String direction(BlockPos from,int x,int z){
        int dx=x-from.getX(),dz=z-from.getZ();
        return Math.abs(dx)>Math.abs(dz)?(dx>0?"东":"西"):(dz>0?"南":"北");
    }
}
