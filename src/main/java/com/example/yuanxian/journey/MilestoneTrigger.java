package com.example.yuanxian.journey;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;

/** 进度条件 {@code yuanxian:milestone}：亲手做成一件入门成品、加入宗门、向州城交单，或经某条路得到秘籍。 */
public final class MilestoneTrigger extends SimpleCriterionTrigger<MilestoneTrigger.Instance> {
    @Override
    public Codec<Instance> codec() {
        return Instance.CODEC;
    }

    public void trigger(ServerPlayer player, Event event) {
        trigger(player, instance -> instance.event() == event);
    }

    public enum Event implements StringRepresentable {
        FIRST_PICKAXE("first_pickaxe"),
        FIRST_PILL("first_pill"),
        FIRST_TALISMAN("first_talisman"),
        SECT_JOINED("sect_joined"),
        TOWN_ORDER("town_order"),
        MANUAL_BOUGHT("manual_bought"),
        MANUAL_SEARCHED("manual_searched"),
        MANUAL_ORDERED("manual_ordered"),
        MANUAL_AUCTIONED("manual_auctioned"),
        MANUAL_BORROWED("manual_borrowed"),
        MANUAL_TAUGHT("manual_taught"),
        MANUAL_ASSEMBLED("manual_assembled"),
        MANUAL_LOOTED("manual_looted");

        public static final Codec<Event> CODEC = StringRepresentable.fromEnum(Event::values);
        private final String id;

        Event(String id) {
            this.id = id;
        }

        @Override
        public String getSerializedName() {
            return id;
        }
    }

    public record Instance(Optional<ContextAwarePredicate> player, Event event)
            implements SimpleCriterionTrigger.SimpleInstance {
        public static final Codec<Instance> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player").forGetter(Instance::player),
                Event.CODEC.fieldOf("event").forGetter(Instance::event)
        ).apply(instance, Instance::new));
    }
}
