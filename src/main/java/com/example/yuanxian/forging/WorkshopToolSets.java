package com.example.yuanxian.forging;

import com.example.yuanxian.resources.BuiltinResources;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Material variants use normal DiggerItems, including their original action hooks and quality. */
public final class WorkshopToolSets {
    static final String RESOURCE = "data/yuanxian/forging/tool_sets.json";
    private static final String IMMORTAL = "data/yuanxian/forging/implement_tools.json";

    private WorkshopToolSets() {}

    record Material(String prefix, ForgedMaterialTier tier) {}

    private static class Materials {
        static final List<Material> AUTHORED = read(RESOURCE);
        static final List<Material> IMPLEMENTS = read(IMMORTAL);
    }

    static List<Material> materials() {
        var both = new ArrayList<>(Materials.AUTHORED);
        both.addAll(Materials.IMPLEMENTS);
        return List.copyOf(both);
    }

    static boolean hasImplementMaterial(String id) {
        return Materials.IMPLEMENTS.stream().anyMatch(material -> material.tier().ingot().toString().equals(id));
    }

    private static List<Material> read(String source) {
        try (var stream = BuiltinResources.open(source);
             var reader = new InputStreamReader(Objects.requireNonNull(stream, source),
                     StandardCharsets.UTF_8)) {
            var materials = new ArrayList<Material>();
            var prefixes = new HashSet<String>();
            for (var entry : JsonParser.parseReader(reader).getAsJsonArray()) {
                var row = entry.getAsJsonObject();
                String prefix = row.get("prefix").getAsString();
                if (!prefix.matches("[a-z0-9_]{1,48}") || !prefixes.add(prefix)) {
                    throw new IllegalArgumentException("Invalid forged tool prefix: " + prefix);
                }
                var vanilla = Tiers.valueOf(row.get("item_tier").getAsString().toUpperCase(Locale.ROOT));
                var ingot = ResourceLocation.parse(row.get("ingot").getAsString());
                float speed = row.get("base_speed").getAsFloat();
                int uses = row.has("durability") ? row.get("durability").getAsInt() : vanilla.getUses();
                var grade = MaterialGrades.forIngot(ingot.toString());
                if (grade != null) {
                    speed = grade.mine();
                    uses = grade.uses();
                }
                materials.add(new Material(prefix, new ForgedMaterialTier(vanilla, speed, uses, ingot)));
            }
            return List.copyOf(materials);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read forged tool sets " + source, e);
        }
    }

    public static List<DeferredItem<Item>> register(DeferredRegister.Items registry) {
        var items = new ArrayList<DeferredItem<Item>>();
        for (var material : materials()) {
            for (String kind : WorkshopRules.TOOL_KINDS) {
                String id = material.prefix() + "_" + kind;
                var craft = WorkshopRules.get().craft(id);
                if (!kind.equals(craft.kind()) || !craft.requires_pattern()
                        || !ForgingRules.get().recipe(id).orElseThrow().output().equals("yuanxian:" + id)) {
                    throw new IllegalArgumentException("Forged tool and workshop rules disagree: " + id);
                }
                items.add(registry.registerItem(id, props -> create(kind, material.tier(), props)));
            }
        }
        return List.copyOf(items);
    }

    static Item create(String kind, Tier tier, Item.Properties props) {
        return switch (kind) {
            case "pickaxe" -> new WorkshopTools.Pickaxe(tier, props.attributes(DiggerItem.createAttributes(tier,1,-2.8F)));
            case "axe" -> new WorkshopTools.Axe(tier, props.attributes(DiggerItem.createAttributes(tier,5,-3)));
            case "shovel" -> new WorkshopTools.Shovel(tier, props.attributes(DiggerItem.createAttributes(tier,1.5F,-3)));
            case "hoe" -> new WorkshopTools.Hoe(tier, props.attributes(DiggerItem.createAttributes(tier,-tier.getAttackDamageBonus(),0)));
            default -> throw new IllegalArgumentException("Unknown forged tool type: " + kind);
        };
    }

}
