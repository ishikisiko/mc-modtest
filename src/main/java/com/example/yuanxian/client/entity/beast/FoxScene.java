package com.example.yuanxian.client.entity.beast;

import com.example.yuanxian.entity.beast.FoxFrame;
import com.example.yuanxian.entity.beast.FoxPose;
import com.example.yuanxian.entity.beast.FoxRules;
import com.example.yuanxian.entity.beast.NineTailedFoxEntity;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 相邻同步帧之间按实际的施法时钟采样。轨迹由同一只首领的短历史重建。 */
final class FoxScene {
    record Flame(int index, Vec3 at, List<Vec3> trail, double power) {}

    private final NineTailedFoxEntity boss;
    private final float partial;
    private final FoxFrame frame;
    private final FoxFrame previous;
    private final FoxPose body, air, flank, avatar;

    FoxScene(NineTailedFoxEntity boss, float partial) {
        this.boss = boss;
        this.partial = boss.level().tickRateManager().isEntityFrozen(boss) ? 1 : partial;
        frame = boss.frame(0);
        previous = boss.frame(1);
        boolean same = previous.sequence() == frame.sequence();
        body = frame.body() == null ? boss.rest(this.partial)
                : boss.alignGrip(blend(same ? previous.body() : null, frame.body()), this.partial);
        air = blend(same ? previous.air() : null, frame.air());
        flank = blend(same ? previous.flank() : null, frame.flank());
        avatar = blend(previous.avatar(), frame.avatar());
    }

    private FoxPose blend(FoxPose last, FoxPose actor) {
        return actor == null || last == null ? actor : last.between(actor, partial);
    }

    NineTailedFoxEntity boss() { return boss; }
    float partial() { return partial; }
    String move() { return body.clip().equals("avatarReal") ? "descent" : body.clip(); }
    double t() { return body.time(); }
    FoxPose body() { return body; }
    FoxPose air() { return air; }
    FoxPose flank() { return flank; }
    FoxPose avatar() { return avatar; }
    Vec3 aim() { return frame.aim(); }
    Vec3 palm() { return frame.palm(); }
    Vec3 gazeAxis() { return NineTailedFoxEntity.gazeAxis(body, frame.aim()); }
    double gazeRange() { return boss.art("gaze").hit().far(); }
    double gazeHalfAngle() { return FoxRules.get().gazeHalfAngle(); }
    double lotusRadius() { return boss.art("lotus").hit().halfWidth(); }
    double rayRadius() { return FoxRules.get().avatar().ray().radius(); }
    double palmRadius() { return FoxRules.get().avatar().palm().radius(); }
    boolean bound() { return frame.bound(); }
    List<FoxFrame.Impact> impacts() { return frame.impacts(); }
    List<FoxFrame.Link> links() { return frame.links(); }
    FoxPose pastAvatar(double ago) { return history(avatar, ago, true); }
    FoxPose pastBody(double ago) { return history(body, ago, false); }

    private FoxPose history(FoxPose now, double ago, boolean giant) {
        if (now == null || ago <= 0) return now;
        double time = now.time() - ago;
        FoxPose later = now;
        for (int i = 1; i < NineTailedFoxEntity.HISTORY; i++) {
            FoxFrame sample = boss.frame(i);
            if (!giant && sample.sequence() != frame.sequence()) break;
            FoxPose earlier = giant ? sample.avatar() : sample.body();
            if (earlier == null || !earlier.clip().equals(now.clip()) || earlier.time() > later.time()) break;
            if (earlier.time() <= time) {
                double span = later.time() - earlier.time();
                return span < .00001 ? earlier : earlier.between(later, (time - earlier.time()) / span);
            }
            later = earlier;
        }
        return later;
    }

    List<FoxFrame.Blade> blades() {
        if (frame.blades().isEmpty() || previous.sequence() != frame.sequence()) return frame.blades();
        List<FoxFrame.Blade> out = new ArrayList<>(frame.blades().size());
        for (var blade : frame.blades()) {
            Vec3 center = blade.center();
            for (var old : previous.blades()) {
                if (old.index() == blade.index()) center = old.center().lerp(center, partial);
            }
            out.add(new FoxFrame.Blade(blade.index(), center, blade.direction(), blade.radius(), blade.power()));
        }
        return out;
    }

    List<Flame> flames() {
        if (frame.flames().isEmpty()) return List.of();
        var out = new ArrayList<Flame>(frame.flames().size());
        for (var orb : frame.flames()) {
            var path = new ArrayList<Vec3>(10);
            for (int i = 1; i < 10; i++) {
                var snapshot = boss.frame(i);
                if (snapshot.sequence() != frame.sequence()) break;
                var before = snapshot.orb(orb.index());
                if (before == null) break;
                path.add(before.at());
            }
            Vec3 at = path.isEmpty() ? orb.at() : path.getFirst().lerp(orb.at(), partial);
            Collections.reverse(path);
            path.add(at);
            out.add(new Flame(orb.index(), at, path, orb.power()));
        }
        return out;
    }

    private FoxFrame.Beam beam(FoxFrame.Beam current, FoxFrame.Beam old, FoxPose caster) {
        if (current == null || caster == null) return null;
        return new FoxFrame.Beam(caster.mouth(), old == null ? current.to() : old.to().lerp(current.to(), partial),
                old == null ? current.power() : Mth.lerp(partial, old.power(), current.power()));
    }

    FoxFrame.Beam breath() { return beam(frame.breath(), previous.breath(), air == null ? body : air); }
    FoxFrame.Beam ray() { return beam(frame.ray(), previous.ray(), avatar); }
}
