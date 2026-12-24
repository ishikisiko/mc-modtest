package com.example.yuanxian.sim.engine;

import com.example.yuanxian.sim.SimRng;
import com.example.yuanxian.sim.data.ContentTables;
import com.example.yuanxian.sim.model.Person;
import com.example.yuanxian.sim.model.Relation;
import com.example.yuanxian.sim.model.Sect;
import java.util.ArrayList;
import java.util.List;

/** Creating people and the small bookkeeping around membership and mentorship. */
public final class People {
    private People() {
    }

    /** Residents at any distance and all leased near-field people are excluded from regional movement/conflict. */
    static boolean lifeResident(SimContext ctx, Person p) {
        var combat = ctx.state.combat.profiles.get(p.id);
        return p.awaitingCapitalHome || com.example.yuanxian.sim.life.StoryActors.protectedPerson(ctx.state, p.id)
                || ctx.state.life.residents.containsKey(p.id) || ctx.state.combat.leases.containsKey(p.id)
                || com.example.yuanxian.sim.fate.NpcFateRoll.suspended(p.fateRuntime)
                || (combat != null && combat.body() != null && combat.body().unresolved());
    }

    /**
     * Creates a person and adds them to the ledger.
     *
     * @param ageDays age in days on the current day
     */
    public static Person create(SimContext ctx, SimRng rng, int[] root, int realm, int stage, long ageDays,
                                String regionId) {
        Person p = new Person();
        p.id = ctx.state.nextPersonId++;
        p.gender = rng.chance(0.5) ? "m" : "f";
        String[] name = Naming.personName(ctx, rng, p.gender);
        p.surname = name[0];
        p.given = name[1];
        p.birthDay = ctx.day() - ageDays;
        p.root = root;
        p.realm = realm;
        p.stage = stage;
        p.regionId = regionId;
        p.homeRegionId = regionId;
        p.joinedDay = ctx.day();
        p.ambition = trait(rng);
        p.aggression = trait(rng);
        p.caution = trait(rng);
        p.wanderlust = trait(rng);
        p.loyalty = trait(rng);
        NpcCultivation.initialize(ctx, p);
        NpcAptitudes.initialize(ctx, p);
        ctx.state.persons.put(p.id, p);
        ctx.membershipChanged();
        return p;
    }

    static Person createRogue(SimContext ctx, SimRng rng, int[] root, int realm, int stage, long ageDays,
                              String regionId) {
        Person person = create(ctx, rng, root, realm, stage, ageDays, regionId);
        initializeRogueStones(ctx, person);
        return person;
    }

    /** Called when a new unaffiliated cultivator is created, before any later income or spending. */
    public static void initializeRogueStones(SimContext ctx, Person person) {
        long stages = person.stage + 1L;
        for (int before = 0; before < person.realm; before++) stages += ctx.realms.get(before).stages().size();
        person.stipend.credit("low", java.math.BigInteger.valueOf(stages)
                .multiply(java.math.BigInteger.valueOf(ctx.rules.entrants().rogueInitialStonesPerStage())));
    }

    /** A personality trait in 0..100, centred on 50. */
    private static int trait(SimRng rng) {
        return (rng.range(0, 100) + rng.range(0, 100)) / 2;
    }

    public static void join(SimContext ctx, Person p, Sect sect, String rank) {
        p.sectId = sect.id;
        var bars = ctx.rules.sectProgression().promotion(sect.tierId, ctx.rules.player().promotion());
        if (rank.equals("elder") && !SectAffairs.reached(ctx, p,
                new com.example.yuanxian.sim.data.Rules.RealmStage(bars.elder().stage().realm(), bars.elder().stage().stage()))) rank = "inner";
        if (rank.equals("inner") && !SectAffairs.reached(ctx, p,
                new com.example.yuanxian.sim.data.Rules.RealmStage(bars.inner().stage().realm(), bars.inner().stage().stage()))) rank = "outer";
        p.rank = rank;
        // Annexation or an explicit identity change may alter affiliation without moving a
        // shopkeeper out of their registered home/workplace, even while its chunk is unloaded.
        if (!lifeResident(ctx, p)) {
            p.regionId = sect.homeRegionId;
            p.homeRegionId = sect.homeRegionId;
            p.status = "at_sect";
            p.statusUntil = -1;
        }
        p.joinedDay = ctx.day();
        p.stipend.throughMonth = Math.max(p.stipend.throughMonth, ctx.state.sectStipendMonth);
        ctx.membershipChanged();
    }

    public static void bindMentor(Person master, Person disciple, long causeEventId) {
        disciple.masterId = master.id;
        disciple.relate(master.id, Relation.MASTER, 80, causeEventId);
        master.relate(disciple.id, Relation.DISCIPLE, 80, causeEventId);
    }

    /** Living disciples of {@code master}, in id order. */
    public static int discipleCount(SimContext ctx, Person master) {
        int n = 0;
        for (Relation r : master.relations) {
            if (r.kind.equals(Relation.DISCIPLE) && ctx.state.persons.containsKey(r.other)) {
                n++;
            }
        }
        return n;
    }

    /** Techniques of a grade, in file order. */
    public static List<ContentTables.Technique> techniquesOfGrade(SimContext ctx, String grade) {
        List<ContentTables.Technique> out = new ArrayList<>();
        for (ContentTables.Technique t : ctx.data.techniques()) {
            if (t.grade().equals(grade)) {
                out.add(t);
            }
        }
        return out;
    }

    /**
     * Technique taught by a sect to a rank: the signature for inner and up, the basic one for outer.
     * A sect with a heritage teaches its chain step by step instead: outer disciples the first
     * technique, inner the second, elders and the master the one before the last. The last, the
     * signature, is the heritage's crown that the sect is known by and no rank is taught (a tian
     * technique on every heritage master pushed nascent souls past the health bands).
     */
    public static String sectTechnique(SimContext ctx, Sect sect, String rank) {
        Sect source = ctx.heritageSource(sect);
        ContentTables.Heritage heritage = ctx.data.heritage(source.heritageId);
        if (heritage == null) {
            return rank.equals("outer") ? source.basicTechniqueId : source.signatureTechniqueId;
        }
        List<String> chain = heritage.techniques();
        int last = chain.size() - 1;
        int step = switch (rank) {
            case "outer" -> 0;
            case "inner" -> Math.min(1, last);
            default -> Math.max(Math.min(1, last), last - 1);
        };
        return chain.get(step);
    }
}
