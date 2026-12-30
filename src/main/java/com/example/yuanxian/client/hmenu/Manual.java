package com.example.yuanxian.client.hmenu;

import com.example.yuanxian.item.CultivationHandbookItem;
import com.mojang.blaze3d.platform.NativeImage;
import guideme.Guide;
import guideme.Guides;
import guideme.GuidesCommon;
import guideme.PageAnchor;
import guideme.compiler.IdUtils;
import guideme.libs.mdast.gfm.model.GfmTable;
import guideme.libs.mdast.mdx.model.MdxJsxElementFields;
import guideme.libs.mdast.model.MdAstBreak;
import guideme.libs.mdast.model.MdAstHeading;
import guideme.libs.mdast.model.MdAstImage;
import guideme.libs.mdast.model.MdAstInlineCode;
import guideme.libs.mdast.model.MdAstLink;
import guideme.libs.mdast.model.MdAstList;
import guideme.libs.mdast.model.MdAstParagraph;
import guideme.libs.mdast.model.MdAstParent;
import guideme.libs.mdast.model.MdAstStrong;
import guideme.libs.mdast.model.MdAstText;
import guideme.navigation.NavigationNode;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipe;
import org.slf4j.LoggerFactory;

/** 手册正文。文字和书里是同一份，在这里按面板的字号重新排：链接能点，物品有说明，按键跟着键位走。 */
final class Manual {
    record Article(ResourceLocation id, String title, ItemStack icon) { }
    record Topic(String name, String icon, List<Article> articles) { }

    private static final String[][] TOPICS = {{"cultivation", "修炼", "sit"}, {"combat", "战斗", "atk"}, {"crafting", "制作", "tidan"},
            {"towns", "城镇宗门", "city"}, {"wilds", "野外古迹", "tomb"}, {"supplies", "配方物资", "chest"}};
    private static final double SIZE = 25, LINE = 41, SLOT = 50;

    private Manual() { }

    private static Guide guide() { return Guides.getById(CultivationHandbookItem.CULTIVATION_GUIDE); }
    static ResourceLocation page(String path) { return ResourceLocation.fromNamespaceAndPath("yuanxian", path + ".md"); }

    /** 目录和书里的一样，分成七类。还没载入时是空的。 */
    static List<Topic> topics() {
        var guide = guide();
        if (guide == null) return List.of();
        var tree = guide.getNavigationTree();
        var index = tree.getNodeById(page("index"));
        if (index == null) return List.of();
        var out = new ArrayList<Topic>();
        var first = new ArrayList<Article>();
        for (var node : index.children()) if (!node.pageId().getPath().startsWith("topics/")) first.add(article(node));
        first.addFirst(article(index));
        out.add(new Topic("入门", "trail", List.copyOf(first)));
        for (String[] each : TOPICS) {
            var node = tree.getNodeById(page("topics/" + each[0]));
            if (node == null) continue;
            var list = new ArrayList<Article>();
            list.add(new Article(node.pageId(), node.children().isEmpty() ? node.title() : "总览", node.icon()));
            for (var child : node.children()) list.add(article(child));
            out.add(new Topic(each[1], each[2], List.copyOf(list)));
        }
        return List.copyOf(out);
    }

    private static Article article(NavigationNode node) { return new Article(node.pageId(), node.title(), node.icon()); }

    /** 在原书里翻开这一页，看三维图。 */
    static void open(ResourceLocation id) {
        GuidesCommon.openGuide(Minecraft.getInstance().player, CultivationHandbookItem.CULTIVATION_GUIDE, PageAnchor.page(id));
    }

    interface Paint { void on(Ui ui, Skin skin, double x, double y); }
    private record Mark(double x, double y, double w, double h, Paint paint) { }
    private record Zone(double x, double y, double w, double h, Supplier<Tip> tip, Runnable click) { }

    /** 排好的一篇。坐标从正文左上角算起。 */
    static final class Sheet {
        final ResourceLocation id;
        final double width, scale;
        private final List<Mark> marks = new ArrayList<>();
        private final List<Zone> zones = new ArrayList<>();
        private final Map<String, Double> anchors = new HashMap<>();
        double height;

        private Sheet(ResourceLocation id, double width, double scale) {
            this.id = id;
            this.width = width;
            this.scale = scale;
        }

        void draw(Ui ui, Skin skin, double x, double y, double from, double to) {
            for (var m : marks) if (m.y + m.h > from && m.y < to) m.paint.on(ui, skin, x + m.x, y + m.y);
        }

        double anchor(String name) { return anchors.getOrDefault(name, 0.0); }

        /** 屏幕上的热区。dx、dy 是正文左上角现在的位置。 */
        Board.Spot spot(double x, double y, double dx, double dy) {
            for (var z : zones) {
                if (x - dx < z.x || y - dy < z.y || x - dx >= z.x + z.w || y - dy >= z.y + z.h) continue;
                var spot = new Board.Spot(dx + z.x, dy + z.y, z.w, z.h, false);
                if (z.tip != null) spot.tip(z.tip);
                if (z.click != null) spot.click(z.click);
                return spot;
            }
            return null;
        }
    }

    static Sheet read(Ui ui, ResourceLocation id, double width, Consumer<PageAnchor> follow) {
        var sheet = new Sheet(id, width, ui.scale);
        var guide = guide();
        var parsed = guide == null ? null : guide.getParsedPage(id);
        if (parsed == null) return sheet;
        var setter = new Setter(ui, guide, sheet, follow);
        boolean titled = false;
        var nodes = parsed.getAstRoot().children();
        for (int i = 0; i < nodes.size(); i++) {
            var node = nodes.get(i);
            // 篇名已经写在页眉上。
            if (!titled && node instanceof MdAstHeading head && head.depth == 1) {
                titled = true;
                continue;
            }
            // 书里的子目录就是左边那一列，只剩标题的一节不写。
            if (node instanceof MdAstHeading && i + 1 < nodes.size() && nodes.get(i + 1) instanceof MdxJsxElementFields next && "SubPages".equals(next.name())) continue;
            setter.block(node, 0, width);
        }
        setter.endRow();
        sheet.height = setter.y;
        return sheet;
    }

    private record Style(boolean title, PageAnchor link, double size, int color) {
        static Style of(double size, int color, boolean title) { return new Style(title, null, size, color); }
        Style bold() { return new Style(title, link, size, 0xfff4e6c0); }
        Style to(PageAnchor link) { return new Style(title, link, size, color); }
        Style tinted(int color) { return new Style(title, link, size, color); }
    }

    /** 一行里的一小段：字、按键帽或者物品。 */
    private record Bit(String text, Style style, ItemStack item, boolean key, double width) { }

    private static final class Setter {
        private static final int TEXT = 0xffdcd7cf;
        private final Ui ui;
        private final Guide guide;
        private final Sheet sheet;
        private final Consumer<PageAnchor> follow;
        double y;
        /** 并排的合成图或大图标。 */
        private double rowX, rowH;

        Setter(Ui ui, Guide guide, Sheet sheet, Consumer<PageAnchor> follow) {
            this.ui = ui;
            this.guide = guide;
            this.sheet = sheet;
            this.follow = follow;
        }

        void endRow() {
            if (rowH > 0) y += rowH + 18;
            rowX = rowH = 0;
        }

        /** 给并排的一块让出位置，返回它的左上角。 */
        private double[] seat(double x, double width, double w, double h) {
            if (rowH > 0 && rowX + w > width) endRow();
            double[] at = {x + rowX, y};
            rowX += w + 26;
            rowH = Math.max(rowH, h);
            return at;
        }

        void block(Object node, double x, double width) {
            if (node instanceof MdxJsxElementFields tag) {
                tag(tag, x, width);
                return;
            }
            endRow();
            switch (node) {
                case MdAstHeading head -> {
                    double size = head.depth <= 2 ? 34 : 28;
                    y += y == 0 ? 0 : head.depth <= 2 ? 26 : 14;
                    sheet.anchors.put(head.toText().strip().toLowerCase().replace(' ', '-'), y);
                    var flow = new Flow(x, width, size * 1.35);
                    flow.all(head.children(), Style.of(size, Board.ACCENT, true));
                    flow.end();
                    y += 8;
                }
                case MdAstParagraph paragraph -> {
                    if (paragraph.children().size() == 1 && paragraph.children().getFirst() instanceof MdAstImage image) picture(image, x, width);
                    else {
                        var flow = new Flow(x, width, LINE);
                        flow.all(paragraph.children(), Style.of(SIZE, TEXT, false));
                        flow.end();
                    }
                    y += 14;
                }
                case MdAstList list -> {
                    int number = Math.max(1, list.start);
                    for (var item : list.children()) {
                        double top = y;
                        if (list.ordered) {
                            String mark = number++ + ".";
                            double w = ui.measure(mark, SIZE, false);
                            add(x + 26 - w, top, w, LINE, (u, skin, px, py) -> u.text(mark, px, Ui.baseline(py + LINE / 2, SIZE, false), SIZE, false, 0xffa39c98));
                        } else add(x + 10, top, 8, LINE, (u, skin, px, py) -> u.circle(px + 4, py + LINE / 2 + 1, 3.6, Board.ACCENT));
                        if (item instanceof MdAstParent<?> body) for (var child : body.children()) block(child, x + 36, width - 36);
                        endRow();
                        y -= 7;
                    }
                    y += 15;
                }
                case GfmTable table -> table(table, x, width);
                case MdAstParent<?> parent -> { for (var child : parent.children()) block(child, x, width); }
                default -> { }
            }
        }

        private void add(double x, double top, double w, double h, Paint paint) { sheet.marks.add(new Mark(x, top, w, h, paint)); }

        private void tag(MdxJsxElementFields tag, double x, double width) {
            switch (String.valueOf(tag.name())) {
                case "Recipe" -> recipe(ResourceLocation.tryParse(tag.getAttributeString("id", "")), x, width);
                case "ItemImage", "BlockImage" -> {
                    var stack = stack(tag.getAttributeString("id", ""));
                    if (stack.isEmpty()) return;
                    double[] at = seat(x, width, 84, 84);
                    add(at[0], at[1], 84, 84, (u, skin, px, py) -> {
                        slot(u, skin, px, py, 84);
                        u.item(stack, px + 12, py + 12, 60);
                    });
                    sheet.zones.add(new Zone(at[0], at[1], 84, 84, () -> Tip.of(stack), null));
                }
                case "GameScene" -> {
                    endRow();
                    String text = "看三维图";
                    double w = ui.measure(text, SIZE, false) + 92, top = y;
                    add(x, top, w, 56, (u, skin, px, py) -> {
                        u.round(px, py, w, 56, 8, 0x40000000);
                        u.round(px, py, w, 56, 8, 1.6, edge(skin));
                        u.icon("pagoda", px + 34, py + 28, 34, 0, 1);
                        u.text(text, px + 64, Ui.baseline(py + 28, SIZE, false), SIZE, false, Board.ACCENT);
                    });
                    sheet.zones.add(new Zone(x, top, w, 56, null, () -> Manual.open(sheet.id)));
                    y += 56 + 16;
                }
                case "Row" -> {
                    endRow();
                    for (var child : tag.children()) block(child, x, width);
                    endRow();
                }
                case "SubPages" -> { }
                case "ItemLink", "KeyBind" -> {
                    endRow();
                    var flow = new Flow(x, width, LINE);
                    flow.one(tag, Style.of(SIZE, TEXT, false));
                    flow.end();
                    y += 14;
                }
                default -> { for (var child : tag.children()) block(child, x, width); }
            }
        }

        private static ItemStack stack(String id) {
            var key = ResourceLocation.tryParse(id);
            return key == null ? ItemStack.EMPTY : BuiltInRegistries.ITEM.getOptional(key).map(ItemStack::new).orElse(ItemStack.EMPTY);
        }

        private void recipe(ResourceLocation id, double x, double width) {
            var level = Minecraft.getInstance().level;
            var holder = level == null || id == null ? null : level.getRecipeManager().byKey(id).orElse(null);
            if (holder == null) return;
            var recipe = holder.value();
            var parts = recipe.getIngredients();
            if (parts.isEmpty()) return;
            var result = recipe.getResultItem(level.registryAccess());
            int columns = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : Math.min(3, parts.size() == 4 ? 2 : parts.size());
            int rows = (parts.size() + columns - 1) / columns;
            double w = columns * SLOT + 44 + 72, h = Math.max(rows * SLOT, 72), grid = (h - rows * SLOT) / 2;
            double[] at = seat(x, width, w, h);
            for (int i = 0; i < parts.size(); i++) {
                var part = parts.get(i);
                double sx = at[0] + i % columns * SLOT, sy = at[1] + grid + i / columns * SLOT;
                add(sx, sy, SLOT, SLOT, (u, skin, px, py) -> {
                    slot(u, skin, px, py, SLOT - 4);
                    var shown = turn(part);
                    if (!shown.isEmpty()) u.item(shown, px + 5, py + 5, SLOT - 14);
                });
                if (!part.isEmpty()) sheet.zones.add(new Zone(sx, sy, SLOT, SLOT, () -> Tip.of(turn(part)), null));
            }
            double ax = at[0] + columns * SLOT + 18, ay = at[1] + h / 2;
            add(ax - 10, ay - 12, 20, 24, (u, skin, px, py) -> {
                for (int i = 0; i < 16; i++) u.fill(px + 2 + i, py + 12 - (16 - i) * .7, 1.1, (16 - i) * 1.4, edge(skin) | 0xc0000000);
            });
            double rx = at[0] + w - 72, ry = ay - 36;
            add(rx, ry, 72, 72, (u, skin, px, py) -> {
                slot(u, skin, px, py, 72);
                u.item(result.copyWithCount(1), px + 9, py + 9, 54);
                if (result.getCount() > 1) {
                    String count = String.valueOf(result.getCount());
                    u.halo(count, px + 66 - u.measure(count, 22, false), Ui.baseline(py + 58, 22, false), 22, false, 0xffffffff);
                }
            });
            sheet.zones.add(new Zone(rx, ry, 72, 72, () -> Tip.of(result), null));
        }

        /** 能用好几种材料的格子，隔一秒换一种。 */
        private static ItemStack turn(Ingredient part) {
            var all = part.getItems();
            return all.length == 0 ? ItemStack.EMPTY : all[(int) (net.minecraft.Util.getMillis() / 1000 % all.length)];
        }

        private void picture(MdAstImage image, double x, double width) {
            var texture = image(guide, IdUtils.resolveLink(image.url, sheet.id));
            if (texture == null) return;
            double w = Math.min(width, 640), h = w * texture.getPixels().getHeight() / texture.getPixels().getWidth(), top = y;
            add(x, top, w, h, (u, skin, px, py) -> {
                u.quad(texture.getId(), u.px(px), u.py(py), u.px(px + w), u.py(py + h), 0, 0, 1, 1, 0xffffffff);
                u.round(px, py, w, h, 3, 1.4, edge(skin));
            });
            y += h + 6;
            if (image.alt == null || image.alt.isBlank()) return;
            var flow = new Flow(x, width, 32);
            flow.words(image.alt, Style.of(21, 0xffa39c98, false));
            flow.end();
        }

        private void table(GfmTable table, double x, double width) {
            var rows = table.children();
            int columns = rows.stream().mapToInt(row -> row.children().size()).max().orElse(0);
            if (columns == 0) return;
            double gap = 26, room = width - gap * (columns - 1);
            double[] want = new double[columns];
            for (var row : rows) for (int i = 0; i < row.children().size(); i++) {
                var flow = new Flow(0, 1e6, LINE);
                flow.all(row.children().get(i).children(), Style.of(23, TEXT, false));
                want[i] = Math.max(want[i], flow.used + 2);
            }
            double total = 0;
            for (double w : want) total += w;
            if (total > room) {
                // 短的列给够，长的列按比例分剩下的。
                double least = Math.min(110, room / columns), spare = 0;
                double[] low = new double[columns];
                for (int i = 0; i < columns; i++) spare += want[i] - (low[i] = Math.min(want[i], least));
                double left = room;
                for (double w : low) left -= w;
                for (int i = 0; i < columns; i++) want[i] = low[i] + (spare <= 0 ? 0 : (want[i] - low[i]) / spare * left);
            }
            y += 2;
            for (int r = 0; r < rows.size(); r++) {
                double top = y, at = x, bottom = y;
                for (int i = 0; i < rows.get(r).children().size(); i++) {
                    y = top + 6;
                    var flow = new Flow(at, want[i], 36);
                    flow.all(rows.get(r).children().get(i).children(), Style.of(r == 0 ? 21 : 23, r == 0 ? 0xffa39c98 : TEXT, false));
                    flow.end();
                    bottom = Math.max(bottom, y + 6);
                    at += want[i] + gap;
                }
                y = bottom;
                double line = bottom, w = Math.min(width, at - gap - x);
                boolean first = r == 0;
                if (r < rows.size() - 1) add(x, line - 1, w, 2, (u, skin, px, py) -> u.fill(px, py, w, first ? 1.6 : 1, first ? edge(skin) : 0x24ffffff));
            }
            y += 20;
        }

        /** 一段连续的字，按宽度折行。 */
        private final class Flow {
            private final double x, width, line;
            private final List<Bit> bits = new ArrayList<>();
            double used;

            Flow(double x, double width, double line) {
                this.x = x;
                this.width = width;
                this.line = line;
            }

            void all(List<?> nodes, Style style) { for (var node : nodes) one(node, style); }

            void one(Object node, Style style) {
                switch (node) {
                    case MdAstText text -> words(text.value.replace('\n', ' '), style);
                    case MdAstInlineCode code -> words(code.value, style.tinted(0xffc9d8d2));
                    case MdAstStrong strong -> all(strong.children(), style.bold());
                    case MdAstLink link -> all(link.children(), style.to(target(link.url)));
                    case MdAstBreak ignored -> flush();
                    case MdxJsxElementFields tag when "KeyBind".equals(tag.name()) -> {
                        String key = KeyMapping.createNameSupplier(tag.getAttributeString("id", "")).get().getString();
                        push(new Bit(key, style, ItemStack.EMPTY, true, Math.max(style.size * 1.3, ui.measure(key, style.size * .86, false) + 18) + 10));
                    }
                    case MdxJsxElementFields tag when "ItemLink".equals(tag.name()) -> {
                        var stack = stack(tag.getAttributeString("id", ""));
                        if (stack.isEmpty()) return;
                        String name = stack.getHoverName().getString();
                        push(new Bit(name, style.tinted(0xfff0e4c8), stack, false, style.size * 1.3 + 6 + ui.measure(name, style.size, false) + 4));
                    }
                    case MdAstParent<?> parent -> all(parent.children(), style);
                    default -> { }
                }
            }

            private PageAnchor target(String url) {
                int hash = url.indexOf('#');
                String path = hash < 0 ? url : url.substring(0, hash), anchor = hash < 0 ? null : url.substring(hash + 1);
                if (path.contains("://")) return null;
                return new PageAnchor(path.isEmpty() ? sheet.id : IdUtils.resolveLink(path, sheet.id), anchor);
            }

            void words(String text, Style style) {
                for (int i = 0; i < text.length(); ) {
                    int end = Ui.word(text, i);
                    String word = text.substring(i, end);
                    push(new Bit(word, style, ItemStack.EMPTY, false, ui.measure(word, style.size, style.title)));
                    i = end;
                }
            }

            private void push(Bit bit) {
                boolean plain = !bit.key && bit.item.isEmpty();
                // 标点跟着前面的字走，不单独落到下一行开头。
                if (used + bit.width > width && !bits.isEmpty() && !(plain && Ui.trailing(bit.text))) {
                    flush();
                    if (plain && bit.text.isBlank()) return;
                }
                if (plain && !bits.isEmpty()) {
                    var last = bits.getLast();
                    if (!last.key && last.item.isEmpty() && last.style.equals(bit.style)) {
                        bits.set(bits.size() - 1, new Bit(last.text + bit.text, bit.style, ItemStack.EMPTY, false, last.width + bit.width));
                        used += bit.width;
                        return;
                    }
                }
                bits.add(bit);
                used += bit.width;
            }

            void end() { if (!bits.isEmpty()) flush(); }

            private void flush() {
                double at = x;
                for (var bit : bits) {
                    double w = bit.width, h = line;
                    var style = bit.style;
                    if (bit.key) add(at, y, w, h, (u, skin, px, py) -> {
                        double k = style.size * 1.28, z = style.size * .86;
                        u.round(px + 5, py + (h - k) / 2 + 2, w - 10, k, 5, 0x90000000);
                        u.round(px + 5, py + (h - k) / 2, w - 10, k, 5, 0xffe9e2d2);
                        u.text(bit.text, px + (w - u.measure(bit.text, z, false)) / 2, Ui.baseline(py + h / 2, z, false), z, false, 0xff1a1216);
                    });
                    else {
                        double icon = bit.item.isEmpty() ? 0 : style.size * 1.3;
                        add(at, y, w, h, (u, skin, px, py) -> {
                            double tx = px, base = Ui.baseline(py + h / 2, style.size, style.title);
                            if (icon > 0) {
                                u.item(bit.item, px + 2, py + (h - icon) / 2, icon);
                                tx += icon + 6;
                            }
                            int color = style.link != null ? link(skin) : style.color;
                            u.text(bit.text, tx, base, style.size, style.title, color);
                            if (style.link != null) u.fill(px, py + h / 2 + style.size * .62, w, 1.2, color & 0xffffff | 0x70000000);
                        });
                        if (icon > 0) sheet.zones.add(new Zone(at, y, w, h, () -> Tip.of(bit.item), style.link == null ? null : () -> follow.accept(style.link)));
                        else if (style.link != null) sheet.zones.add(new Zone(at, y, w, h, null, () -> follow.accept(style.link)));
                    }
                    at += w;
                }
                bits.clear();
                used = 0;
                y += line;
            }
        }
    }

    private static int link(Skin skin) { return skin.lacquer() ? 0xff9fdcd2 : 0xffe9c27a; }
    private static int edge(Skin skin) { return skin.lacquer() ? 0x8097b9b6 : 0x90a88a55; }

    private static void slot(Ui ui, Skin skin, double x, double y, double size) {
        ui.round(x, y, size, size, 6, 0x50000000);
        ui.round(x, y, size, size, 6, 1.4, edge(skin));
    }

    // 书里的几张摆放图，读过一次就留着。
    private static final Map<ResourceLocation, DynamicTexture> IMAGES = new HashMap<>();

    private static DynamicTexture image(Guide guide, ResourceLocation id) {
        return IMAGES.computeIfAbsent(id, key -> {
            byte[] data = guide.loadAsset(key);
            if (data == null) return null;
            try {
                return new DynamicTexture(NativeImage.read(data));
            } catch (IOException failure) {
                LoggerFactory.getLogger(Manual.class).error("手册插图读不出来：{}", key, failure);
                return null;
            }
        });
    }
}
