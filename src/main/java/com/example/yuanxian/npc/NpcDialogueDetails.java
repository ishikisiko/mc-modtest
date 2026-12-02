package com.example.yuanxian.npc;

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
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Read-only snapshot of the cultivation profile and the NPC's current body. */
public record NpcDialogueDetails(List<String> attributes, List<String> techniques) {
    private static final int MAX_ATTRIBUTES = 16;
    private static final int MAX_TECHNIQUES = 512;
    private static final int MAX_ROW = 192;

    public NpcDialogueDetails {
        attributes = bounded(attributes, MAX_ATTRIBUTES);
        techniques = bounded(techniques, MAX_TECHNIQUES);
    }

    static NpcDialogueDetails capture(NpcEntity npc, PersonView person) {
        var attributes = new ArrayList<String>();
        StatsRuntime.assignedRealm(npc).ifPresent(r -> attributes.add(
                "修为　" + NpcDialogueText.of(WorldSimText.stage(ResourceLocation.parse(r.realmId()).getPath(), r.stage()))));
        attributes.add("气血　" + number(npc.getHealth()) + " / " + number(npc.getMaxHealth()));
        attributes.add("灵力　" + NpcCultivationRuntime.current(npc) + " / " + NpcCultivationRuntime.cap(npc));
        add(attributes, npc, "攻击力", Attributes.ATTACK_DAMAGE);
        add(attributes, npc, "肉身防御", ModStatsAttributes.BODY_DEFENSE);
        add(attributes, npc, "护甲", Attributes.ARMOR);
        add(attributes, npc, "护甲韧性", Attributes.ARMOR_TOUGHNESS);
        add(attributes, npc, "移动速度", Attributes.MOVEMENT_SPEED);

        var techniques = new ArrayList<String>();
        if (person != null && !person.techniqueName().isBlank()) techniques.add("主修　" + person.techniqueName());
        var profile = NpcSkillRuntime.profile(npc);
        for (var slot : HeartMethod.Slot.values()) {
            profile.equippedHeart(slot).ifPresent(id -> {
                String label = switch (slot) {
                    case SPIRIT -> "灵修心法";
                    case ATTACK -> "攻击心法";
                    case DEFENSE -> "防守心法";
                };
                techniques.add(label + "　" + techniqueName(npc, id));
            });
        }
        profile.learnedTechniques().entrySet().stream().sorted(java.util.Map.Entry.comparingByKey())
                .limit(MAX_TECHNIQUES - techniques.size()).forEach(entry -> {
                    var id = entry.getKey();
                    var name = techniqueName(npc, id);
                    long mastery = entry.getValue().masteryPoints();
                    techniques.add(name + (mastery > 0 ? "　熟练度 " + mastery : ""));
                });
        return new NpcDialogueDetails(attributes, techniques);
    }

    private static String techniqueName(NpcEntity npc, ResourceLocation id) {
        return ModCultivationRegistries.technique(npc.registryAccess(), id)
                .map(def -> NpcDialogueText.of(Component.translatableWithFallback(def.translationKey(), id.toString())))
                .orElse(id.toString());
    }

    private static void add(List<String> rows, NpcEntity npc, String label, Holder<Attribute> attribute) {
        if (npc.getAttributes().hasAttribute(attribute)) {
            rows.add(label + "　" + number(npc.getAttributeValue(attribute)));
        }
    }

    private static String number(double value) {
        return BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private static List<String> bounded(List<String> rows, int max) {
        if (rows.size() > max) throw new IllegalArgumentException("Too many NPC detail rows");
        return rows.stream().map(s -> s.length() <= MAX_ROW ? s :
                s.substring(0, Character.isHighSurrogate(s.charAt(MAX_ROW - 1)) ? MAX_ROW - 1 : MAX_ROW)).toList();
    }

    void write(FriendlyByteBuf buf) {
        writeRows(buf, attributes);
        writeRows(buf, techniques);
    }

    static NpcDialogueDetails read(FriendlyByteBuf buf) {
        return new NpcDialogueDetails(readRows(buf, MAX_ATTRIBUTES), readRows(buf, MAX_TECHNIQUES));
    }

    private static List<String> readRows(FriendlyByteBuf buf, int max) {
        int count = buf.readVarInt();
        if (count < 0 || count > max) throw new DecoderException("Invalid NPC detail row count: " + count);
        var rows = new ArrayList<String>(count);
        for (int i = 0; i < count; i++) rows.add(buf.readUtf(MAX_ROW));
        return rows;
    }

    private static void writeRows(FriendlyByteBuf buf, List<String> rows) {
        buf.writeVarInt(rows.size());
        for (String row : rows) buf.writeUtf(row, MAX_ROW);
    }
}
