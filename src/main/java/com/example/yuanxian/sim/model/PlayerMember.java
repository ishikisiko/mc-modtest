package com.example.yuanxian.sim.model;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/**
 * A player's ledger record (player sect entry, slice 1). Keyed by the player's UUID string in
 * {@link WorldState#playerMembers}. A player is never a {@link Person}: they are not in
 * {@code SimContext.members()} and never counted as a sect's people.
 *
 * <p>The record outlives membership: after leaving, {@code sectId} is -1 and {@code leftSectId}/
 * {@code leftDay} remember the last sect, while {@code standings} (交情, one -100..100 value per
 * sect id) and {@code borrowed} carry over to a later join. The qualification snapshot
 * ({@code realmId}, {@code stageIndex}, {@code awakened}, {@code rootPeak}) is refreshed by the
 * runtime (login, settlement days, joining); the yearly review reads only the snapshot.
 */
public final class PlayerMember {
    public final com.example.yuanxian.sim.sect.StipendAccount stipend = new com.example.yuanxian.sim.sect.StipendAccount();
    public final List<com.example.yuanxian.sim.sect.PromotionBook> promotionBooks = new ArrayList<>();
    /** The player's UUID as a string. */
    public String playerId = "";
    /** The player's last known name, for chronicle text. */
    public String playerName = "";
    /** The sect the player belongs to, or -1. */
    public int sectId = -1;
    /** outer, inner or elder. */
    public String rank = "outer";
    /** Day the player joined the current sect, or -1. */
    public long joinedDay = -1;
    /** The player's master (a person id), or -1. */
    public int masterId = -1;
    public final com.example.yuanxian.sim.mentorship.MentorState mentorship =
            new com.example.yuanxian.sim.mentorship.MentorState();
    public final TreeMap<Integer, Integer> sectContributions = new TreeMap<>();
    public int townSupplyRep;
    public final TreeMap<Integer, Integer> sectSupplyRep = new TreeMap<>();
    public final TreeMap<String, com.example.yuanxian.sim.commerce.ProductionOrders.Purchase> supplyQuotas = new TreeMap<>();
    public final java.util.TreeSet<String> onceSupplyGoods = new java.util.TreeSet<>();
    public com.example.yuanxian.sim.commerce.TownSupplyEngine.BookOrder bookOrder;
    public final java.util.TreeSet<String> commissionedManuals = new java.util.TreeSet<>();
    public final java.util.TreeSet<String> guestManuals = new java.util.TreeSet<>();
    public final TreeMap<Integer, com.example.yuanxian.sim.economy.SectSupplyEngine.MonthCredit> sectMonthlyContrib = new TreeMap<>();

    public int contribution() { return sectContributions.getOrDefault(sectId, 0); }
    public void setContribution(int value) {
        if (!inSect() || value < 0) throw new IllegalArgumentException("宗门贡献无效");
        sectContributions.put(sectId, value);
    }
    public int jianghuReputation;
    public com.example.yuanxian.sim.economy.TaskReward taskReward;
    public com.example.yuanxian.sim.economy.TownAssignment townTask;
    /** 各江湖榜最近接取的自然日；退宗与死亡均不清除。 */
    public final TreeMap<String, Long> townTaskDays = new TreeMap<>();
    /** Ids of the manuals borrowed from the scripture hall. */
    public final List<String> borrowed = new ArrayList<>();
    /** Standing (交情) with each sect by sect id, -100..100. */
    public final TreeMap<Integer, Integer> standings = new TreeMap<>();
    /** The last sect the player left, or -1. */
    public int leftSectId = -1;
    /** Day the player last left a sect, or -1. */
    public long leftDay = -1;

    /** Qualification snapshot: the player-realm registry path ({@code mortal}, {@code qi_refining}, ...). */
    public String realmId = "mortal";
    /** Qualification snapshot: 0-based stage within {@link #realmId}. */
    public int stageIndex;
    /** Qualification snapshot: the spiritual root is awakened. */
    public boolean awakened;
    /** Qualification snapshot: the highest single-element affinity of the root, in basis points. */
    public int rootPeak;

    /** The open sect task (an id in {@code sect_tasks.json}), or "" (slice 3). */
    public String taskId = "";
    /** Progress on the open task (beasts slain, letters delivered); tribute keeps none. */
    public int taskProgress;
    /** The courier task's destination sect, or -1. */
    public int taskTargetSectId = -1;
    /** The sim year the last task was taken, or -1; kept after completion (one task a year). */
    public long taskYear = -1;

    public com.example.yuanxian.sim.sect.ElderAssessment.Trial elderTrial;
    public boolean elderTrialPassed;

    public boolean inSect() {
        return sectId >= 0;
    }
}
