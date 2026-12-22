package com.example.yuanxian.story.craft;

import com.example.yuanxian.sim.runtime.commerce.CommerceInventory;
import com.example.yuanxian.story.StoryDefinition.Reward;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** The declaration order also defines the three saved progress bits and journal rows. */
public enum FirstCraft {
    PICKAXE("forged_pickaxe", "第一把玄铁镐"),
    PILL("pill_huiling", "第一炉回灵丹"),
    TALISMAN("talisman_snare", "第一张镇步符");

    public static final String FORMULA = "huiling";
    private static final String RESOURCE = "/data/yuanxian/story/first_crafts.json";
    private static final Map<FirstCraft, List<Reward>> REWARDS = loadRewards();

    public final String id;
    public final String title;

    FirstCraft(String id, String title) {
        this.id = id;
        this.title = title;
    }

    int bit() { return 1 << ordinal(); }
    public Item product() { return CommerceInventory.item("yuanxian:" + id); }
    public boolean matches(ItemStack result) { return !result.isEmpty() && result.is(product()); }
    public List<Reward> rewards() { return REWARDS.get(this); }

    private static Map<FirstCraft, List<Reward>> loadRewards() {
        try (var input = FirstCraft.class.getResourceAsStream(RESOURCE)) {
            if (input == null) throw new IllegalStateException("Missing " + RESOURCE);
            var root = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
            if (root.size() != values().length) throw new IllegalArgumentException(RESOURCE);
            var rewards = new EnumMap<FirstCraft, List<Reward>>(FirstCraft.class);
            for (var task : values()) {
                var row = new ArrayList<Reward>();
                for (var element : root.getAsJsonArray(task.id)) {
                    var json = element.getAsJsonObject();
                    var item = ResourceLocation.parse(json.get("item").getAsString());
                    int count = json.get("count").getAsBigDecimal().intValueExact();
                    if (count < 1 || count > 64) throw new IllegalArgumentException("Invalid reward for " + task);
                    row.add(new Reward(item.toString(), count));
                }
                if (row.isEmpty() || row.size() > 2) throw new IllegalArgumentException("Invalid reward row: " + task);
                rewards.put(task, List.copyOf(row));
            }
            return Map.copyOf(rewards);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + RESOURCE, e);
        }
    }
}
