package com.example.yuanxian.npc;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;

/** 人物页只包含本次交谈能看到的条目。点选仍走原来的 NPC 一次性会话。 */
public record MentorPage(String openTab, String focus, String specialty, List<Row> rows) {
    public static final MentorPage EMPTY = new MentorPage("", "", "", List.of());
    private static final int MAX_ROWS = 128, MAX_LINES = 12, MAX_ACTIONS = 3;
    private static final int ID = 96, TEXT = 256;

    public record Row(String tab, String key, String title, String subtitle, String icon, String technique,
                      String heading, List<String> lines, List<Action> actions) {
        public Row {
            lines = List.copyOf(lines);
            actions = List.copyOf(actions);
            if (lines.size() > MAX_LINES || actions.size() > MAX_ACTIONS || tab.isBlank() || key.isBlank())
                throw new IllegalArgumentException("无效的师门条目");
        }
    }
    public record Action(String id, String label, String confirm, boolean enabled) {
        public Action {
            if (!id.matches("mentor_[a-zA-Z0-9_.:-]{1,57}")) throw new IllegalArgumentException("无效的师门操作");
        }
    }
    public MentorPage {
        rows = List.copyOf(rows);
        if (rows.size() > MAX_ROWS) throw new IllegalArgumentException("师门条目过多");
    }

    private static int count(FriendlyByteBuf buf, int limit) {
        int size = buf.readVarInt();
        if (size < 0 || size > limit) throw new io.netty.handler.codec.DecoderException("师门条目数量无效");
        return size;
    }

    static MentorPage read(FriendlyByteBuf buf) {
        String selected = buf.readUtf(ID), focus = buf.readUtf(ID), specialty = buf.readUtf(TEXT);
        var rows = new ArrayList<Row>();
        for (int i = count(buf, MAX_ROWS); i > 0; i--) {
            String tab = buf.readUtf(ID), key = buf.readUtf(ID);
            String title = buf.readUtf(TEXT), sub = buf.readUtf(TEXT);
            String icon = buf.readUtf(ID), technique = buf.readUtf(ID), heading = buf.readUtf(TEXT);
            var lines = new ArrayList<String>();
            for (int j = count(buf, MAX_LINES); j > 0; j--) lines.add(buf.readUtf(TEXT));
            var actions = new ArrayList<Action>();
            for (int j = count(buf, MAX_ACTIONS); j > 0; j--)
                actions.add(new Action(buf.readUtf(64), buf.readUtf(ID), buf.readUtf(TEXT), buf.readBoolean()));
            rows.add(new Row(tab, key, title, sub, icon, technique, heading, lines, actions));
        }
        return new MentorPage(selected, focus, specialty, rows);
    }

    void write(FriendlyByteBuf buf) {
        buf.writeUtf(openTab, ID).writeUtf(focus, ID).writeUtf(specialty, TEXT);
        buf.writeVarInt(rows.size());
        for (var row : rows) {
            buf.writeUtf(row.tab, ID).writeUtf(row.key, ID);
            buf.writeUtf(row.title, TEXT).writeUtf(row.subtitle, TEXT);
            buf.writeUtf(row.icon, ID).writeUtf(row.technique, ID).writeUtf(row.heading, TEXT);
            buf.writeVarInt(row.lines.size());
            for (var line : row.lines) buf.writeUtf(line, TEXT);
            buf.writeVarInt(row.actions.size());
            for (var action : row.actions) {
                buf.writeUtf(action.id, 64).writeUtf(action.label, ID).writeUtf(action.confirm, TEXT);
                buf.writeBoolean(action.enabled);
            }
        }
    }
}
