package com.example.yuanxian.combat.network;

import com.example.yuanxian.combat.runtime.CombatDodgeService;
import com.example.yuanxian.combat.runtime.CombatGuardService;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** 仅续报按键状态；不含时间、资源、功法或命中信息。 */
public record DefenseInput(Key key) implements CustomPacketPayload {
    public enum Key { GUARD_DOWN, GUARD_HELD, GUARD_UP, DODGE_HELD, DODGE_UP }
    public static final Type<DefenseInput> TYPE = new Type<>(ResourceLocation.parse("yuanxian:defense_input"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DefenseInput> STREAM_CODEC =
            StreamCodec.of((buf, value) -> buf.writeEnum(value.key), buf -> new DefenseInput(buf.readEnum(Key.class)));

    public void handle(ServerPlayer player) {
        switch (key) {
            case GUARD_DOWN -> CombatGuardService.press(player);
            case GUARD_HELD -> CombatGuardService.renew(player);
            case GUARD_UP -> CombatGuardService.clear(player.getUUID());
            case DODGE_HELD -> CombatDodgeService.hold(player, true);
            case DODGE_UP -> CombatDodgeService.hold(player, false);
        }
    }

    @Override public Type<DefenseInput> type() { return TYPE; }
}
