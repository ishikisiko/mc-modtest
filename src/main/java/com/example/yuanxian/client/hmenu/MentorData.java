package com.example.yuanxian.client.hmenu;

import com.example.yuanxian.client.sim.ClientWorldSimState;
import com.example.yuanxian.sim.runtime.net.MentorRoster;
import com.example.yuanxian.sim.runtime.net.WorldSimQuery;
import com.example.yuanxian.sim.runtime.net.WorldSimSnapshot;

/** 每次打开面板按需取一次。已有缓存可先画，若和上一页的查询挤在同四刻内被丢弃，稍后重试。 */
final class MentorData {
    private final WorldSimQuery query;
    private WorldSimSnapshot before;
    private int wait;

    MentorData(WorldSimQuery query) { this.query = query; }

    WorldSimSnapshot snapshot() { return ClientWorldSimState.latest(query).orElse(null); }

    MentorRoster roster() {
        var s = snapshot();
        return s == null || s.mentorship() == null ? MentorRoster.EMPTY : s.mentorship().roster();
    }

    void tick() {
        var current = snapshot();
        if (current != before) {
            before = current;
            if (wait > 0) wait = query.kind() == WorldSimQuery.Kind.MENTOR_NOTES && !roster().task().isEmpty() ? 200 : 600;
        }
        if (wait > 0) wait--;
        else if (ClientWorldSimState.request(query)) wait = 60;
    }
}
