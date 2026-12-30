package com.example.yuanxian.cultivation.fate;

import com.example.yuanxian.combat.SkillBindings;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/** 玩家只保留剑灵的灵力和传授过的招式。离线不推进攻击，也不会重置灵力。 */
public record SwordBond(int power, List<ResourceLocation> lessons) {
    public static final int SLOTS = 3;
    public static final int MAX_POWER = 10000;
    public static final SwordBond EMPTY = new SwordBond(0, Collections.nCopies(SLOTS, SkillBindings.EMPTY));
    public static final Codec<SwordBond> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0, MAX_POWER).fieldOf("power").forGetter(SwordBond::power),
            ResourceLocation.CODEC.listOf(SLOTS, SLOTS).fieldOf("lessons").forGetter(SwordBond::lessons)
    ).apply(i, SwordBond::new));

    public SwordBond {
        lessons = List.copyOf(lessons);
        var known = lessons.stream().filter(id -> !id.equals(SkillBindings.EMPTY)).toList();
        if (power < 0 || power > MAX_POWER || lessons.size() != SLOTS || known.stream().distinct().count() != known.size())
            throw new IllegalArgumentException("剑灵的灵力或传法记录无效");
    }

    public SwordBond charged(int amount, int capacity) {
        int next = Math.min(capacity, power + amount);
        if (amount < 0 || power >= next) return this;
        return new SwordBond(next, lessons);
    }

    public SwordBond spend(int amount) {
        if (amount <= 0 || amount > power) throw new IllegalArgumentException("剑灵灵力不足");
        return new SwordBond(power - amount, lessons);
    }

    /** 改授同一门剑法时移动原有的格子，招式冷却仍按剑与功法记录。 */
    public SwordBond teach(int slot, int unlocked, ResourceLocation id) {
        if (slot < 0 || slot >= unlocked || unlocked > SLOTS) throw new IllegalArgumentException("传法栏未解锁");
        if (lessons.get(slot).equals(id)) return this;
        var next = new ArrayList<>(lessons);
        int old = next.indexOf(id);
        if (old >= 0) next.set(old, SkillBindings.EMPTY);
        next.set(slot, id);
        return new SwordBond(power, next);
    }
}
