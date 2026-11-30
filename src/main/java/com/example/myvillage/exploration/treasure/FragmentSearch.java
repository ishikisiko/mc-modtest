package com.example.myvillage.exploration.treasure;

import com.example.myvillage.cultivation.CultivationAttachments;
import com.example.myvillage.cultivation.data.TechniqueDefinition;
import com.example.myvillage.cultivation.technique.HeartTechniques;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.player.Player;

public record FragmentSearch(Focus focus, int misses) {
    public static final Codec<FragmentSearch> CODEC = RecordCodecBuilder.create(b -> b.group(
            StringRepresentable.fromEnum(Focus::values).fieldOf("focus").forGetter(FragmentSearch::focus),
            Codec.intRange(0,100).fieldOf("misses").forGetter(FragmentSearch::misses)
    ).apply(b, FragmentSearch::new));
    public static final FragmentSearch EMPTY = new FragmentSearch(Focus.ANY, 0);
    public static FragmentSearch of(Player player) { return player.getData(CultivationAttachments.FRAGMENT_SEARCH.get()); }
    public void save(Player player) { player.setData(CultivationAttachments.FRAGMENT_SEARCH.get(), this); }

    public enum Focus implements StringRepresentable {
        ANY("any","不限"), SWORD("sword","剑修"), SPEAR("spear","枪修"), FIST("fist","拳掌"),
        METAL("metal_arts","金法"), WOOD("wood_arts","木法"), WATER("water_arts","水法"),
        FIRE("fire_arts","火法"), EARTH("earth_arts","土法");

        private final String id, title;
        Focus(String id, String title) { this.id = id; this.title = title; }
        @Override public String getSerializedName() { return id; }
        public String title() { return title; }

        public boolean matches(TechniqueDefinition technique) {
            if (this == ANY) return true;
            if (technique.school().isPresent())
                return technique.school().get().equals(ResourceLocation.fromNamespaceAndPath("yuanxian", id));
            var weapon = HeartTechniques.method(technique).map(h -> h.direction()).filter(d -> d.weapon());
            if (weapon.isPresent()) return weapon.get().getSerializedName().equals(id);
            return technique.elements().stream().anyMatch(e -> e.getNamespace().equals("yuanxian") && id.equals(e.getPath() + "_arts"));
        }
    }
}
