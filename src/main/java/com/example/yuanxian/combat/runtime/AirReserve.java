package com.example.yuanxian.combat.runtime;

import com.example.yuanxian.combat.runtime.AirMovementRules.Skill;

/** 一次腾空的额度。只有踏实落地能换回步数，短暂触地不能刷新借力次数或回满余量。 */
final class AirReserve {
    Skill skill;
    double ticks;
    int steps, rebounds, suspend, standing;
    boolean lastDash, artUsed, stepped, earned, knocked;

    AirReserve(Skill skill, boolean onGround) {
        this.skill = skill;
        if (onGround) {
            ticks = skill.capacity();
            standing = AirMovementRules.get().flight().landTicks();
            rebounds = skill.rebounds();
            lastDash = skill.lastDash();
            resetJump();
        }
    }

    void update(Skill next) {
        if (next.equals(skill)) return;
        ticks = Math.min(ticks, next.capacity());
        steps = Math.min(steps, next.steps());
        rebounds = Math.min(rebounds, next.rebounds());
        suspend = Math.min(suspend, next.suspend());
        lastDash &= next.lastDash();
        skill = next;
    }

    void resetJump() {
        steps = skill.steps();
        suspend = skill.suspend();
        artUsed = stepped = earned = knocked = false;
    }

    void land() {
        var flight = AirMovementRules.get().flight();
        if (standing == 0 || knocked || steps != skill.steps()) resetJump();
        standing = Math.min(flight.landTicks(), standing + 1);
        if (standing >= flight.landTicks()) {
            ticks = Math.min(skill.capacity(), ticks + flight.recover());
            rebounds = skill.rebounds();
            lastDash = skill.lastDash();
        }
    }

    void spend(double cost) {
        ticks = Math.max(0, ticks - cost);
    }

    boolean rebound() {
        if (rebounds <= 0 || knocked) return false;
        rebounds--;
        ticks = Math.min(skill.capacity(), ticks + AirMovementRules.get().flight().reboundTicks());
        return true;
    }

    /** 金丹的普攻共用悬停预算。绝技只允许一次，且不能拿下一招续接。 */
    boolean hang(boolean basic, boolean art, boolean sameArt) {
        if (!stepped || knocked || skill.flies() && ticks <= 0) return false;
        if (art) {
            if (artUsed) return sameArt;
            if (suspend == 0) return false;
            artUsed = true;
            suspend = 0;
            return true;
        }
        if (!basic || suspend == 0) return false;
        suspend--;
        return true;
    }
}
