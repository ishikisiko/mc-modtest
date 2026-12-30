package com.example.yuanxian.combat.network;

import com.example.yuanxian.combat.SkillBindings;
import com.example.yuanxian.combat.elemental.ElementalCombos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** SIZE resets the skill keys; HAND changes the independent basic spell, never a castable slot. */
public record SkillBindingPayload(int slot,ResourceLocation technique) implements CustomPacketPayload {
    public static final int HAND = SkillBindings.SIZE + 1;
    public static final int DODGE = HAND + 1;
    public static final int GUARD = HAND + 2;
    public static final int BASIC_FORM = GUARD + 1;
    public static final Type<SkillBindingPayload> TYPE=new Type<>(ResourceLocation.parse("yuanxian:skill_binding"));
    public SkillBindingPayload {
        if(slot<0 || slot>BASIC_FORM || technique==null || technique.toString().length()>128
                || (slot == HAND && !technique.equals(SkillBindings.EMPTY) && !technique.equals(SkillBindings.AUTO)
                    && !ElementalCombos.books().contains(technique))
                || (slot==SkillBindings.SIZE && !technique.equals(SkillBindings.AUTO))
                || (slot>=2 && slot<SkillBindings.SIZE && technique.equals(SkillBindings.AUTO)))throw new IllegalArgumentException("Invalid binding request");
    }
    public static final StreamCodec<RegistryFriendlyByteBuf,SkillBindingPayload> STREAM_CODEC=StreamCodec.of(
            (b,p)->{b.writeByte(p.slot);b.writeResourceLocation(p.technique);},
            b->new SkillBindingPayload(b.readUnsignedByte(),ResourceLocation.parse(b.readUtf(128))));
    @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
}
