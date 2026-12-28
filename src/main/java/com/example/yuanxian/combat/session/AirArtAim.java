package com.example.yuanxian.combat.session;

import com.example.yuanxian.combat.art.RealmArtTimeline;
import com.example.yuanxian.combat.art.RealmArtTimeline.Footprint;
import com.example.yuanxian.combat.art.RealmArtTimeline.Form;
import com.example.yuanxian.combat.art.RealmArtTimeline.Strike;
import com.example.yuanxian.combat.runtime.CombatAim;
import com.example.yuanxian.combat.runtime.CombatTargetLock;
import com.example.yuanxian.combat.runtime.CombatTargetingRules;
import com.example.yuanxian.combat.session.RealmArtGeometry.Plane;
import com.example.yuanxian.combat.session.RealmArtTargeting.Frame;
import com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static com.example.yuanxian.combat.runtime.CombatTargetingRules.Mode.*;

/** 起手只记目标和瞄准射线。每段预警时从当时的位置计算世界坐标，威胁区与实际伤害共用该坐标。 */
final class AirArtAim {
    private static final Set<String> RIM = Set.of("canghai_guixu", "qinglian_tuori", "jincheng_zhujia", "fuyue_hutai");
    private static final Set<String> AT_BODY = Set.of("cuobu_zhan", "tiejian_kao", "baoshi_huishen",
            "tafeng_huanwei", "yiqiang_pingguan", "pocheng_yiqiang");
    private static final Set<String> ZONES = Set.of("stakes", "sunSweep", "crucible", "tree", "waterSiphon",
            "skyLance", "swordcase", "swordwall", "movingMountain", "cityRain", "mirrorFold", "leafKites",
            "fireBeacons", "longFault", "ridgeDoor", "hangingRoof", "waterSkiff");

    final AirArtPath path;
    private final ServerPlayer caster;
    private final RealmArtTimeline art;
    private final TechniqueCombatGrowth growth;
    private final String name;
    private final Vec3 look;
    private final Vec3 hit;
    private final double range;

    AirArtAim(ServerPlayer caster, RealmArtTimeline art, TechniqueCombatGrowth growth, Vec3 look,
              Vec3 hit, Vec3 surface, double range) {
        this.caster = caster;
        this.art = art;
        this.growth = growth;
        this.look = look;
        this.hit = hit;
        this.range = range;
        name = art.id().getPath();
        path = art.ride() ? new AirArtPath(caster, art, look, surface) : null;
    }

    Frame prepare(Strike strike, int index, Plane base, Entity enemy, Vec3 point, Frame earlier) {
        var phase = art.phases().get(index);
        var rule = CombatTargetingRules.phase(art.id(), index);
        Footprint area = phase.area();
        Vec3 feet = caster.position();
        Vec3 direction = point == null ? look : point.subtract(feet.add(0, 1.05, 0)).normalize();
        double yaw = CombatAim.yaw(direction, (float) base.yaw());
        double pitch = CombatAim.pitch(direction);
        if (path != null && !path.stationary()) {
            yaw = path.yaw();
            pitch = CombatAim.pitch(path.direction());
        }
        Plane placed;
        if (path != null && path.slam() && path.landing() != null) {
            placed = Plane.placed(path.landing(), area.center(), yaw);
        } else if (name.equals("rishi_jianlun")) {
            placed = new Plane(feet, yaw);
        } else if (name.equals("huoyi_tuoshen") || phase.mode() == RealmArtTimeline.Mode.GUARD && art.ride()) {
            placed = new Plane(base.origin(), yaw);
        } else if (rule.has(INHERIT) && earlier != null && rule.geometry() != CombatTargetingRules.Geometry.ENDPOINT) {
            return new Frame(earlier.offset(), earlier.yaw(), earlier.pitch(), enemy, earlier.point());
        } else if (AT_BODY.contains(name)) {
            // 将枪口或出拳点对齐实际停步处。预警后仍在移动时由落脚帧修正。
            Plane rotation = new Plane(Vec3.ZERO, yaw, pitch);
            Vec3 anchor = feet.subtract(rotation.world(area.start()));
            placed = Plane.aimed(anchor, yaw, pitch);
        } else if (name.equals("jiandu_wuguan") || name.equals("huiying_xiefeng")) {
            placed = Plane.aimed(base.origin(), yaw, pitch);
        } else if (isZone(area.form(), phase.effect(), rule)) {
            Vec3 local = focus(name, strike, area, growth);
            Vec3 aim = point == null ? hit : enemy == null ? point : enemy.position();
            if (aim == null) {
                double distance = Math.min(range, Math.max(1, area.center().horizontalDistance()));
                aim = caster.getEyePosition().add(look.scale(distance));
            }
            if (name.equals("tadi_huizhen")) {
                var floor = GoldenCoreGeometry.clip(caster, feet, feet.add(0, -range, 0));
                aim = point == null && hit == null && floor != null
                        && floor.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK ? floor.getLocation() : aim;
            }
            placed = Plane.placed(aim, local, yaw);
            point = aim;
        } else {
            placed = Plane.aimed(feet, yaw, pitch);
        }
        return new Frame(placed.origin().subtract(base.origin()), placed.yaw(), placed.pitch(), enemy, point);
    }

    private boolean isZone(Form form, String effect, CombatTargetingRules.Phase rule) {
        if (form == Form.DISC || form == Form.RING || rule.has(PLACE) || rule.has(ALLY)) return true;
        if (form == Form.FAN || rule.has(GUIDE)) return false;
        return ZONES.contains(effect) || rule.geometry() == CombatTargetingRules.Geometry.GROUND
                || rule.geometry() == CombatTargetingRules.Geometry.VOLUME;
    }

    /** 空心阵取实际有伤害的带或分片，保留中空和断层缺口。 */
    static Vec3 focus(String name, Strike strike, Footprint area, TechniqueCombatGrowth growth) {
        if (strike != null && !strike.parts().isEmpty()) {
            if (name.equals("canghai_guixu") || name.equals("dimai_helong") || name.equals("baimu_chengchun")
                    || name.equals("dingjun_sanzhuang") || name.equals("jiuyao_zhuitian"))
                return growth.footprint(strike.parts().getFirst()).center();
        }
        var grown = growth.footprint(area);
        if (area.form() == Form.RING && RIM.contains(name)) return grown.at((grown.a() + grown.b()) * .5, 0);
        return grown.center();
    }
}
