package com.example.yuanxian.combat.network;
import com.example.yuanxian.combat.*;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class SkillBindingsPayloadTest {
    private static ResourceLocation id(String s){return ResourceLocation.parse("yuanxian:"+s);}
    private static RegistryFriendlyByteBuf buffer(){return new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY,ConnectionType.NEOFORGE);}
    @Test void boundedAssignmentSnapshotAndInputRoundTrip() {
        var b=buffer();try {
            var edit=new SkillBindingPayload(6,id("jianqi_jue"));SkillBindingPayload.STREAM_CODEC.encode(b,edit);assertEquals(edit,SkillBindingPayload.STREAM_CODEC.decode(b));
            var hand = new SkillBindingPayload(SkillBindingPayload.HAND, id("linghuo_shu"));
            SkillBindingPayload.STREAM_CODEC.encode(b,hand);
            assertEquals(hand,SkillBindingPayload.STREAM_CODEC.decode(b));
            var dodge = new SkillBindingPayload(SkillBindingPayload.DODGE, id("liuyun_bu"));
            var guard = new SkillBindingPayload(SkillBindingPayload.GUARD, id("jingang_zhang"));
            for (var binding : java.util.List.of(dodge, guard)) {
                SkillBindingPayload.STREAM_CODEC.encode(b, binding);
                assertEquals(binding, SkillBindingPayload.STREAM_CODEC.decode(b));
            }
            for (var key : DefenseInput.Key.values()) {
                var intent = new DefenseInput(key);
                DefenseInput.STREAM_CODEC.encode(b, intent);
                assertEquals(intent, DefenseInput.STREAM_CODEC.decode(b));
            }
            var snapshot = new SkillBindingsSnapshotPayload(8, id("dim"), SkillBindings.defaults().with(6, edit.technique()),
                    hand.technique(), dodge.technique(), guard.technique());
            SkillBindingsSnapshotPayload.STREAM_CODEC.encode(b,snapshot);assertEquals(snapshot,SkillBindingsSnapshotPayload.STREAM_CODEC.decode(b));
            for(var direction:DodgeDirection.values())for(int slot=0;slot<SkillBindings.SIZE;slot++){
                var input=new BoundSkillIntentPayload(slot,direction);BoundSkillIntentPayload.STREAM_CODEC.encode(b,input);assertEquals(input,BoundSkillIntentPayload.STREAM_CODEC.decode(b));
            }
            assertEquals(0,b.readableBytes());
        }finally{b.release();}
    }
    @Test void rejectsMalformedWireSlotsIdsAndDirections() {
        var b=buffer();try {
            b.writeByte(7);b.writeResourceLocation(id("jianqi_jue"));assertThrows(IllegalArgumentException.class,()->SkillBindingPayload.STREAM_CODEC.decode(b));b.clear();
            b.writeByte(1);b.writeUtf("yuanxian:"+"a".repeat(129));assertThrows(Exception.class,()->SkillBindingPayload.STREAM_CODEC.decode(b));b.clear();
            b.writeByte(SkillBindings.SIZE);b.writeByte(0);assertThrows(IllegalArgumentException.class,()->BoundSkillIntentPayload.STREAM_CODEC.decode(b));b.clear();
            b.writeByte(1);b.writeByte(127);assertThrows(IllegalArgumentException.class,()->BoundSkillIntentPayload.STREAM_CODEC.decode(b));
        }finally{b.release();}
        assertThrows(IllegalArgumentException.class,()->new SkillBindingPayload(3,SkillBindings.AUTO));
        assertThrows(IllegalArgumentException.class,()->new SkillBindingPayload(SkillBindings.SIZE,id("jianqi_jue")));
    }
}
