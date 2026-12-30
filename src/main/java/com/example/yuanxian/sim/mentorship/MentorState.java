package com.example.yuanxian.sim.mentorship;

import com.example.yuanxian.sim.mentorship.MentorRules.Gift;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** 归属与唯一在任师父在 PlayerMember；这里只记拜师以后发生的事。 */
public final class MentorState {
    public enum Duty { HEAL, BOOK, PREPARE, TEACH, SUPPLY, HUNT }
    public enum End { GRADUATED, RESIGNED, LEFT, DIED }

    public record Order(Duty duty, int master, int target, String need, long incident, boolean tuition,
                        Gift thanks) {
        public Order {
            if (duty == null || master < 0 || target < 0 || need == null || need.length() > 128 || thanks == null)
                throw new IllegalArgumentException("师门托付无效");
        }
    }
    public record Copy(int teacher, String path, long serial, boolean held) {
        public Copy {
            if (teacher < 0 || path == null || serial < 1) throw new IllegalArgumentException("师传抄本无效");
        }
    }
    public record History(int master, int sect, String name, String path, End end, long day, int next,
                          boolean legacy) {
        public History {
            if (master < 0 || sect < 0 || name == null || name.length() > 128 || end == null || day < 0
                    || next < -1 || next >= MentorRules.get().path(path).volumes().size())
                throw new IllegalArgumentException("师承记录无效");
        }
        public History continued(int index) {
            return new History(master, sect, name, path, end, day, index, legacy);
        }
        public History collected() {
            return new History(master, sect, name, path, end, day, next, false);
        }
    }

    public record View(String path, long since, long claimed, int free, Set<String> protectedRealms,
                       long orderSerial, Order order, Gift pending, Map<String,Copy> copies, Map<Integer,History> history,
                       Set<String> seals, String result) {
        public View {
            protectedRealms = Set.copyOf(protectedRealms);
            copies = Collections.unmodifiableMap(new TreeMap<>(copies));
            history = Collections.unmodifiableMap(new TreeMap<>(history));
            seals = Set.copyOf(seals);
            if (path == null || since < -1 || claimed < -1 || free < 0 || result == null || result.length() > 256)
                throw new IllegalArgumentException("无效的师承数据");
            if (!path.isEmpty()) MentorRules.get().path(path);
            if (orderSerial < 0 || order != null && (path.isEmpty() || orderSerial == 0))
                throw new IllegalArgumentException("无效的师门托付记录");
            for (var entry : copies.entrySet()) {
                if (!entry.getKey().matches("(art|alchemy|forging|talisman):[a-z0-9_]{1,80}") || entry.getValue() == null)
                    throw new IllegalArgumentException("无效的抄本记录");
            }
            for (var entry : history.entrySet()) {
                if (entry.getKey() != entry.getValue().master) throw new IllegalArgumentException("师承人物不符");
            }
            if (!copies.keySet().containsAll(seals) || seals.stream().anyMatch(k -> !k.startsWith("talisman:")))
                throw new IllegalArgumentException("符式记录无效");
        }
    }

    String path = "";
    long since = -1, claimed = -1;
    int free;
    final TreeSet<String> protectedRealms = new TreeSet<>();
    long orderSerial;
    Order order;
    Gift pending;
    final TreeMap<String, Copy> copies = new TreeMap<>();
    final TreeMap<Integer, History> history = new TreeMap<>();
    final TreeSet<String> seals = new TreeSet<>();
    String result = "";

    public View view() {
        return new View(path, since, claimed, free, protectedRealms, orderSerial, order, pending, copies, history, seals, result);
    }
    public boolean empty() {
        return path.isEmpty() && history.isEmpty() && copies.isEmpty() && free == 0 && pending == null
                && claimed < 0 && protectedRealms.isEmpty() && result.isEmpty();
    }
    public void save(JsonObject parent, Gson gson) {
        if (empty()) return;
        // 使用有序集合，保证同一份命簿多次保存的内容一致。
        parent.add("mentorship", gson.toJsonTree(this));
    }
    public void load(JsonObject object, Gson gson) {
        var v = gson.fromJson(object, View.class);
        path = v.path; since = v.since; claimed = v.claimed; free = v.free;
        protectedRealms.addAll(v.protectedRealms);
        orderSerial = v.orderSerial; order = v.order; pending = v.pending;
        copies.putAll(v.copies); history.putAll(v.history); seals.addAll(v.seals); result = v.result;
    }
}
