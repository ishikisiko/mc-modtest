package com.example.yuanxian.entity.undead;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.wilderness.BeastBirth;
import com.example.yuanxian.wilderness.WildernessRules;
import com.example.yuanxian.wilderness.runtime.WildernessRuntime;
import com.example.yuanxian.worldplan.runtime.WorldPlanRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

/** Region selection reads the existing plan; birth realm and actual outer region are immutable. */
@EventBusSubscriber(modid=YuanxianMod.MOD_ID)
public final class UndeadSpawns {
    private UndeadSpawns(){}
    // 实体类型在注册后才能取得，首次刷怪时建表。
    private static final class Table{
        static final UndeadSpawnTable INSTANCE=new UndeadSpawnTable(UndeadRules.get(),id->UndeadEntities.TYPES.get(id).get());
    }
    @SubscribeEvent public static void localVariants(LevelEvent.PotentialSpawns event){
        if(event.getMobCategory()!=MobCategory.MONSTER||!(event.getLevel() instanceof ServerLevel level)
                ||!level.dimension().equals(Level.OVERWORLD))return;
        Table.INSTANCE.localize(event,()->WildernessRuntime.regionAt(level,event.getPos()));
    }
    public static boolean check(EntityType<UndeadEntity> type,ServerLevelAccessor level,MobSpawnType reason,BlockPos pos,RandomSource random){
        var region=WildernessRuntime.regionAt(level.getLevel(),pos);
        var variant=UndeadRules.get().require(EntityType.getKey(type).getPath());
        return level.getLevel().dimension().equals(Level.OVERWORLD)&&region.isPresent()&&variant.acceptsRegion(region.get())
                &&Monster.checkMonsterSpawnRules(type,level,reason,pos,random);
    }
    @SubscribeEvent public static void birth(FinalizeSpawnEvent event){
        if(!(event.getEntity() instanceof UndeadEntity mob))return;
        if(event.getSpawnType()!=MobSpawnType.NATURAL&&event.getSpawnType()!=MobSpawnType.CHUNK_GENERATION)return;
        var level=event.getLevel().getLevel();var pos=mob.blockPosition();var profile=WildernessRuntime.regionAt(level,pos);
        if(profile.isEmpty()||!mob.variant().acceptsRegion(profile.get())){event.setSpawnCancelled(true);return;}
        if(mob.wildernessBirth().isPresent())return;
        String actual=WorldPlanRuntime.context(level,pos.getX(),pos.getZ()).map(c->c.regionId()).orElse(profile.get());
        var realm=WildernessRules.bundled().region(profile.get()).orElseThrow().beast().sample(level.getSeed(),actual,mob.getRandom().nextLong());
        mob.assignWildernessBirth(new BeastBirth(realm,actual,pos.getX(),pos.getY(),pos.getZ(),true));
        // 东荒的荒林尸偶尔带着一只骸弓同行，境界相同。
        if(event.getSpawnType()==MobSpawnType.NATURAL&&mob.variant().id().equals("donghuang_corpse")
                &&mob.getRandom().nextDouble()<UndeadRules.get().number("escort_chance"))escort(mob,level);
    }
    private static void escort(UndeadEntity mob,ServerLevel level){
        var archer=UndeadEntities.TYPES.get("donghuang_bone_archer").get().create(level);
        if(archer==null)return;
        archer.moveTo(mob.getX(),mob.getY(),mob.getZ(),mob.getYRot(),0);
        if(!level.noCollision(archer))return;
        mob.wildernessBirth().ifPresent(archer::assignWildernessBirth);
        level.addFreshEntity(archer);
    }
}
