package com.example.yuanxian.sim.runtime.net;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.FriendlyByteBuf;

/** 只发给提问玩家的师承记录。一个人可以教多脉，人物资料和山门按命簿编号另附。 */
public record MentorRoster(int masterId, String relationship, String history, List<Teacher> teachers,
                           List<String> task, int targetId, long orderSerial, Map<String, String> origins) {
    public static final MentorRoster EMPTY = new MentorRoster(-1, "", "", List.of(), List.of(), -1, 0, Map.of());
    static final int MAX_TEACHERS = 64;
    private static final int MAX_VOLUMES = 12, MAX_TASK = 8, MAX_ORIGINS = 128;
    private static final int NAME = 64, ID = 96, NOTE = 192;

    public MentorRoster {
        teachers = List.copyOf(teachers.subList(0, Math.min(teachers.size(), MAX_TEACHERS)));
        task = List.copyOf(task.subList(0, Math.min(task.size(), MAX_TASK)));
        if (origins.size() > MAX_ORIGINS) {
            var limited = new LinkedHashMap<String, String>();
            origins.entrySet().stream().limit(MAX_ORIGINS).forEach(e -> limited.put(e.getKey(), e.getValue()));
            origins = limited;
        }
        origins = Map.copyOf(origins);
    }

    public record Teacher(int personId, String name, String rank, String realm, String location,
                          String path, String category, String specialty, List<Volume> volumes) {
        public Teacher {
            volumes = List.copyOf(volumes.subList(0, Math.min(volumes.size(), MAX_VOLUMES)));
        }
    }

    public record Volume(String name, String icon, String technique, String status, String description) { }

    /** 行迹和功法不传整份选师名册。 */
    MentorRoster notes() {
        return new MentorRoster(masterId, relationship, history, List.of(), task, targetId, orderSerial, origins);
    }

    private static void text(FriendlyByteBuf buf, String value, int max) {
        buf.writeUtf(value.length() <= max ? value : value.substring(0, max - 1) + "…", max);
    }

    static int count(FriendlyByteBuf buf, int max) {
        int size = buf.readVarInt();
        if (size < 0 || size > max) throw new IllegalArgumentException("师承记录数量越界：" + size);
        return size;
    }

    void write(FriendlyByteBuf buf) {
        buf.writeVarInt(masterId);
        text(buf, relationship, NOTE);
        text(buf, history, 512);
        buf.writeVarInt(teachers.size());
        for (var t : teachers) {
            buf.writeVarInt(t.personId);
            text(buf, t.name, NAME);
            text(buf, t.rank, NAME);
            text(buf, t.realm, NAME);
            text(buf, t.location, NOTE);
            text(buf, t.path, NAME);
            text(buf, t.category, NAME);
            text(buf, t.specialty, NAME);
            buf.writeVarInt(t.volumes.size());
            for (var v : t.volumes) {
                text(buf, v.name, NAME);
                buf.writeUtf(v.icon, ID);
                buf.writeUtf(v.technique, ID);
                text(buf, v.status, NAME);
                text(buf, v.description, NOTE);
            }
        }
        buf.writeVarInt(task.size());
        for (String line : task) text(buf, line, NOTE);
        buf.writeVarInt(targetId);
        buf.writeVarLong(orderSerial);
        buf.writeVarInt(origins.size());
        origins.forEach((id, origin) -> {
            buf.writeUtf(id, ID);
            text(buf, origin, NOTE);
        });
    }

    static MentorRoster read(FriendlyByteBuf buf) {
        int masterId = buf.readVarInt();
        String relationship = buf.readUtf(NOTE), history = buf.readUtf(512);
        var teachers = new ArrayList<Teacher>();
        for (int i = count(buf, MAX_TEACHERS); i > 0; i--) {
            int personId = buf.readVarInt();
            String name = buf.readUtf(NAME), rank = buf.readUtf(NAME), realm = buf.readUtf(NAME);
            String location = buf.readUtf(NOTE), path = buf.readUtf(NAME);
            String category = buf.readUtf(NAME), specialty = buf.readUtf(NAME);
            var volumes = new ArrayList<Volume>();
            for (int j = count(buf, MAX_VOLUMES); j > 0; j--) {
                volumes.add(new Volume(buf.readUtf(NAME), buf.readUtf(ID), buf.readUtf(ID),
                        buf.readUtf(NAME), buf.readUtf(NOTE)));
            }
            teachers.add(new Teacher(personId, name, rank, realm, location, path, category, specialty, volumes));
        }
        var task = new ArrayList<String>();
        for (int i = count(buf, MAX_TASK); i > 0; i--) task.add(buf.readUtf(NOTE));
        int targetId = buf.readVarInt();
        long serial = buf.readVarLong();
        var origins = new LinkedHashMap<String, String>();
        for (int i = count(buf, MAX_ORIGINS); i > 0; i--) origins.put(buf.readUtf(ID), buf.readUtf(NOTE));
        return new MentorRoster(masterId, relationship, history, teachers, task, targetId, serial, origins);
    }
}
