package com.example.yuanxian.sim.mentorship;

import com.example.yuanxian.aptitude.AptitudeRules;
import com.example.yuanxian.sim.data.SimResources;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** 卷号与大境界一一对应。同宗不同长老各有传承，上下宗按同一份门谱授业。 */
public record MentorRules(List<String> realms, List<Integer> teacherFloor, List<String> remedies,
        List<String> protection, String healItem, int healQuality, int healPoints, double breakthroughBonus,
        String supplyItem, int supplyPower, int sealPulseReduction, List<String> studyExtras, List<Path> paths,
        List<List<List<String>>> schools) {
    private static class Holder {
        static final MentorRules VALUE = load();
    }
    public static MentorRules get() { return Holder.VALUE; }

    private static MentorRules load() {
        try (var in = SimResources.open("data/yuanxian/world_sim/mentorship.json");
             var reader = new InputStreamReader(Objects.requireNonNull(in, "缺少师门配置"), StandardCharsets.UTF_8)) {
            return new Gson().fromJson(reader, MentorRules.class);
        } catch (IOException e) {
            throw new IllegalStateException("读取师门配置失败", e);
        }
    }

    public record Gift(String item, int count) {
        public Gift {
            if (!validId(item) || count < 1 || count > 64) throw new IllegalArgumentException("师门物资无效");
        }
    }

    public record Path(String id, String name, String category, String skill, String kind,
                       List<String> volumes, Gift gift) {
        public Path {
            volumes = List.copyOf(volumes);
            if (!validId(id) || name.isBlank() || category.isBlank() || gift == null
                    || !AptitudeRules.get().valid(skill) || !Set.of("art","alchemy","forging","talisman").contains(kind)
                    || volumes.isEmpty() || volumes.stream().anyMatch(v -> !validId(v))
                    || Set.copyOf(volumes).size() != volumes.size())
                throw new IllegalArgumentException("师门传承无效：" + id);
        }
        public String key(int index) { return kind + ":" + volumes.get(index); }
        public int index(String key) {
            return key.startsWith(kind + ":") ? volumes.indexOf(key.substring(kind.length() + 1)) : -1;
        }
    }

    public MentorRules {
        realms = List.copyOf(realms);
        teacherFloor = List.copyOf(teacherFloor);
        remedies = List.copyOf(remedies);
        protection = List.copyOf(protection);
        studyExtras = List.copyOf(studyExtras);
        paths = List.copyOf(paths);
        schools = schools.stream().map(s -> s.stream().map(List::copyOf).toList()).toList();
        if (realms.isEmpty() || realms.size() != teacherFloor.size() || teacherFloor.stream().anyMatch(n -> n < 0)
                || remedies.size() != realms.size() - 1 || remedies.size() != protection.size()
                || !validId(healItem) || healQuality < 1 || healQuality > 4 || healPoints <= 0
                || !(breakthroughBonus > 0 && breakthroughBonus <= 1) || sealPulseReduction <= 0
                || !validId(supplyItem) || supplyPower < 1
                || schools.isEmpty() || studyExtras.isEmpty() || studyExtras.stream().anyMatch(id -> !validId(id)))
            throw new IllegalArgumentException("师门配置无效");
        var ids = new HashSet<String>();
        for (Path path : paths) {
            if (path.volumes.size() > realms.size() || !ids.add(path.id))
                throw new IllegalArgumentException("师门卷目无效：" + path.id);
        }
        var covered = new HashSet<String>();
        for (var school : schools) {
            if (school.isEmpty()) throw new IllegalArgumentException("宗门未安排传承");
            for (var tracks : school) {
                if (tracks.isEmpty() || !ids.containsAll(tracks) || Set.copyOf(tracks).size() != tracks.size())
                    throw new IllegalArgumentException("无效的师门分工：" + tracks);
                covered.addAll(tracks);
            }
        }
        if (!covered.equals(ids)) throw new IllegalArgumentException("有传承没有安排长老");
    }

    private static boolean validId(String id) { return id != null && id.matches("[a-z0-9_]{1,80}"); }

    public Path path(String id) {
        for (var path : paths) if (path.id.equals(id)) return path;
        throw new IllegalArgumentException("未知师门传承：" + id);
    }
}
