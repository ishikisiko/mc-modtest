package com.example.yuanxian.client.forging.jei;

import com.example.yuanxian.item.ModItems;
import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Both a block and its harvested material are searchable with JEI's show-recipes key. */
public final class OreGenerationCategory implements IRecipeCategory<OreGeneration> {
    public static final RecipeType<OreGeneration> TYPE = RecipeType.create("yuanxian", "ore_generation", OreGeneration.class);
    private static final int LEFT = 4, WIDTH = 168, TOP = 59, BASE = 79;
    private static final int INK = 0xff30363b, NOTE = 0xff454d50, GREEN = 0xff1b6159;
    private final IDrawable icon;

    public OreGenerationCategory(IGuiHelper helper) {
        icon = helper.createDrawableItemLike(ModItems.XUANTIE_ORE_ITEM.get());
    }

    @Override public RecipeType<OreGeneration> getRecipeType() { return TYPE; }
    @Override public Component getTitle() { return Component.literal("矿物生成"); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return 176; }
    @Override public int getHeight() { return 130; }
    @Override public ResourceLocation getRegistryName(OreGeneration recipe) {
        return ResourceLocation.fromNamespaceAndPath("yuanxian", "ore_generation/" + recipe.id());
    }

    private static String name(String id) {
        return ForgingJeiCategory.stack(id).getHoverName().getString();
    }

    private static String enchantments(OreGeneration.Drop drop) {
        return (drop.fortune() ? "时运可增产" : "时运无效") + " · " + (drop.silk() ? "可精准采集" : "不可精准采集");
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, OreGeneration recipe, IFocusGroup focuses) {
        int left = LEFT;
        for (var drop : recipe.drops()) {
            builder.addSlot(RecipeIngredientRole.OUTPUT, left, 3).setStandardSlotBackground()
                    .addItemStack(ForgingJeiCategory.stack(drop.block())).addRichTooltipCallback((slot, tip) -> {
                        tip.add(Component.literal("采集：" + name(drop.item()) + " ×" + drop.amount()));
                        tip.add(Component.literal("最低工具：" + OreGeneration.toolName(drop.tool())));
                        tip.add(Component.literal(enchantments(drop)));
                        tip.add(Component.literal(recipe.hint()));
                    });
            left += 20;
        }
        int right = getWidth() - LEFT - 16;
        if (!recipe.ingot().isEmpty()) {
            builder.addSlot(RecipeIngredientRole.OUTPUT, right, 3).setStandardSlotBackground()
                    .addItemStack(ForgingJeiCategory.stack(recipe.ingot())).addRichTooltipCallback((slot, tip) ->
                            tip.add(Component.literal("加工所得，按配方键查看炼制方法。")));
            right -= 20;
        }
        var products = recipe.products();
        for (var drop : products.reversed()) {
            builder.addSlot(RecipeIngredientRole.OUTPUT, right, 3).setStandardSlotBackground()
                    .addItemStack(ForgingJeiCategory.stack(drop.item())).addRichTooltipCallback((slot, tip) -> {
                        tip.add(Component.literal(name(drop.block()) + " · 基础掉落 " + drop.amount()));
                        tip.add(Component.literal("最低工具：" + OreGeneration.toolName(drop.tool())));
                        tip.add(Component.literal(enchantments(drop)));
                    });
            right -= 20;
        }
    }

    private static List<String> locations(OreGeneration recipe) {
        if (recipe.areas().isEmpty()) return List.of("主世界");
        var lines = new ArrayList<String>();
        for (var area : recipe.areas()) {
            var names = new StringJoiner("、");
            for (var id : area.biomes()) {
                if (id.equals("#minecraft:is_river")) names.add("河流");
                else names.add(Component.translatable("biome." + id.replace(':', '.')).getString());
            }
            String prefix = recipe.ordinary() == null ? "" : "富矿：";
            lines.add(prefix + (area.region().isEmpty() ? "" : area.region() + " · ") + names);
        }
        return lines;
    }

    private static String frequency(OreGeneration recipe) {
        if (recipe.ordinary() != null)
            return "每区块尝试：富矿 " + recipe.bands().getFirst().attempts() + " 次，普通 " + recipe.ordinary().attempts() + " 次";
        if (recipe.bands().size() > 1) {
            var counts = new StringJoiner(" / ");
            for (var band : recipe.bands().reversed()) counts.add(Integer.toString(band.attempts()));
            return "低中高层 " + counts + " 次/区块";
        }
        var band = recipe.bands().getFirst();
        String unit = switch (recipe.id()) {
            case "amber_ore" -> "树干长度";
            case "gengjin_ore" -> "需连片玄铁";
            case "tide_crystal_ore", "edge_tempering_sand_deposit" -> "每处最多";
            default -> "规模";
        };
        return band.frequency() + " · " + unit + " " + band.size();
    }

    private static void line(GuiGraphics g, String content, int y, int color) {
        var font = Minecraft.getInstance().font;
        String text = font.width(content) <= WIDTH ? content : font.plainSubstrByWidth(content, WIDTH - font.width("…")) + "…";
        g.drawString(font, text, LEFT, y, color, false);
    }

    @Override
    public void draw(OreGeneration recipe, IRecipeSlotsView slots, GuiGraphics g, double mouseX, double mouseY) {
        var font = Minecraft.getInstance().font;
        var title = name("yuanxian:" + recipe.id());
        g.drawString(font, title, (getWidth() - font.width(title)) / 2, 7, INK, false);
        var areas = locations(recipe);
        for (int i = 0; i < areas.size(); i++) line(g, areas.get(i), 24 + 11 * i, INK);
        line(g, recipe.description(), 47, GREEN);
        graph(g, recipe, mouseX, mouseY);
        line(g, frequency(recipe), 95, INK);
        var main = recipe.drops().getFirst();
        String quantity = recipe.toolName() + " · " + main.amount() + " 份";
        String bonus = (main.fortune() ? "时运" : "无时运") + (main.silk() ? " / 精准" : "");
        line(g, quantity + " · " + bonus, 106, INK);
        line(g, recipe.hint(), 118, NOTE);
    }

    private static int coordinate(OreGeneration recipe, int pixel) {
        return recipe.axisStart() + (int) Math.round((recipe.axisEnd() - recipe.axisStart()) * pixel / (graphWidth(recipe) - 1.0));
    }

    private static int graphWidth(OreGeneration recipe) {
        return recipe.ordinary() == null ? WIDTH : WIDTH - 58;
    }

    private static void depthRange(GuiGraphics g, OreGeneration recipe, OreGeneration.Band band, String label, int y, int color) {
        var font = Minecraft.getInstance().font;
        g.drawString(font, label + " " + band.low() + "–" + band.high(), LEFT, y, INK, false);
        int width = graphWidth(recipe), left = LEFT + WIDTH - width;
        g.fill(left, y, left + width, y + 8, 0xffabb4b2);
        for (int x = 0; x < width; x++) {
            if (band.weight(coordinate(recipe, x)) > 0) g.fill(left + x, y, left + x + 1, y + 8, color);
        }
    }

    private static void graph(GuiGraphics g, OreGeneration recipe, double mouseX, double mouseY) {
        int start = recipe.axisStart(), end = recipe.axisEnd();
        int left = LEFT + WIDTH - graphWidth(recipe);
        if (recipe.ordinary() != null) {
            depthRange(g, recipe, recipe.bands().getFirst(), "富矿", TOP, 0xff32776c);
            depthRange(g, recipe, recipe.ordinary(), "普通", BASE - 8, 0xff3f778e);
        } else {
            weights(g, recipe);
        }
        if (mouseX >= left && mouseX < LEFT + WIDTH && mouseY >= TOP && mouseY < BASE) {
            g.fill((int) mouseX, TOP, (int) mouseX + 1, BASE, 0xffffd264);
        }
        var font = Minecraft.getInstance().font;
        g.drawString(font, Integer.toString(start), left, BASE + 3, NOTE, false);
        String unit = recipe.water() ? "适宜深度（格）" : recipe.mode().equals("height") ? "起点权重 · Y" : "起点权重 · 深度";
        if (recipe.ordinary() != null) unit = "地表下（格）";
        g.drawString(font, unit, left + (graphWidth(recipe) - font.width(unit)) / 2, BASE + 3, NOTE, false);
        g.drawString(font, Integer.toString(end), LEFT + WIDTH - font.width(Integer.toString(end)), BASE + 3, NOTE, false);
    }

    private static void weights(GuiGraphics g, OreGeneration recipe) {
        double peak = 0;
        for (int i = recipe.axisStart(); i <= recipe.axisEnd(); i++) peak = Math.max(peak, recipe.weight(i));
        g.fill(LEFT, TOP, LEFT + WIDTH, BASE, 0xffabb4b2);
        for (int x = 0; x < WIDTH; x++) {
            double weight = recipe.weight(coordinate(recipe, x));
            if (weight <= 0) continue;
            int y = BASE - Math.max(1, (int) Math.round((BASE - TOP - 2) * weight / peak));
            g.fill(LEFT + x, y, LEFT + x + 1, BASE, recipe.water() ? 0xff3f778e : 0xff32776c);
            g.fill(LEFT + x, y, LEFT + x + 1, y + 1, 0xffd1eed3);
        }
    }

    private static Component profile(String label, OreGeneration.Band band) {
        return Component.literal(label + " " + band.low() + "～" + band.high() + " · " + band.frequency()
                + " · 规模 " + band.size());
    }

    @Override
    public void getTooltip(ITooltipBuilder tip, OreGeneration recipe, IRecipeSlotsView slots, double x, double y) {
        if (x < LEFT || x >= LEFT + WIDTH || y < 21) return;
        if (y < 46) {
            if (!recipe.areas().isEmpty()) tip.add(Component.literal("主世界"));
            locations(recipe).forEach(s -> tip.add(Component.literal(s)));
            if (recipe.ordinary() != null) tip.add(Component.literal(recipe.description()));
        } else if (y < 105) {
            int left = LEFT + WIDTH - graphWidth(recipe);
            if (y >= TOP && y < BASE && x >= left) {
                int value = coordinate(recipe, (int) x - left);
                boolean ordinary = recipe.ordinary() != null && y >= (TOP + BASE) / 2;
                double weight = ordinary ? recipe.ordinary().weight(value) : recipe.weight(value);
                String label = recipe.ordinary() == null ? "" : ordinary ? "普通：" : "富矿：";
                tip.add(Component.literal(label + recipe.unit() + " " + value + (weight > 0 ? " · 范围内" : " · 范围外")));
            }
            if (recipe.ordinary() != null) {
                tip.add(profile("富矿：" + recipe.unit(), recipe.bands().getFirst()));
                tip.add(profile("普通：" + recipe.unit(), recipe.ordinary()));
                return;
            }
            for (var band : recipe.bands()) {
                tip.add(profile(recipe.unit(), band));
            }
            if (!recipe.water()) tip.add(Component.literal("图示生成尝试的相对权重，露出的矿量还受地形影响。"));
            if (recipe.bands().stream().anyMatch(b -> b.high() > recipe.axisEnd()))
                tip.add(Component.literal("超出主世界高度的部分不会生成。"));
        } else if (y < 117) {
            for (var drop : recipe.drops()) {
                tip.add(Component.literal(name(drop.block()) + " → " + name(drop.item()) + " ×" + drop.amount()));
                tip.add(Component.literal("最低工具：" + OreGeneration.toolName(drop.tool())));
                        tip.add(Component.literal(enchantments(drop)));
            }
        } else tip.add(Component.literal(recipe.hint()));
    }
}
