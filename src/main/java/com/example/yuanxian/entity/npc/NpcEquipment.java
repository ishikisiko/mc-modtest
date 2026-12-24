package com.example.yuanxian.entity.npc;

import com.example.yuanxian.aptitude.AptitudeRuntime;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.equipment.immortal.ImmortalEquipmentCatalogue;
import com.example.yuanxian.forging.MaterialGrades;
import com.example.yuanxian.sim.cultivation.NpcHeartLoadout;
import com.example.yuanxian.sim.runtime.WorldSimRuntime;
import com.example.yuanxian.stats.RealmKey;
import com.example.yuanxian.stats.StatsRules;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.component.Unbreakable;

/** 由炼器材阶与防具目录派生，不在化身或命簿中另存一套数值。 */
public final class NpcEquipment {
    public static final String FIXED_LOADOUT = "yuanxian_fixed_loadout";
    private static final List<String> FAMILIES = List.of("sword", "spear", "fist");
    private record Grade(int realm, int rank) {}
    private record Loadout(Map<EquipmentSlot, ResourceLocation> armor, Map<String, ResourceLocation> weapons) {}
    private static final Map<Grade, Loadout> LOADOUTS = MaterialGrades.all().stream().collect(
            Collectors.toUnmodifiableMap(g -> new Grade(g.realm(), g.rank()), NpcEquipment::loadout));

    private NpcEquipment() {}

    private static Loadout loadout(MaterialGrades.Grade grade) {
        var set = ImmortalEquipmentCatalogue.sets().stream().filter(s -> s.id().equals(grade.set())).findFirst().orElseThrow();
        var slots = new EnumMap<EquipmentSlot, ResourceLocation>(EquipmentSlot.class);
        for (var piece : set.armor()) slots.put(piece.type().getSlot(), piece.id());
        var weapons = FAMILIES.stream().collect(Collectors.toUnmodifiableMap(Function.identity(), family ->
                ResourceLocation.fromNamespaceAndPath("yuanxian", grade.set() + "_" + (family.equals("fist") ? "gauntlet" : family))));
        return new Loadout(Map.copyOf(slots), weapons);
    }

    static String family(NpcEntity npc) {
        String attack = npc.isLedgerAvatar()
                ? WorldSimRuntime.sim().flatMap(sim -> sim.npcHearts(npc.ledgerPersonId())).map(NpcHeartLoadout::attack).orElse("")
                : NpcSkillRuntime.get(npc).attack();
        if (!attack.isEmpty()) {
            var id = npc.isLedgerAvatar() ? ResourceLocation.fromNamespaceAndPath("yuanxian", attack) : ResourceLocation.parse(attack);
            var trained = ModCultivationRegistries.technique(npc.registryAccess(), id)
                    .flatMap(t -> t.school()).flatMap(key -> ModCultivationRegistries.school(npc.registryAccess(), key))
                    .flatMap(school -> school.weaponFamily()).filter(FAMILIES::contains);
            if (trained.isPresent()) return trained.get();
        }
        String best = FAMILIES.getFirst();
        int highest = -1;
        for (String family : FAMILIES) {
            int score = AptitudeRuntime.score(npc, family);
            if (score > highest) {
                best = family;
                highest = score;
            }
        }
        return best;
    }

    static void equip(NpcEntity npc, RealmKey key, int rank) {
        int realm = Math.max(0, StatsRules.bundled().definition(key).order());
        var set = LOADOUTS.get(new Grade(realm, rank));
        set.armor().forEach((slot, id) -> wear(npc, slot, id));
        wear(npc, EquipmentSlot.MAINHAND, set.weapons().get(family(npc)));
        npc.combatInitialized = true;
    }

    private static void wear(NpcEntity npc, EquipmentSlot slot, ResourceLocation id) {
        var item = BuiltInRegistries.ITEM.getOptional(id).orElseThrow(() -> new IllegalStateException("缺少修士装备 " + id));
        npc.setDropChance(slot, 0);
        var worn = npc.getItemBySlot(slot);
        if (worn.is(item) && worn.has(DataComponents.UNBREAKABLE)) return;
        var stack = item.getDefaultInstance();
        stack.set(DataComponents.UNBREAKABLE, new Unbreakable(false));
        npc.setItemSlot(slot, stack);
    }
}
