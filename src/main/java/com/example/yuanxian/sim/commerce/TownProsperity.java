package com.example.yuanxian.sim.commerce;

import com.example.yuanxian.tide.TideRules;
import java.util.function.BooleanSupplier;

/** Long-term development and bounded physical reserves; shop balances remain independent. */
public record TownProsperity(int growth, int medicine, int military, int building, long damagedUntil) {
    public static final TownProsperity EMPTY = new TownProsperity(0, 0, 0, 0, 0);

    public TownProsperity {
        if (growth < 0 || medicine < 0 || military < 0 || building < 0
                || medicine > 64 || military > 64 || building > 64 || damagedUntil < 0) {
            throw new IllegalArgumentException("无效的城镇经营状态");
        }
    }

    public int rank(long day) {
        return Math.max(0, TideRules.get().rank(growth) - (damagedUntil > day ? 1 : 0));
    }

    public int retail(int base, long day) {
        if (base <= 0) return base;
        int percent = damagedUntil > day && rank(day) == 0 ? 75 : TideRules.get().retailPercent().get(rank(day));
        return Math.min(20_000, (base * percent + 50) / 100);
    }

    public int reserve(String kind) {
        return switch (kind) {
            case "medicine" -> medicine;
            case "military" -> military;
            case "building" -> building;
            default -> throw new IllegalArgumentException("未知城镇储备");
        };
    }

    public TownProsperity change(String kind, int value) {
        return new TownProsperity(growth,
                kind.equals("medicine") ? value : medicine, kind.equals("military") ? value : military,
                kind.equals("building") ? value : building, damagedUntil);
    }

    public TownProsperity develop(int amount) {
        return new TownProsperity((int)Math.min(Integer.MAX_VALUE, (long)growth + amount),
                medicine, military, building, damagedUntil);
    }

    public TownProsperity damage(long until) {
        return new TownProsperity(growth, medicine, military, building, until);
    }

    public static boolean changeReserve(CommerceState.Market market, String kind, int delta, BooleanSupplier commit) {
        int next = market.prosperity.reserve(kind) + delta;
        if (next < 0 || next > TideRules.get().reserveCap() || !commit.getAsBoolean()) return false;
        market.prosperity = market.prosperity.change(kind, next);
        return true;
    }
}
