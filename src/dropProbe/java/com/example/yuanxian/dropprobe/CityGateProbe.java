package com.example.yuanxian.dropprobe;

import com.example.yuanxian.citygate.WinchEntity;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** 验收包在新世界已生成的绞盘上调用正常使用入口；不进入发行 JAR。 */
final class CityGateProbe {
    static void register(){NeoForge.EVENT_BUS.addListener(CityGateProbe::commands);}
    private static void commands(RegisterCommandsEvent event){
        event.getDispatcher().register(Commands.literal("city_gate_probe").requires(s->s.hasPermission(4))
            .then(Commands.argument("pos",BlockPosArgument.blockPos()).executes(ctx->{
                var level=ctx.getSource().getLevel();var pos=BlockPosArgument.getLoadedBlockPos(ctx,"pos");
                if(!(level.getBlockEntity(pos) instanceof WinchEntity))return 0;
                var player=FakePlayerFactory.getMinecraft(level);
                var result=level.getBlockState(pos).useWithoutItem(level,player,new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false));
                ctx.getSource().sendSuccess(()->Component.literal("gate used "+result.consumesAction()),false);
                return result.consumesAction()?1:0;
            })));
    }
    private CityGateProbe(){}
}
