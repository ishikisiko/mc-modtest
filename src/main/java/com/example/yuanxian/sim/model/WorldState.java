package com.example.yuanxian.sim.model;

import com.example.yuanxian.sim.SettlementScheduler;
import com.example.yuanxian.sim.SimEvent;
import com.example.yuanxian.sim.life.LifeState;
import com.example.yuanxian.sim.social.SocialState;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/** The whole ledger. Everything that influences a future step lives here and is saved. */
public final class WorldState {
    public long seed;
    public String tierId = "";
    public boolean openingRosterAllocated;
    public int genesisDaysPerYear;
    public long prehistoryDays;
    /** Next day to settle; also days since genesis. */
    public long day;
    public long sectStipendMonth = -1;
    public com.example.yuanxian.sim.sect.SectTournament tournaments = new com.example.yuanxian.sim.sect.SectTournament();
    public int nextPersonId = 1;
    public int nextSectId = 1;
    public long nextEventId = 1;
    public final TreeMap<Integer, Person> persons = new TreeMap<>();
    public final TreeMap<Integer, Tombstone> tombstones = new TreeMap<>();
    public final TreeMap<Integer, Sect> sects = new TreeMap<>();
    public final TreeMap<String, RegionState> regions = new TreeMap<>();
    /** Heritages whose sect was destroyed, in the order they were lost. */
    public final List<LostHeritage> lostHeritages = new ArrayList<>();
    /**
     * Players' ledger records by UUID string (player sect entry, slice 1). Players are not persons.
     * Saved by StateCodec version 3 as {@code player_members}.
     */
    public final TreeMap<String, PlayerMember> playerMembers = new TreeMap<>();
    /** Every observed player has a social identity; membership is still an independent record. */
    public SocialState social = new SocialState();
    /** Persistent town plans; NPC entities are temporary projections of these same people. */
    public LifeState life = new LifeState();
    public com.example.yuanxian.sim.commerce.CommerceState commerce = new com.example.yuanxian.sim.commerce.CommerceState();
    public com.example.yuanxian.sim.combat.NpcCombatState combat = new com.example.yuanxian.sim.combat.NpcCombatState();
    /** Kept chronicle entries in id order (pruned per design §3.5). */
    public final List<SimEvent> chronicle = new ArrayList<>();
    public SettlementScheduler scheduler = new SettlementScheduler();
}
