package com.example.yuanxian.mixin;

import com.example.yuanxian.combat.foundation.ControlService;
import com.example.yuanxian.combat.runtime.AirMovement;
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
    @Shadow private boolean clientIsFloating;
    @Shadow private Vec3 awaitingPositionFromClient;
    @Unique private Vec3 yuanxian$motionTarget;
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
        yuanxian$motionTarget = null;
        if (!ember && !AirMovement.controlled(player)) return x;
        var point = new Vec3(x, packet.getY(player.getY()) + yuanxian$floorShift.y,
                ControlService.constrainPlayerZ(player, packet.getZ(player.getZ()) + yuanxian$floorShift.z));
        yuanxian$motionTarget = ember ? com.example.yuanxian.cultivation.fate.PhoenixRuntime.constrainMovement(player, point)
                : AirMovement.constrain(player, point);
        return yuanxian$motionTarget.x;
    }

    @Redirect(method = "handleMovePlayer(Lnet/minecraft/network/protocol/game/ServerboundMovePlayerPacket;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/game/ServerboundMovePlayerPacket;getZ(D)D",
                    ordinal = 1, remap = false), require = 1, allow = 1, remap = false)
    private double yuanxian$rootedZ(ServerboundMovePlayerPacket packet, double fallback) {
        if (yuanxian$motionTarget != null) return yuanxian$motionTarget.z;
        return ControlService.constrainPlayerZ(player, packet.getZ(fallback) + yuanxian$floorShift.z);
    }

    @Redirect(method="handleMovePlayer(Lnet/minecraft/network/protocol/game/ServerboundMovePlayerPacket;)V",
            at=@At(value="INVOKE",target="Lnet/minecraft/network/protocol/game/ServerboundMovePlayerPacket;getY(D)D",ordinal=1,remap=false),require=1,allow=1,remap=false)
    private double yuanxian$emberY(ServerboundMovePlayerPacket packet,double fallback) {
        if (yuanxian$motionTarget != null) return yuanxian$motionTarget.y;
        return packet.getY(fallback) + yuanxian$floorShift.y;
    }
    @Inject(method="handleMovePlayer",at=@At("TAIL"))
    private void yuanxian$correctEmberPrediction(ServerboundMovePlayerPacket packet,CallbackInfo ci) {
        // 在服务器下发御空速度时允许悬停，保留原版速度、碰撞和坐标检查。
        boolean air = AirMovement.controlled(player);
        if (air) clientIsFloating = false;
        if (!packet.hasPosition() || awaitingPositionFromClient != null
                || !air && !com.example.yuanxian.cultivation.fate.PhoenixRuntime.active(player)) return;
        var requested=new Vec3(packet.getX(player.getX()),packet.getY(player.getY()),packet.getZ(player.getZ()));
        if (requested.distanceToSqr(player.position()) > (air ? .04 : 1e-8))
            player.connection.teleport(player.getX(),player.getY(),player.getZ(),player.getYRot(),player.getXRot());
    }
}
