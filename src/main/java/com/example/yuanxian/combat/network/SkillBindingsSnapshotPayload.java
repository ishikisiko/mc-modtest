package com.example.yuanxian.combat.network;

import com.example.yuanxian.combat.SkillBindings;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import java.util.*;

public record SkillBindingsSnapshotPayload(int entityId,ResourceLocation dimension,SkillBindings bindings,
                                           ResourceLocation handArt, ResourceLocation dodge,
                                           ResourceLocation guard, ResourceLocation basicForm) implements CustomPacketPayload {
    public SkillBindingsSnapshotPayload(int entityId, ResourceLocation dimension, SkillBindings bindings,
                                        ResourceLocation handArt, ResourceLocation dodge, ResourceLocation guard) {
        this(entityId, dimension, bindings, handArt, dodge, guard, SkillBindings.AUTO);
    }

    public SkillBindingsSnapshotPayload(int entityId, ResourceLocation dimension, SkillBindings bindings, ResourceLocation handArt) {
        this(entityId, dimension, bindings, handArt, SkillBindings.AUTO, SkillBindings.AUTO);
    }
    public static final Type<SkillBindingsSnapshotPayload> TYPE=new Type<>(ResourceLocation.parse("yuanxian:skill_bindings_snapshot"));
    public SkillBindingsSnapshotPayload {
        if(entityId<0 || dimension==null || dimension.toString().length()>128 || bindings==null
                || handArt==null || handArt.toString().length()>128 || dodge == null || guard == null
                || basicForm == null || basicForm.toString().length() > 128 || dodge.toString().length() > 128 || guard.toString().length() > 128) throw new IllegalArgumentException("Invalid binding owner");
    }
    public static final StreamCodec<RegistryFriendlyByteBuf,SkillBindingsSnapshotPayload> STREAM_CODEC=StreamCodec.of((b,p)->{
        b.writeVarInt(p.entityId);b.writeResourceLocation(p.dimension);p.bindings.slots().forEach(b::writeResourceLocation);
        b.writeResourceLocation(p.handArt);
        b.writeResourceLocation(p.dodge);
        b.writeResourceLocation(p.guard);
        b.writeResourceLocation(p.basicForm);
    },b->{
        int entity=b.readVarInt();var dimension=ResourceLocation.parse(b.readUtf(128));var slots=new ArrayList<ResourceLocation>(SkillBindings.SIZE);
        for(int i=0;i<SkillBindings.SIZE;i++)slots.add(ResourceLocation.parse(b.readUtf(128)));
        return new SkillBindingsSnapshotPayload(entity,dimension,new SkillBindings(slots),ResourceLocation.parse(b.readUtf(128)),
                ResourceLocation.parse(b.readUtf(128)), ResourceLocation.parse(b.readUtf(128)), ResourceLocation.parse(b.readUtf(128)));
    });
    @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
}
