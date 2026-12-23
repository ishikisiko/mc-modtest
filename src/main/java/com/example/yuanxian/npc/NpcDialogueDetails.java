package com.example.yuanxian.npc;

import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.cultivation.TechniqueProgress;
import com.example.yuanxian.cultivation.data.HeartMethod;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.entity.npc.NpcCultivationRuntime;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.entity.npc.NpcSkillRuntime;
import com.example.yuanxian.sim.PersonView;
import com.example.yuanxian.sim.runtime.WorldSimText;
import com.example.yuanxian.stats.runtime.ModStatsAttributes;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import io.netty.handler.codec.DecoderException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.core.Holder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Only the observed NPC's state crosses the wire. Technique definitions are already synchronized. */
public record NpcDialogueDetails(List<Stat> attributes, List<Technique> techniques, ResourceLocation realm) {
    private static final int MAX_ATTRIBUTES = 16;
    private static final int MAX_TECHNIQUES = 512;
    private static final int MAX_TEXT = 192;

    /** A negative fraction means a plain value without a progress bar. */
    public record Stat(String label, String value, float fraction) {
        public Stat(String label, String value) { this(label, value, -1); }
        public Stat {
            if (!Float.isFinite(fraction) || (fraction != -1 && (fraction < 0 || fraction > 1)))
                throw new IllegalArgumentException("Invalid NPC gauge");
        }
    }

    /** A ledger specialty may not yet be in the avatar's learned set. Never invent mastery for it. */
    public record Technique(ResourceLocation id, String name, boolean primary,
                            Optional<HeartMethod.Slot> equipped, Optional<Long> mastery) {
        public Technique {
            if (mastery.isPresent() && mastery.get() < 0) throw new IllegalArgumentException("Negative NPC mastery");
        }
    }

    public NpcDialogueDetails {
        if (attributes.size() > MAX_ATTRIBUTES || techniques.size() > MAX_TECHNIQUES)
            throw new IllegalArgumentException("Too many NPC detail rows");
        attributes = List.copyOf(attributes);
        techniques = List.copyOf(techniques);
    }

    static NpcDialogueDetails capture(NpcEntity npc, PersonView person) {
        var attributes = new ArrayList<Stat>();
        StatsRuntime.assignedRealm(npc).ifPresent(r -> attributes.add(new Stat("修为",
                NpcDialogueText.of(WorldSimText.stage(ResourceLocation.parse(r.realmId()).getPath(), r.stage())))));
        attributes.add(new Stat("气血", number(npc.getHealth()) + " / " + number(npc.getMaxHealth()),
                fraction(npc.getHealth(), npc.getMaxHealth())));
        long current = NpcCultivationRuntime.current(npc), cap = NpcCultivationRuntime.cap(npc);
        attributes.add(new Stat("灵力", current + " / " + cap, fraction(current, cap)));
        add(attributes, npc, "攻击力", Attributes.ATTACK_DAMAGE);
        add(attributes, npc, "肉身防御", ModStatsAttributes.BODY_DEFENSE);
        add(attributes, npc, "护甲", Attributes.ARMOR);
        add(attributes, npc, "护甲韧性", Attributes.ARMOR_TOUGHNESS);
        add(attributes, npc, "移动速度", Attributes.MOVEMENT_SPEED);

        var profile = NpcSkillRuntime.profile(npc);
        ResourceLocation primary = person == null || person.techniqueId().isBlank() ? null
                : ResourceLocation.fromNamespaceAndPath("yuanxian", person.techniqueId());
        var techniques = techniques(profile, primary, id -> {
            String fallback = id.equals(primary) ? person.techniqueName() : id.toString();
            return ModCultivationRegistries.technique(npc.registryAccess(), id)
                    .map(def -> NpcDialogueText.of(Component.translatableWithFallback(def.translationKey(), fallback)))
                    .orElse(fallback);
        });
        return new NpcDialogueDetails(attributes, techniques, profile.realmId());
    }

    static List<Technique> techniques(CultivationProfile profile, ResourceLocation primary,
                                      Function<ResourceLocation, String> name) {
        var slots = new LinkedHashMap<ResourceLocation, HeartMethod.Slot>();
        if (primary != null) slots.put(primary, null);
        for (var slot : HeartMethod.Slot.values()) {
            profile.equippedHeart(slot).ifPresent(id -> slots.put(id, slot));
        }
        profile.learnedTechniques().keySet().stream().sorted().forEach(id -> slots.putIfAbsent(id, null));
        return slots.keySet().stream().limit(MAX_TECHNIQUES).map(id -> new Technique(id, name.apply(id),
                id.equals(primary), Optional.ofNullable(slots.get(id)),
                Optional.ofNullable(profile.learnedTechniques().get(id)).map(TechniqueProgress::masteryPoints))).toList();
    }

    private static float fraction(double current, double cap) {
        return cap <= 0 ? 0 : (float) Math.clamp(current / cap, 0, 1);
    }

    private static void add(List<Stat> rows, NpcEntity npc, String label, Holder<Attribute> attribute) {
        if (npc.getAttributes().hasAttribute(attribute))
            rows.add(new Stat(label, number(npc.getAttributeValue(attribute))));
    }

    private static String number(double value) {
        return BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    void write(FriendlyByteBuf buf) {
        buf.writeVarInt(attributes.size());
        for (var row : attributes) {
            buf.writeUtf(row.label(), MAX_TEXT);
            buf.writeUtf(row.value(), MAX_TEXT);
            buf.writeFloat(row.fraction());
        }
        buf.writeVarInt(techniques.size());
        for (var row : techniques) {
            buf.writeUtf(row.id().toString(), MAX_TEXT);
            buf.writeUtf(row.name(), MAX_TEXT);
            buf.writeBoolean(row.primary());
            buf.writeByte(row.equipped().map(Enum::ordinal).orElse(-1));
            buf.writeOptional(row.mastery(), FriendlyByteBuf::writeVarLong);
        }
        buf.writeUtf(realm.toString(), MAX_TEXT);
    }

    static NpcDialogueDetails read(FriendlyByteBuf buf) {
        int count = count(buf, MAX_ATTRIBUTES);
        var stats = new ArrayList<Stat>(count);
        for (int i = 0; i < count; i++) {
            String label = buf.readUtf(MAX_TEXT), value = buf.readUtf(MAX_TEXT);
            float fraction = buf.readFloat();
            stats.add(new Stat(label, value, fraction));
        }
        count = count(buf, MAX_TECHNIQUES);
        var techniques = new ArrayList<Technique>(count);
        var slots = HeartMethod.Slot.values();
        for (int i = 0; i < count; i++) {
            var id = ResourceLocation.parse(buf.readUtf(MAX_TEXT));
            String name = buf.readUtf(MAX_TEXT);
            boolean primary = buf.readBoolean();
            int slot = buf.readByte();
            if (slot < -1 || slot >= slots.length) throw new DecoderException("Invalid NPC heart slot");
            techniques.add(new Technique(id, name, primary, slot < 0 ? Optional.empty() : Optional.of(slots[slot]),
                    buf.readOptional(FriendlyByteBuf::readVarLong)));
        }
        return new NpcDialogueDetails(stats, techniques, ResourceLocation.parse(buf.readUtf(MAX_TEXT)));
    }

    private static int count(FriendlyByteBuf buf, int max) {
        int count = buf.readVarInt();
        if (count < 0 || count > max) throw new DecoderException("Invalid NPC detail row count: " + count);
        return count;
    }
}
