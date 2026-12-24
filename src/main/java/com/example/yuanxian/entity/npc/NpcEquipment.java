package com.example.yuanxian.entity.npc;

import com.example.yuanxian.equipment.immortal.ImmortalEquipmentCatalogue;
import com.example.yuanxian.forging.MaterialGrades;
import com.example.yuanxian.stats.RealmKey;
import com.example.yuanxian.stats.StatsRules;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.component.Unbreakable;

/** 由炼器材阶与防具目录派生，不在化身或命簿中另存一套数值。 */
public final class NpcEquipment {
    public static final String FIXED_LOADOUT = "yuanxian_fixed_loadout";
    private static final List<Loadout> LOADOUTS = MaterialGrades.all().stream().map(NpcEquipment::loadout).toList();
    private record Loadout(int realm, int rank, Map<EquipmentSlot, ResourceLocation> slots) {}

    private NpcEquipment() {}

    private static Loadout loadout(MaterialGrades.Grade grade) {
        var set = ImmortalEquipmentCatalogue.sets().stream().filter(s -> s.id().equals(grade.set())).findFirst().orElseThrow();
        var slots = new EnumMap<EquipmentSlot, ResourceLocation>(EquipmentSlot.class);
        for (var piece : set.armor()) slots.put(piece.type().getSlot(), piece.id());
        slots.put(EquipmentSlot.MAINHAND, ResourceLocation.fromNamespaceAndPath("yuanxian", grade.set() + "_sword"));
        return new Loadout(grade.realm(), grade.rank(), Map.copyOf(slots));
    }

    static void equip(NpcEntity npc, RealmKey key, int rank) {
        int realm = Math.max(0, StatsRules.bundled().definition(key).order());
        var set = LOADOUTS.stream().filter(s -> s.realm() == realm && s.rank() == rank).findFirst().orElseThrow();
        set.slots().forEach((slot, id) -> {
            var item = BuiltInRegistries.ITEM.getOptional(id).orElseThrow(() -> new IllegalStateException("缺少修士装备 " + id));
            var worn = npc.getItemBySlot(slot);
            if (worn.is(item) && worn.has(DataComponents.UNBREAKABLE)) return;
            var stack = item.getDefaultInstance();
            stack.set(DataComponents.UNBREAKABLE, new Unbreakable(false));
            npc.setItemSlot(slot, stack);
            npc.setDropChance(slot, 0);
        });
        npc.combatInitialized = true;
    }
}
