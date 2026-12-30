package com.example.yuanxian.cultivation.fate;

import com.example.yuanxian.cultivation.CultivationAttachments;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** 角色专属的一次性物资、伴生装备、战影、拳形与奖励箱判定。 */
public record FateExtras(int weapon, boolean received, Optional<UUID> sword, int form, List<String> victories,
                         Set<String> examinedCaches, MartialLegacy martial, SwordBond bond) {
    public static final FateExtras EMPTY = new FateExtras(-1, false, Optional.empty(), 0, List.of(), Set.of(), MartialLegacy.EMPTY, SwordBond.EMPTY);
    private static final Codec<Set<String>> CACHES = Codec.STRING.listOf().xmap(Set::copyOf, s -> s.stream().sorted().toList());
    public static final Codec<FateExtras> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(-1, 5).optionalFieldOf("weapon",-1).forGetter(FateExtras::weapon),
            Codec.BOOL.optionalFieldOf("received",false).forGetter(FateExtras::received),
            UUIDUtil.CODEC.optionalFieldOf("sword").forGetter(FateExtras::sword),
            Codec.intRange(0, 4).optionalFieldOf("form",0).forGetter(FateExtras::form),
            Codec.STRING.listOf().optionalFieldOf("victories",List.of()).forGetter(FateExtras::victories),
            CACHES.optionalFieldOf("examined_caches",Set.of()).forGetter(FateExtras::examinedCaches),
            MartialLegacy.CODEC.optionalFieldOf("martial", MartialLegacy.EMPTY).forGetter(FateExtras::martial),
            SwordBond.CODEC.optionalFieldOf("sword_bond", SwordBond.EMPTY).forGetter(FateExtras::bond)
    ).apply(i,FateExtras::new));

    public FateExtras { victories = List.copyOf(victories); examinedCaches = Set.copyOf(examinedCaches); }
    public static FateExtras of(ServerPlayer player) { return player.getData(CultivationAttachments.FATE_EXTRAS.get()); }
    public FateExtras choose(int choice) {
        return received || weapon == choice ? this : new FateExtras(choice,false,sword,form,victories,examinedCaches,martial,bond);
    }
    public FateExtras redeemed() { return new FateExtras(weapon,true,sword,form,victories,examinedCaches,martial,bond); }
    public FateExtras withSword(UUID id) {
        int capacity = FateReworkRules.get().stages().get(form).capacity();
        return new FateExtras(weapon,received,Optional.of(id),form,victories,examinedCaches,martial,bond.charged(capacity, capacity));
    }
    public FateExtras withBond(SwordBond next) {
        return new FateExtras(weapon,received,sword,form,victories,examinedCaches,martial,next);
    }
    public FateExtras withMartial(MartialLegacy next) {
        return new FateExtras(weapon,received,sword,form,victories,examinedCaches,next,bond);
    }
    public FateExtras withVictory(int next, String description) {
        if (next <= form) return this;
        var history = new java.util.ArrayList<>(victories);
        history.add(description);
        int capacity = FateReworkRules.get().stages().get(next).capacity();
        return new FateExtras(weapon,received,sword,next,history,examinedCaches,martial,bond.charged(capacity, capacity));
    }
    public FateExtras examined(Set<String> keys) {
        var next = new HashSet<>(examinedCaches); next.addAll(keys);
        return new FateExtras(weapon,received,sword,form,victories,next,martial,bond);
    }
}
