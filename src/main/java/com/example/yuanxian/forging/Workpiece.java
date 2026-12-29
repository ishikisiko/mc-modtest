package com.example.yuanxian.forging;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Completed work travels with the item. Anvil heat is saved separately; unpaid actions are never saved. */
public record Workpiece(String recipe,int stage,int points,int treatment) {
    public static final Codec<Workpiece> CODEC=RecordCodecBuilder.create(i->i.group(
            Codec.STRING.fieldOf("recipe").forGetter(Workpiece::recipe),
            Codec.intRange(0,4).fieldOf("stage").forGetter(Workpiece::stage),
            Codec.intRange(0,1000000).fieldOf("points").forGetter(Workpiece::points),
            Codec.intRange(0,2).fieldOf("treatment").forGetter(Workpiece::treatment)).apply(i,Workpiece::read));
    public static final StreamCodec<ByteBuf,Workpiece> STREAM_CODEC=StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8,Workpiece::recipe,ByteBufCodecs.VAR_INT,Workpiece::stage,
            ByteBufCodecs.VAR_INT,Workpiece::points,ByteBufCodecs.VAR_INT,Workpiece::treatment,Workpiece::new);
    /** 旧存档里已淬火、回火和精磨的器坯都归到最后一个阶段。 */
    private static Workpiece read(String recipe,int stage,int points,int treatment){
        return new Workpiece(recipe,Math.min(stage,WorkshopItems.lastStage(recipe)),points,treatment);
    }
    public Workpiece{if(recipe==null||!recipe.matches("[a-z0-9_]{1,64}")||stage<0||stage>=WorkshopItems.STAGES.size()||points<0||points>1000000||treatment<0||treatment>2)
        throw new IllegalArgumentException("Invalid workpiece");}
    public Workpiece work(int amount,WorkshopRules rules){
        if(amount<1)throw new IllegalArgumentException("No forming work");
        if(stage>1||points>=rules.formingPoints(recipe))throw new IllegalStateException("Already formed");
        int n=(int)Math.min((long)points+amount,rules.formingPoints(recipe));
        return new Workpiece(recipe,n>=rules.shapeAt(recipe)?1:0,n,treatment);
    }
    /** 锤满成形点数，可以淬火；已经淬过的不算。 */
    public boolean formed(){return stage==1&&points==WorkshopRules.get().formingPoints(recipe);}
    public boolean quenched(){return stage>=2;}
    public Workpiece quench(int route){
        if(!formed())throw new IllegalStateException("Wrong workpiece stage");
        return new Workpiece(recipe,WorkshopItems.lastStage(recipe),points,route);
    }
}
