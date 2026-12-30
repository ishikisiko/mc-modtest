package com.example.yuanxian.client.hmenu;

import com.example.yuanxian.resources.BuiltinResources;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 矢量图标。路径由 tools/hmenu_art/build.py 整理，画在 48 格的方框里，四边各留一格。 */
final class Glyphs {
    private record Part(boolean cut, float width, char tone, Path2D path) { }

    private static final String ROOT = "assets/yuanxian/hmenu/";
    private static final Map<Character, Color> TONES = Map.ofEntries(
            tone('S', 0xdfe8ec), tone('G', 0xe9c97c), tone('B', 0xb58a62), tone('R', 0xe2705a), tone('O', 0xf2985a), tone('Y', 0xf6de94),
            tone('g', 0x86cf98), tone('T', 0x7fcfc2), tone('U', 0x86b6ea), tone('V', 0xb394e4), tone('P', 0xf2a3b6), tone('C', 0xf1e7d0),
            tone('K', 0xefc9ac), tone('W', 0xf4f6f8), tone('D', 0x565c6c), tone('Z', 0xbdb88a), tone('N', 0xa9adb6), tone('A', 0xdcc186),
            tone('x', 0x1a1216));
    private static final Map<String, List<Part>> ICONS = new HashMap<>();
    private static final Map<String, String> TECHNIQUES = new HashMap<>();

    static {
        try {
            for (var entry : read("icons.json").entrySet()) {
                var parts = new ArrayList<Part>();
                for (var element : entry.getValue().getAsJsonArray()) {
                    JsonArray row = element.getAsJsonArray();
                    parts.add(new Part(row.get(0).getAsString().equals("cut"), row.get(1).getAsFloat(), row.get(2).getAsString().charAt(0),
                            path(row.get(3).getAsString())));
                }
                ICONS.put(entry.getKey(), List.copyOf(parts));
            }
            for (var entry : read("technique_icons.json").entrySet()) TECHNIQUES.put(entry.getKey(), entry.getValue().getAsString());
        } catch (IOException failure) {
            throw new IllegalStateException("菜单图标读取失败", failure);
        }
    }

    private Glyphs() { }

    private static Map.Entry<Character, Color> tone(char key, int rgb) { return Map.entry(key, new Color(rgb)); }

    private static JsonObject read(String name) throws IOException {
        try (var in = BuiltinResources.open(ROOT + name)) {
            if (in == null) throw new IOException("缺少 " + name);
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) { return JsonParser.parseReader(reader).getAsJsonObject(); }
        }
    }

    private static Path2D path(String text) {
        var path = new Path2D.Double();
        for (int at = 0; at < text.length(); ) {
            char op = text.charAt(at++);
            int end = at;
            while (end < text.length() && !Character.isLetter(text.charAt(end))) end++;
            double[] v = new double[6];
            int n = 0;
            for (String part : text.substring(at, end).split(" ")) if (!part.isEmpty()) v[n++] = Double.parseDouble(part);
            switch (op) {
                case 'M' -> path.moveTo(v[0], v[1]);
                case 'L' -> path.lineTo(v[0], v[1]);
                case 'Q' -> path.quadTo(v[0], v[1], v[2], v[3]);
                case 'C' -> path.curveTo(v[0], v[1], v[2], v[3], v[4], v[5]);
                default -> path.closePath();
            }
            at = end;
        }
        return path;
    }

    static boolean has(String name) { return ICONS.containsKey(name); }

    static String technique(String path) { return TECHNIQUES.getOrDefault(path, "scroll"); }

    private static Graphics2D canvas(BufferedImage image, double size) {
        var g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.scale(size / 50, size / 50);
        g.translate(1, 1);
        return g;
    }

    private static void paint(Graphics2D g, Part part, Color color) {
        g.setColor(color);
        if (part.width > 0) {
            // 挖线用平头，画线用圆头。
            g.setStroke(new BasicStroke(part.width, part.cut ? BasicStroke.CAP_BUTT : BasicStroke.CAP_ROUND,
                    part.cut ? BasicStroke.JOIN_MITER : BasicStroke.JOIN_ROUND));
            g.draw(part.path);
        } else g.fill(part.path);
    }

    /** 白色剪影，挖空处透明。 */
    static BufferedImage mask(String name, int size) {
        var flat = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        var g = canvas(flat, size);
        for (var part : ICONS.get(name)) paint(g, part, part.cut ? Color.BLACK : Color.WHITE);
        g.dispose();
        var out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        int[] row = new int[size];
        for (int y = 0; y < size; y++) {
            flat.getRGB(0, y, size, 1, row, 0, size);
            for (int x = 0; x < size; x++) row[x] = (row[x] & 255) << 24 | 0xffffff;
            out.setRGB(0, y, size, 1, row, 0, size);
        }
        return out;
    }

    /** 分色稿。solid 不为空时整枚图标用一种颜色。 */
    static BufferedImage tones(String name, int size, Color solid) {
        var out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        var g = canvas(out, size);
        for (var part : ICONS.get(name))
            if (solid != null || part.tone != 'o') paint(g, part, solid != null ? solid : TONES.getOrDefault(part.tone, Color.WHITE));
        g.dispose();
        return out;
    }

    /** 直接贴在画面上的平涂图标，挖空处透明。 */
    static BufferedImage flat(String name, int size, Color solid) {
        var out = tones(name, size, solid);
        var mask = mask(name, size);
        for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) {
            int c = out.getRGB(x, y), a = Math.min(c >>> 24, mask.getRGB(x, y) >>> 24);
            out.setRGB(x, y, a << 24 | c & 0xffffff);
        }
        return out;
    }
}
