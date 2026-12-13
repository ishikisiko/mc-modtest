package com.example.yuanxian.wilderness.dungeon;

import com.example.yuanxian.wilderness.dungeon.DungeonLayout.Site;
import com.example.yuanxian.wilderness.dungeon.DungeonRules.Guard;
import com.example.yuanxian.wilderness.dungeon.DungeonRules.Room;
import com.example.yuanxian.wilderness.dungeon.DungeonRules.Rank;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** World progress controls physical spawns; personal progress controls access to a particular chest. */
final class DungeonProgress {
    final Set<String> cleared = new HashSet<>();
    final Set<String> transferred = new HashSet<>();
    final Map<String, Fight> fights = new LinkedHashMap<>();
    final Map<UUID, Visitor> visitors = new HashMap<>();

    static final class Visitor {
        final Set<String> victories = new HashSet<>();
        final Set<Integer> opened = new HashSet<>();
        String technique;
    }

    static final class Slot {
        final UUID id = UUID.randomUUID();
        final Guard guard;
        final String source;
        final int index;
        boolean spawned;
        boolean dead;
        boolean paid;
        float health = -1;
        int warning;
        long position;

        Slot(Guard guard, String source, int index) {
            this.guard = guard;
            this.source = source;
            this.index = index;
        }
    }

    static final class Fight {
        final String room;
        final UUID starter;
        final boolean replay;
        final int partySize;
        final Set<UUID> participants = new HashSet<>();
        final List<Slot> slots = new ArrayList<>();
        int wave;
        int delay;
        int idle;
        int time;
        int call;
        int nextPost;
        boolean paused;

        Fight(Site site, Room room, UUID starter, int partySize, boolean replay) {
            this.room = room.id();
            this.starter = starter;
            this.partySize = partySize;
            this.replay = replay;
            prepareWave(site,room);
        }

        private void prepareWave(Site site, Room definition) {
            slots.clear();
            List<Guard> roster = wave < definition.waves().size() ? definition.waves().get(wave)
                    : List.of(site.form().lampGuard());
            for (int i=0; i<roster.size(); i++) slots.add(new Slot(roster.get(i),room,wave*16+i));
        }

        boolean complete() { return slots.stream().allMatch(s -> s.dead); }
        boolean bossAlive() {
            return slots.stream().anyMatch(s -> s.guard.rank() == Rank.BOSS && s.spawned && !s.dead);
        }

        boolean nextWave(Site site, int pause) {
            var definition = site.form().room(room);
            int count = definition.waves().size() + (site.hasLamp(room) ? 1 : 0);
            if (!complete() || wave+1 >= count) return false;
            wave++;
            time = 0;
            delay = pause;
            prepareWave(site,definition);
            return true;
        }

        Slot slot(UUID id) {
            for (Slot s : slots) if (s.id.equals(id)) return s;
            return null;
        }
    }

    Visitor visitor(UUID id) { return visitors.computeIfAbsent(id,ignored -> new Visitor()); }

    boolean earned(UUID id, String room) {
        Visitor visitor = visitors.get(id);
        return visitor != null && visitor.victories.contains(room);
    }

    /** An unlocked box never consumes a prerequisite, even if opened before the other two. */
    static List<String> missing(Site site, Set<String> victories, int number) {
        var form = site.form();
        if (number <= 8 || site.sharedChests().containsKey(number)) return List.of();
        if (number <= 14) {
            var owner = form.rooms().stream().filter(r -> r.boxes().contains(number)).findFirst().orElseThrow();
            return victories.contains(owner.id()) ? List.of() : List.of(owner.id());
        }
        int role = form.red().indexOf(number);
        List<String> required = switch (role) {
            case 0 -> site.objectives();
            case 1 -> List.of("boss");
            case 2 -> form.secret();
            default -> throw new IllegalArgumentException("无效的古迹箱号 " + number);
        };
        var remaining = required.stream().filter(id -> !victories.contains(id)).toList();
        if (role == 0 && required.size()-remaining.size() >= form.routeCount()) return List.of();
        return remaining;
    }

    boolean canSummon(Site site, UUID player) {
        return site.form().lampGuard() == null || site.objectives().stream().allMatch(k -> earned(player,k));
    }

    int activeCount() {
        int count = 0;
        for (var fight : fights.values()) if (!fight.paused) count++;
        return count;
    }

    Fight start(Site site, Room room, UUID player, int count) {
        var previous = fights.get(room.id());
        if (previous != null) {
            previous.paused = false;
            previous.idle = 0;
            return previous;
        }
        var fight = new Fight(site,room,player,count,cleared.contains(room.id()));
        fights.put(room.id(),fight);
        return fight;
    }

    void finish(Fight fight) {
        if (!fight.complete()) throw new IllegalStateException("古迹战区仍有存活的守卫");
        if (!fights.remove(fight.room,fight)) return;
        cleared.add(fight.room);
        for (UUID player : fight.participants) visitor(player).victories.add(fight.room);
    }

    private boolean suppressed(Fight boss, String room) {
        return boss.replay ? earned(boss.starter,room) : cleared.contains(room);
    }

    /** A signal claims the original living slots. An already engaged garrison cannot be summoned again. */
    String callReserve(Site site, Fight boss) {
        while (boss.nextPost < site.objectives().size()) {
            String post = site.objectives().get(boss.nextPost++);
            String source = site.form().room(post).reserve();
            if (suppressed(boss,post) || suppressed(boss,source)) continue;
            var garrison = boss.replay ? null : fights.get(source);
            if (garrison != null && (!garrison.paused || garrison.slots.stream().anyMatch(s -> s.spawned && !s.dead)))
                continue;
            var reserve = site.form().room(source);
            if (garrison == null) {
                List<Guard> unit = reserve.waves().getFirst();
                for (int i=0; i<unit.size(); i++) boss.slots.add(new Slot(unit.get(i),source,i));
            } else {
                for (Slot survivor : garrison.slots) if (!survivor.dead) boss.slots.add(survivor);
                fights.remove(source);
            }
            if (!boss.replay) {
                transferred.add(source);
                cleared.add(source);
            }
            return source;
        }
        return null;
    }
}
