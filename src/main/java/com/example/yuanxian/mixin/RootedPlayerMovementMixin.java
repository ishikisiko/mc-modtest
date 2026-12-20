package com.example.yuanxian.mixin;

import com.example.yuanxian.combat.foundation.ControlService;
import com.example.yuanxian.sect.SectLiftPlatform;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Resolve moving floors and movement constraints after the normal thread/invalid-coordinate checks. */
@Mixin(value = ServerGamePacketListenerImpl.class, remap = false)
public abstract class RootedPlayerMovementMixin {
    @Shadow public ServerPlayer player;
    @Unique private Vec3 yuanxian$emberTarget;
    @Unique private Vec3 yuanxian$floorShift;

    // Ordinal zero belongs to containsInvalidValues: leave that security check unchanged.
    @Redirect(method = "handleMovePlayer(Lnet/minecraft/network/protocol/game/ServerboundMovePlayerPacket;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/game/ServerboundMovePlayerPacket;getX(D)D",
                    ordinal = 1, remap = false), require = 1, allow = 1, remap = false)
    private double yuanxian$rootedX(ServerboundMovePlayerPacket packet, double fallback) {
        boolean ember = com.example.yuanxian.cultivation.fate.PhoenixRuntime.active(player);
        // The three coordinate reads belong to this same packet, in X/Y/Z order.
        yuanxian$floorShift = ember ? Vec3.ZERO : SectLiftPlatform.groundShift(player, packet);
        double x = ControlService.constrainPlayerX(player, packet.getX(fallback) + yuanxian$floorShift.x);
        if(!ember){yuanxian$emberTarget=null;return x;}
        yuanxian$emberTarget=com.example.yuanxian.cultivation.fate.PhoenixRuntime.constrainMovement(player,
                new Vec3(x,packet.getY(player.getY()),ControlService.constrainPlayerZ(player,packet.getZ(player.getZ()))));
        return yuanxian$emberTarget.x;
    }

    @Redirect(method = "handleMovePlayer(Lnet/minecraft/network/protocol/game/ServerboundMovePlayerPacket;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/game/ServerboundMovePlayerPacket;getZ(D)D",
                    ordinal = 1, remap = false), require = 1, allow = 1, remap = false)
    private double yuanxian$rootedZ(ServerboundMovePlayerPacket packet, double fallback) {
        if(com.example.yuanxian.cultivation.fate.PhoenixRuntime.active(player)&&yuanxian$emberTarget!=null)return yuanxian$emberTarget.z;
        return ControlService.constrainPlayerZ(player, packet.getZ(fallback) + yuanxian$floorShift.z);
    }

    @Redirect(method="handleMovePlayer(Lnet/minecraft/network/protocol/game/ServerboundMovePlayerPacket;)V",
            at=@At(value="INVOKE",target="Lnet/minecraft/network/protocol/game/ServerboundMovePlayerPacket;getY(D)D",ordinal=1,remap=false),require=1,allow=1,remap=false)
    private double yuanxian$emberY(ServerboundMovePlayerPacket packet,double fallback) {
        if(com.example.yuanxian.cultivation.fate.PhoenixRuntime.active(player)&&yuanxian$emberTarget!=null)return yuanxian$emberTarget.y;
        return packet.getY(fallback) + yuanxian$floorShift.y;
    }
    @Inject(method="handleMovePlayer",at=@At("TAIL"))
    private void yuanxian$correctEmberPrediction(ServerboundMovePlayerPacket packet,CallbackInfo ci) {
        if(!com.example.yuanxian.cultivation.fate.PhoenixRuntime.active(player)||!packet.hasPosition())return;
        var requested=new Vec3(packet.getX(player.getX()),packet.getY(player.getY()),packet.getZ(player.getZ()));
        if(requested.distanceToSqr(player.position())>1e-8)
            player.connection.teleport(player.getX(),player.getY(),player.getZ(),player.getYRot(),player.getXRot());
    }
}
