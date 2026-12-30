package com.example.yuanxian.sim.mentorship;

import com.example.yuanxian.sim.engine.NpcHeartTraining;
import com.example.yuanxian.sim.engine.SimContext;
import com.example.yuanxian.sim.model.Person;
import com.example.yuanxian.sim.model.Sect;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 门谱只决定给谁传哪几卷。卷数在入职和突破时写进本人的档案，查询不生成所学。 */
public final class MentorSchools {
    private MentorSchools() {}

    public record Teacher(int id, Map<String, Integer> tracks, List<String> extras) {
        public Teacher {
            tracks = Collections.unmodifiableMap(new LinkedHashMap<>(tracks));
            extras = List.copyOf(extras);
        }
        public int taught(String path) { return tracks.getOrDefault(path, 0); }
    }

    public static boolean elder(Person p) {
        return p != null && p.sectId >= 0 && (p.rank.equals("elder") || p.rank.equals("sect_master"));
    }

    public static void staff(SimContext ctx) {
        for (Sect sect : ctx.activeSects()) {
            var members = ctx.members(sect.id);
            var assigned = new HashSet<String>();
            var newElders = new ArrayList<Person>();
            for (Person p : members) {
                if (!elder(p)) continue;
                if (p.teachings.isEmpty()) newElders.add(p);
                else {
                    assigned.addAll(p.teachings.keySet());
                    train(ctx, p);
                }
            }
            if (newElders.isEmpty()) continue;
            var schools = MentorRules.get().schools();
            int family = Math.floorMod(ctx.heritageSource(sect).id - 1, schools.size());
            var courses = schools.get(family);
            int next = 0;
            for (Person p : newElders) {
                while (next < courses.size() && assigned.containsAll(courses.get(next))) next++;
                var tracks = courses.get(next++ % courses.size());
                for (String path : tracks) p.teachings.put(path, 0);
                assigned.addAll(tracks);
                train(ctx, p);
            }
        }
    }

    private static void train(SimContext ctx, Person p) {
        var rules = MentorRules.get();
        boolean studiedHeart = false;
        for (var entry : p.teachings.entrySet()) {
            var path = rules.path(entry.getKey());
            int limit = Math.min(path.volumes().size(), p.realm + 1);
            if (limit <= entry.getValue()) continue;
            int floor = rules.teacherFloor().get(limit - 1);
            int element = Person.ELEMENTS.indexOf(path.skill());
            if (element >= 0) p.root[element] = Math.max(floor, p.root[element]);
            else p.aptitudes = p.aptitudes.with(path.skill(), Math.max(floor, p.aptitudes.get(path.skill())));
            if (path.kind().equals("art")) {
                for (int i = entry.getValue(); i < limit; i++) {
                    var id = path.volumes().get(i);
                    if (ctx.data.npcHearts().get(id) != null) {
                        NpcHeartTraining.found(ctx, p, id);
                        studiedHeart = true;
                    }
                }
            }
            entry.setValue(limit);
        }
        if (studiedHeart) NpcHeartTraining.study(ctx, p);
    }

    public static List<String> studied(Person p) {
        if (p == null || p.teachings.isEmpty()) return List.of();
        var result = new java.util.LinkedHashSet<String>();
        for (var track : p.teachings.entrySet()) {
            var path = MentorRules.get().path(track.getKey());
            if (!path.kind().equals("art")) continue;
            for (int i = 0; i < track.getValue(); i++) result.add("yuanxian:" + path.volumes().get(i));
        }
        return List.copyOf(result);
    }

    public static boolean knows(Person p, String id) {
        return p.techniqueId.equals(id) || p.hearts.learned().contains(id)
                || Boolean.TRUE.equals(p.purchasedManuals.get("yuanxian:" + id))
                || p.teachings.entrySet().stream().anyMatch(e -> {
                    var path = MentorRules.get().path(e.getKey());
                    int i = path.index("art:" + id);
                    return i >= 0 && i < e.getValue();
                });
    }

    public static Teacher teacher(Person p) {
        var extras = new ArrayList<String>();
        var primary = Set.copyOf(studied(p));
        for (String id : MentorRules.get().studyExtras()) {
            if (!primary.contains("yuanxian:" + id) && knows(p, id)) extras.add("art:" + id);
        }
        return new Teacher(p.id, p.teachings, extras);
    }

    public static List<Teacher> list(SimContext ctx, int sectId) {
        var sect = ctx.sect(sectId);
        if (sect == null || !sect.active()) return List.of();
        return ctx.members(sectId).stream().filter(MentorSchools::elder)
                .map(MentorSchools::teacher).toList();
    }

    /** 先找总舵、主宗，再找同一传承来源的其他师长。找不到时保留记录，等待有人学会。 */
    public static int successor(SimContext ctx, MentorState.History history) {
        if (history.next() < 0) return -1;
        var sect = ctx.sect(history.sect());
        if (sect == null) return -1;
        int root = ctx.heritageSource(sect).id;
        int best = -1, priority = Integer.MAX_VALUE;
        for (var other : ctx.activeSects()) {
            if (ctx.heritageSource(other).id != root) continue;
            int order = other.id == sect.parentSectId ? 0 : other.id == root ? 1 : 2;
            if (order >= priority) continue;
            for (var p : ctx.members(other.id)) {
                if (elder(p) && p.id != history.master()
                        && p.teachings.getOrDefault(history.path(), 0) > history.next()) {
                    best = p.id;
                    priority = order;
                    break;
                }
            }
        }
        return best;
    }
}
