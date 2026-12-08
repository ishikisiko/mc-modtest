package com.example.yuanxian.client.citygate;

import com.example.yuanxian.citygate.CityGateContent;
import com.example.yuanxian.citygate.WinchEntity;
import com.example.yuanxian.manor.ManorContent;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid="yuanxian",value=Dist.CLIENT)
public final class WinchRenderer implements BlockEntityRenderer<WinchEntity> {
    private final BlockRenderDispatcher blocks;
    private final Block timber;
    private final Block iron;
    public WinchRenderer(BlockEntityRendererProvider.Context ctx){
        blocks=ctx.getBlockRenderDispatcher();
        timber=ManorContent.MATERIALS.get("manor_town_chestnut_frame").get();
        iron=ManorContent.MATERIALS.get("manor_town_forged_iron").get();
    }
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event){
        event.registerBlockEntityRenderer(CityGateContent.ENTITY.get(),WinchRenderer::new);
    }
    @Override public AABB getRenderBoundingBox(WinchEntity core){return new AABB(core.getBlockPos()).inflate(22,12,22);}
    @Override public int getViewDistance(){return 128;}

    private record Frame(PoseStack pose, MultiBufferSource buffers,int light,int overlay){}
    private void box(Frame f,Block mat,double x,double y,double z,double w,double h,double d){
        var p=f.pose;p.pushPose();p.translate(x-w/2,y,z-d/2);p.scale((float)w,(float)h,(float)d);
        blocks.renderSingleBlock(mat.defaultBlockState(),p,f.buffers,f.light,f.overlay);p.popPose();
    }
    private void wheel(Frame f,double x,double y,double z,double radius,float angle){
        var p=f.pose;p.pushPose();p.translate(x,y,z);p.mulPose(Axis.ZP.rotationDegrees(angle));
        for(int i=0;i<8;i++){
            p.pushPose();p.mulPose(Axis.ZP.rotationDegrees(i*45));
            box(f,iron,0,radius-.1,0,.88*radius,.18,.2);
            if(i%2==0)box(f,iron,0,0,0,.14,radius,.16);
            p.popPose();
        }
        box(f,iron,0,-.17,0,.34,.34,.46);p.popPose();
    }
    @Override public void render(WinchEntity core,float partial,PoseStack p,MultiBufferSource buffers,int light,int overlay){
        int span=core.span(),offset=core.offset();double half=span*.5;
        double progress=core.fraction(partial),travel=(half+.3)*(1-progress);
        float rotation=(float)(-progress*(half+.3)*105);
        p.pushPose();p.translate(.5,-2,.5);
        p.mulPose(Axis.YP.rotationDegrees(switch(core.front()){case NORTH->180;case EAST->90;case WEST->-90;default->0;}));
        Frame f=new Frame(p,buffers,light,overlay);double axle=WinchEntity.HEIGHT+1;
        for(int side:new int[]{-1,1}){
            double center=offset+side*(half/2+travel);
            int n=(int)Math.ceil(half);double board=(half+.10)/n;
            for(int i=0;i<n;i++)box(f,timber,
                    center+(i+.5-n*.5)*board,0,2+side*.025,board,WinchEntity.HEIGHT,.53);
            for(int h:new int[]{1,4,8}){
                box(f,iron,center,h,2,half+.12,.34,.65);
                for(int i=0;i<n;i++)box(f,iron,center+(i+.5-n*.5)*board,h+.07,2,.16,.17,.78);
            }
            box(f,iron,center-side*(half/2-.12),0,2,.22,WinchEntity.HEIGHT,.69);
            box(f,iron,center,WinchEntity.HEIGHT,2,.3,side<0?1.55:.47,.28);
            double trackEnd=offset+side*offset;
            wheel(f,trackEnd,axle,2,.53,rotation);
            box(f,iron,trackEnd,axle-.18,2.2,.35,.36,.95);
        }
        for(int side:new int[]{-1,1}){
            double y=axle+side*.57;
            box(f,iron,offset,y,2,offset*2,.12,.13);
            for(double x=.28+((progress*(half+.3)*side+20)% .6);x<offset*2;x+=.6)
                box(f,iron,x,y-.03,2,.23,.18,.17);
        }
        wheel(f,0,2.45,-.22,.88,rotation);wheel(f,0,axle,.17,.53,rotation);
        box(f,iron,0,axle-.14,1,.28,.28,2);
        for(int side:new int[]{-1,1})box(f,iron,side*.54,2.45,.17,.12,axle-2.45,.15);
        p.popPose();
    }
}
