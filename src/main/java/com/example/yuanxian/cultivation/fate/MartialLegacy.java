package com.example.yuanxian.cultivation.fate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/** 战影只有外观副本，不持有背包、物品容器或可领取的装备。 */
public record MartialLegacy(List<Warrior> warriors, boolean received, int known, Form selected) {
    public enum Form {
        WOLF("狼形", "侧扑后连续挥爪两次。", ""),
        TIGER("虎形", "向前跃起，落地引发雷震。", "雷角山君撞柱低头时，用拳套击中雷角。"),
        APE("猿形", "双拳砸地，大幅削减周围敌人的韧性。", "背碑石猿落碑后，用拳套击中背部榫窝。"),
        DRAGON("螭形", "卷起水流，将前方敌人拉到身前。", "回潮螭退潮时，用拳套击中外露的鳃。");

        public final String title, effect, requirement;
        Form(String title, String effect, String requirement) {
            this.title = title;
            this.effect = effect;
            this.requirement = requirement;
        }
        public int bit() { return 1 << ordinal(); }
        public boolean known(int mask) { return (mask & bit()) != 0; }
    }

    public static final int STAGES = 5;

    public record Warrior(int stage, List<ItemStack> equipment) {
        public static final List<EquipmentSlot> SLOTS = List.of(EquipmentSlot.MAINHAND, EquipmentSlot.HEAD,
                EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
        public static final Codec<Warrior> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, STAGES - 1).fieldOf("stage").forGetter(Warrior::stage),
                ItemStack.OPTIONAL_CODEC.listOf(SLOTS.size(), SLOTS.size()).fieldOf("equipment").forGetter(Warrior::equipment)
        ).apply(i, Warrior::new));

        public Warrior {
            if (stage < 0 || stage >= STAGES || equipment.size() != SLOTS.size() || equipment.getFirst().isEmpty())
                throw new IllegalArgumentException("无效的点将幡记录");
            equipment = equipment.stream().map(ItemStack::copy).toList();
        }

        @Override public List<ItemStack> equipment() { return equipment.stream().map(ItemStack::copy).toList(); }

        static Warrior capture(ServerPlayer player, int stage) {
            return new Warrior(stage, SLOTS.stream().map(player::getItemBySlot).map(Warrior::appearance).toList());
        }

        private static ItemStack appearance(ItemStack source) {
            if (source.isEmpty()) return ItemStack.EMPTY;
            var copy = new ItemStack(source.getItem());
            copy.set(DataComponents.DYED_COLOR, source.get(DataComponents.DYED_COLOR));
            copy.set(DataComponents.TRIM, source.get(DataComponents.TRIM));
            copy.set(DataComponents.CUSTOM_MODEL_DATA, source.get(DataComponents.CUSTOM_MODEL_DATA));
            if (source.hasFoil()) copy.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            return copy;
        }
    }

    public static final MartialLegacy EMPTY = new MartialLegacy(List.of(), false, Form.WOLF.bit(), Form.WOLF);
    private static final int MASK = (1 << Form.values().length) - 1;
    public static final Codec<MartialLegacy> CODEC = RecordCodecBuilder.create(i -> i.group(
            Warrior.CODEC.listOf(0, STAGES).fieldOf("warriors").forGetter(MartialLegacy::warriors),
            Codec.BOOL.fieldOf("received").forGetter(MartialLegacy::received),
            Codec.intRange(1, MASK).fieldOf("known").forGetter(MartialLegacy::known),
            Codec.intRange(0, Form.values().length - 1).xmap(n -> Form.values()[n], Form::ordinal)
                    .fieldOf("selected").forGetter(MartialLegacy::selected)
    ).apply(i, MartialLegacy::new));

    public MartialLegacy {
        warriors = List.copyOf(warriors);
        if (!Form.WOLF.known(known) || !selected.known(known) || (known >> Form.values().length) != 0
                || warriors.stream().map(Warrior::stage).distinct().count() != warriors.size())
            throw new IllegalArgumentException("无效的战影或拳形");
    }

    public int stages() {
        int mask = 0;
        for (var warrior : warriors) mask |= 1 << warrior.stage();
        return mask;
    }

    public boolean canRecord(int stage, int defeated) {
        return stage >= 0 && stage < STAGES && defeated >= stage && (stages() & (1 << stage)) == 0;
    }

    public MartialLegacy record(Warrior warrior) {
        if (!canRecord(warrior.stage, warrior.stage)) return this;
        var next = new ArrayList<>(warriors);
        next.add(warrior);
        next.sort(Comparator.comparingInt(Warrior::stage));
        return new MartialLegacy(next, received, known, selected);
    }

    public MartialLegacy claimed() { return new MartialLegacy(warriors, true, known, selected); }
    public MartialLegacy learn(Form form) {
        return form.known(known) ? this : new MartialLegacy(warriors, received, known | form.bit(), form);
    }
    public MartialLegacy select(Form form) {
        return !form.known(known) || form == selected ? this : new MartialLegacy(warriors, received, known, form);
    }
}
