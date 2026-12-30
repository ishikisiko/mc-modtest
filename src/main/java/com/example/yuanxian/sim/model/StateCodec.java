package com.example.yuanxian.sim.model;

import com.example.yuanxian.sim.SettlementScheduler;
import com.example.yuanxian.sim.SimEvent;
import com.example.yuanxian.sim.SimFormatException;
import com.example.yuanxian.sim.data.RealmTable;
import com.example.yuanxian.sim.life.LifeCodec;
import com.example.yuanxian.sim.social.SocialCodec;
import com.example.yuanxian.sim.social.SocialEngine;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** 当前开发版命簿的规范 UTF-8 JSON；固定顺序使相同状态得到相同字节，其他版本明确拒绝。 */
public final class StateCodec {
    public static final String FORMAT = "yuanxian:world_sim";
    /** 19：商铺灵石收入和命簿修士竞得的秘籍。 */
    public static final int VERSION = 20;

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private StateCodec() {
    }

    public static byte[] toBytes(WorldState s, RealmTable realms) {
        return GSON.toJson(toJson(s, realms)).getBytes(StandardCharsets.UTF_8);
    }

    public static JsonObject toJson(WorldState s, RealmTable realms) {
        JsonObject o = new JsonObject();
        o.addProperty("format", FORMAT);
        o.addProperty("version", VERSION);
        o.addProperty("seed", s.seed);
        o.addProperty("tier", s.tierId);
        o.addProperty("genesis_days_per_year", s.genesisDaysPerYear);
        o.addProperty("opening_roster_allocated", s.openingRosterAllocated);
        o.addProperty("prehistory_days", s.prehistoryDays);
        o.addProperty("day", s.day);
        o.addProperty("sect_stipend_month", s.sectStipendMonth);
        o.add("sect_tournaments", s.tournaments.write());
        o.addProperty("next_person_id", s.nextPersonId);
        o.addProperty("next_sect_id", s.nextSectId);
        o.addProperty("next_event_id", s.nextEventId);
        JsonObject sch = new JsonObject();
        if (s.scheduler.lastCalendarDay() != SettlementScheduler.UNANCHORED) {
            sch.addProperty("last_calendar_day", s.scheduler.lastCalendarDay());
        }
        sch.addProperty("pending_days", s.scheduler.pendingDays());
        sch.addProperty("paused", s.scheduler.paused());
        o.add("scheduler", sch);
        JsonArray regions = new JsonArray();
        for (RegionState r : s.regions.values()) {
            JsonObject ro = new JsonObject();
            ro.addProperty("id", r.id);
            ro.addProperty("richness", r.richness);
            regions.add(ro);
        }
        o.add("regions", regions);
        JsonArray sects = new JsonArray();
        for (Sect sect : s.sects.values()) {
            sects.add(sect(sect));
        }
        o.add("sects", sects);
        JsonArray lost = new JsonArray();
        for (LostHeritage h : s.lostHeritages) {
            JsonObject lo = new JsonObject();
            lo.addProperty("heritage", h.heritageId());
            lo.addProperty("sect", h.sectId());
            lo.addProperty("day", h.day());
            lost.add(lo);
        }
        o.add("lost_heritages", lost);
        JsonArray players = new JsonArray();
        for (PlayerMember m : s.playerMembers.values()) {
            players.add(playerMember(m));
        }
        o.add("player_members", players);
        o.add("social", SocialCodec.write(s.social));
        o.add("life", LifeCodec.write(s.life));
        o.add("commerce", com.example.yuanxian.sim.commerce.CommerceCodec.write(s.commerce));
        o.add("combat", com.example.yuanxian.sim.combat.NpcCombatCodec.write(s.combat));
        JsonArray persons = new JsonArray();
        for (Person p : s.persons.values()) {
            persons.add(person(p, realms));
        }
        o.add("persons", persons);
        JsonArray tombs = new JsonArray();
        for (Tombstone t : s.tombstones.values()) {
            tombs.add(tombstone(t, realms));
        }
        o.add("tombstones", tombs);
        JsonArray chronicle = new JsonArray();
        for (SimEvent e : s.chronicle) {
            chronicle.add(event(e));
        }
        o.add("chronicle", chronicle);
        return o;
    }

    private static JsonObject playerMember(PlayerMember m) {
        JsonObject o = new JsonObject();
        o.addProperty("player", m.playerId);
        m.mentorship.save(o, GSON);
        o.add("stipend", stipend(m.stipend));
        if (!m.promotionBooks.isEmpty()) o.add("promotion_books", GSON.toJsonTree(m.promotionBooks));
        o.addProperty("elder_trial_passed", m.elderTrialPassed);
        if (m.elderTrial != null) {
            var t = m.elderTrial; var trial = new JsonObject();
            trial.addProperty("attempt", t.attempt()); trial.addProperty("target", t.target());
            trial.addProperty("dimension", t.dimension()); trial.addProperty("x", t.x());
            trial.addProperty("y", t.y()); trial.addProperty("z", t.z()); trial.addProperty("deadline", t.deadline());
            o.add("elder_trial", trial);
        }
        o.addProperty("name", m.playerName);
        o.addProperty("sect", m.sectId);
        o.addProperty("rank", m.rank);
        o.addProperty("joined_day", m.joinedDay);
        o.addProperty("master", m.masterId);
        o.add("sect_contributions", GSON.toJsonTree(m.sectContributions));
        o.addProperty("town_supply_rep", m.townSupplyRep);
        o.add("sect_supply_rep", GSON.toJsonTree(m.sectSupplyRep));
        o.add("supply_quotas", GSON.toJsonTree(m.supplyQuotas));
        o.add("once_supply_goods", GSON.toJsonTree(m.onceSupplyGoods));
        if (m.bookOrder != null) o.add("book_order", GSON.toJsonTree(m.bookOrder));
        o.add("commissioned_manuals", GSON.toJsonTree(m.commissionedManuals));
        o.add("guest_manuals", GSON.toJsonTree(m.guestManuals));
        o.add("sect_monthly_contrib", GSON.toJsonTree(m.sectMonthlyContrib));
        o.addProperty("jianghu_reputation", m.jianghuReputation);
        if (m.taskReward != null) o.add("task_reward", reward(m.taskReward));
        JsonArray taskDays = new JsonArray();
        m.townTaskDays.forEach((site, day) -> { var d = new JsonObject(); d.addProperty("site", site); d.addProperty("day", day); taskDays.add(d); });
        o.add("town_task_days", taskDays);
        if (m.townTask != null) {
            var t = m.townTask; var a = new JsonObject();
            a.addProperty("task", t.taskId()); a.addProperty("site", t.siteId()); a.addProperty("region", t.regionId());
            a.addProperty("day", t.day()); a.addProperty("progress", t.progress()); a.add("reward", reward(t.reward()));
            o.add("town_task", a);
        }
        JsonArray borrowed = new JsonArray();
        m.borrowed.forEach(borrowed::add);
        o.add("borrowed", borrowed);
        JsonArray standings = new JsonArray();
        m.standings.forEach((sect, value) -> {
            JsonObject so = new JsonObject();
            so.addProperty("sect", sect);
            so.addProperty("value", value);
            standings.add(so);
        });
        o.add("standings", standings);
        o.addProperty("left_sect", m.leftSectId);
        o.addProperty("left_day", m.leftDay);
        o.addProperty("realm", m.realmId);
        o.addProperty("stage", m.stageIndex);
        o.addProperty("awakened", m.awakened);
        o.addProperty("root_peak", m.rootPeak);
        o.addProperty("task", m.taskId);
        o.addProperty("task_progress", m.taskProgress);
        o.addProperty("task_target", m.taskTargetSectId);
        o.addProperty("task_year", m.taskYear);
        return o;
    }

    private static JsonObject reward(com.example.yuanxian.sim.economy.TaskReward r) {
        var result = new JsonObject(); result.addProperty("contribution", r.contribution()); result.addProperty("reputation", r.reputation());
        var stones = new JsonArray(); r.stones().forEach((kind, count) -> { var row = new JsonObject(); row.addProperty("kind", kind); row.addProperty("count", count); stones.add(row); });
        result.add("stones", stones); return result;
    }

    private static com.example.yuanxian.sim.economy.TaskReward readReward(Obj o) {
        var stones = new java.util.TreeMap<String, Integer>();
        for (var row : o.objects("stones")) if (stones.put(row.str("kind"), row.integer("count")) != null) throw new SimFormatException("重复灵石奖励");
        return new com.example.yuanxian.sim.economy.TaskReward(o.integer("contribution"), o.integer("reputation"), stones);
    }

    private static JsonObject sect(Sect s) {
        JsonObject o = new JsonObject();
        o.addProperty("id", s.id);
        o.addProperty("name", s.name);
        o.addProperty("region", s.homeRegionId);
        o.addProperty("tier", s.tierId);
        o.addProperty("gate_x", s.gateX);
        o.addProperty("gate_z", s.gateZ);
        o.addProperty("gate_realized", s.gateRealized);
        o.addProperty("founder", s.founderId);
        o.addProperty("founded_day", s.foundedDay);
        o.addProperty("master", s.masterId);
        o.addProperty("master_since", s.masterSinceDay);
        o.addProperty("resources", s.resources);
        if (s.procurement != null) o.add("procurement", GSON.toJsonTree(s.procurement));
        o.addProperty("prestige", s.prestige);
        o.addProperty("signature_technique", s.signatureTechniqueId);
        o.addProperty("basic_technique", s.basicTechniqueId);
        o.addProperty("heritage", s.heritageId);
        if (s.heritageRootSectId >= 0) o.addProperty("heritage_root", s.heritageRootSectId);
        JsonArray rel = new JsonArray();
        for (SectRelation r : s.relations.values()) {
            JsonObject ro = new JsonObject();
            ro.addProperty("other", r.other);
            ro.addProperty("value", r.value);
            ro.addProperty("state", r.state);
            ro.addProperty("cause", r.causeEventId);
            ro.addProperty("since", r.sinceDay);
            ro.addProperty("score", r.score);
            ro.addProperty("tribute_until", r.tributeUntilDay);
            ro.addProperty("last_war_end", r.lastWarEndDay);
            ro.addProperty("last_battle", r.lastBattleDay);
            ro.addProperty("no_war_until", r.noWarUntilDay);
            ro.addProperty("last_champion_a", r.lastChampionA);
            ro.addProperty("last_champion_b", r.lastChampionB);
            rel.add(ro);
        }
        o.add("relations", rel);
        o.addProperty("state", s.state);
        o.addProperty("destroyed_day", s.destroyedDay);
        o.addProperty("parent", s.parentSectId);
        o.addProperty("decline_since", s.declineSinceDay);
        o.addProperty("decline_cause", s.declineCauseEventId);
        o.addProperty("victories", s.victories);
        o.addProperty("vacancy_cause", s.vacancyCauseEventId);
        return o;
    }

    private static JsonObject person(Person p, RealmTable realms) {
        JsonObject o = new JsonObject();
        o.addProperty("id", p.id);
        o.add("stipend", stipend(p.stipend));
        JsonObject manuals = new JsonObject();
        p.purchasedManuals.forEach(manuals::addProperty);
        o.add("purchased_manuals", manuals);
        if (!p.teachings.isEmpty()) o.add("teachings", GSON.toJsonTree(p.teachings));
        if (p.lastTreatment != Long.MIN_VALUE) o.addProperty("last_treatment", p.lastTreatment);
        if (p.lastSupplyMonth >= 0) o.addProperty("last_supply_month", p.lastSupplyMonth);
        o.addProperty("surname", p.surname);
        o.addProperty("given", p.given);
        o.addProperty("gender", p.gender);
        o.addProperty("birth", p.birthDay);
        o.add("root", ints(p.root));
        o.addProperty("root_event", p.rootEventId);
        o.add("aptitudes", p.aptitudes.toJson());
        o.addProperty("realm", realms.get(p.realm).id());
        o.addProperty("stage", p.stage);
        o.addProperty("prodigy", p.prodigy);
        o.add("fates", p.fates.toJson());
        o.addProperty("fate_runtime", p.fateRuntime);
        o.addProperty("foundation_quality", p.foundationQuality);
        o.addProperty("golden_core_quality", p.goldenCoreQuality);
        if (p.nascentShattered) o.addProperty("nascent_shattered", true);
        if (p.nascentReformsOn != Long.MAX_VALUE) o.addProperty("nascent_reforms_on", p.nascentReformsOn);
        if (p.nascentGraceUntil != Long.MIN_VALUE) o.addProperty("nascent_grace_until", p.nascentGraceUntil);
        o.addProperty("spiritual_power", p.spiritualPower);
        o.addProperty("progress", p.progress);
        o.addProperty("failures", p.failures);
        o.addProperty("bonus_lifespan", p.bonusLifespanYears);
        o.addProperty("lifespan_event", p.lifespanEventId);
        o.addProperty("sect", p.sectId);
        o.addProperty("rank", p.rank);
        o.addProperty("master", p.masterId);
        o.addProperty("joined", p.joinedDay);
        o.addProperty("region", p.regionId);
        o.addProperty("status", p.status);
        o.addProperty("status_until", p.statusUntil);
        o.addProperty("home", p.homeRegionId);
        if (p.awaitingCapitalHome) o.addProperty("awaiting_capital_home", true);
        o.addProperty("dest", p.destRegionId);
        o.add("traits", ints(new int[] {p.ambition, p.aggression, p.caution, p.wanderlust, p.loyalty}));
        JsonArray rel = new JsonArray();
        for (Relation r : p.relations) {
            JsonArray ra = new JsonArray();
            ra.add(r.other);
            ra.add(r.kind);
            ra.add(r.strength);
            ra.add(r.causeEventId);
            if (!r.reason.isEmpty()) {
                ra.add(r.reason);
            }
            rel.add(ra);
        }
        o.add("relations", rel);
        o.addProperty("technique", p.techniqueId);
        o.addProperty("technique_event", p.techniqueEventId);
        if (!p.hearts.equals(com.example.yuanxian.sim.cultivation.NpcHeartLoadout.EMPTY)) {
            JsonObject hearts = new JsonObject();
            JsonArray found = new JsonArray();
            p.hearts.found().forEach(found::add);
            JsonArray learned = new JsonArray();
            p.hearts.learned().forEach(learned::add);
            hearts.add("found", found);
            hearts.add("learned", learned);
            hearts.addProperty("attack", p.hearts.attack());
            hearts.addProperty("defense", p.hearts.defense());
            hearts.addProperty("spirit", p.hearts.spirit());
            o.add("hearts", hearts);
        }
        JsonArray boons = new JsonArray();
        for (Boon b : p.boons) {
            JsonArray ba = new JsonArray();
            ba.add(b.kind);
            ba.add(b.refId);
            ba.add(b.amount);
            ba.add(b.sourceEventId);
            boons.add(ba);
        }
        o.add("boons", boons);
        o.addProperty("injury", p.injury);
        o.addProperty("injury_event", p.injuryEventId);
        o.addProperty("injurer", p.injurerId);
        o.addProperty("dao_name", p.daoName);
        o.addProperty("quarry", p.quarryId);
        o.addProperty("insight_day", p.insightDay);
        o.addProperty("journeys", p.journeys);
        o.addProperty("kills", p.kills);
        o.addProperty("fortunes", p.fortunes);
        return o;
    }

    private static JsonObject tombstone(Tombstone t, RealmTable realms) {
        JsonObject o = new JsonObject();
        o.addProperty("id", t.id);
        o.addProperty("name", t.name);
        o.addProperty("title", t.title);
        o.addProperty("dao_name", t.daoName);
        o.addProperty("gender", t.gender);
        o.addProperty("sect", t.sectId);
        o.addProperty("rank", t.rank);
        o.addProperty("root_grade", t.rootGrade);
        o.addProperty("realm", realms.get(t.realm).id());
        o.addProperty("stage", t.stage);
        o.addProperty("prodigy", t.prodigy);
        o.add("fates", t.fates.toJson());
        o.addProperty("foundation_quality", t.foundationQuality);
        o.addProperty("golden_core_quality", t.goldenCoreQuality);
        o.addProperty("birth", t.birthDay);
        o.addProperty("death", t.deathDay);
        o.addProperty("cause", t.cause);
        o.addProperty("killer", t.killerId);
        o.addProperty("killer_actor", t.killerActor);
        o.addProperty("killer_name", t.killerName);
        o.addProperty("combat_epoch", t.combatEpoch);
        o.addProperty("death_event", t.deathEventId);
        o.addProperty("master", t.masterId);
        o.addProperty("technique", t.techniqueId);
        o.addProperty("technique_grade", t.techniqueGrade);
        return o;
    }

    public static JsonObject event(SimEvent e) {
        JsonObject o = new JsonObject();
        o.addProperty("id", e.id());
        o.addProperty("day", e.day());
        o.addProperty("type", e.type());
        o.addProperty("importance", e.importance());
        JsonArray actors = new JsonArray();
        e.actors().forEach(actors::add);
        o.add("actors", actors);
        JsonArray sects = new JsonArray();
        e.sects().forEach(sects::add);
        o.add("sects", sects);
        o.addProperty("region", e.regionId());
        o.addProperty("cause", e.causeId());
        o.addProperty("key", e.textKey());
        JsonArray params = new JsonArray();
        e.params().forEach(params::add);
        o.add("params", params);
        return o;
    }

    private static JsonArray ints(int[] values) {
        JsonArray a = new JsonArray();
        for (int v : values) {
            a.add(v);
        }
        return a;
    }

    // ------------------------------------------------------------------ reading

    public static WorldState fromBytes(byte[] bytes, RealmTable realms) {
        return fromBytes(bytes,realms,com.example.yuanxian.sim.fate.NpcFatePool.bundled());
    }

    public static WorldState fromBytes(byte[] bytes, RealmTable realms,com.example.yuanxian.sim.fate.NpcFatePool pool) {
        return fromBytes(bytes, realms, pool, com.example.yuanxian.sim.data.NpcHeartCatalogue.bundled());
    }

    public static WorldState fromBytes(byte[] bytes, RealmTable realms, com.example.yuanxian.sim.fate.NpcFatePool pool,
            com.example.yuanxian.sim.data.NpcHeartCatalogue hearts) {
        if (bytes == null || bytes.length == 0) {
            throw new SimFormatException("empty payload");
        }
        JsonElement root;
        try {
            root = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
        } catch (JsonParseException e) {
            throw new SimFormatException("not valid JSON: " + e.getMessage(), e);
        }
        if (!root.isJsonObject()) {
            throw new SimFormatException("top level must be a JSON object");
        }
        Obj o = new Obj(root.getAsJsonObject(), "");
        String format = o.str("format");
        if (!FORMAT.equals(format)) {
            throw new SimFormatException("unknown format \"" + format + "\" (expected " + FORMAT + ")");
        }
        int version = o.integer("version");
        if (version > VERSION) {
            throw new SimFormatException("saved by a newer world-sim format version " + version
                    + "; this build reads up to version " + VERSION + ". Refusing to load rather than lose data.");
        }
        if (version != VERSION) throw new SimFormatException("unsupported world-sim format version " + version + "; expected " + VERSION);
        if (version < 1) {
            throw new SimFormatException("invalid format version " + version);
        }
        try {
            return read(o, realms, pool, hearts);
        } catch (IllegalArgumentException | IllegalStateException | ClassCastException
                 | UnsupportedOperationException | IndexOutOfBoundsException e) {
            throw new SimFormatException("malformed payload: " + e.getMessage(), e);
        }
    }

    private static WorldState read(Obj o, RealmTable realms, com.example.yuanxian.sim.fate.NpcFatePool pool,
            com.example.yuanxian.sim.data.NpcHeartCatalogue hearts) {
        WorldState s = new WorldState();
        s.seed = o.lng("seed");
        s.tierId = o.str("tier");
        s.genesisDaysPerYear = o.integer("genesis_days_per_year");
        s.openingRosterAllocated = o.optBool("opening_roster_allocated", false);
        s.prehistoryDays = o.lng("prehistory_days");
        s.day = o.lng("day");
        s.sectStipendMonth = o.lng("sect_stipend_month");
        if (s.sectStipendMonth < -1) throw new SimFormatException("invalid sect stipend month");
        s.tournaments = com.example.yuanxian.sim.sect.SectTournament.read(o.obj("sect_tournaments").json);
        s.nextPersonId = o.integer("next_person_id");
        s.nextSectId = o.integer("next_sect_id");
        s.nextEventId = o.lng("next_event_id");
        Obj sch = o.obj("scheduler");
        s.scheduler = new SettlementScheduler(
                sch.optLong("last_calendar_day", SettlementScheduler.UNANCHORED),
                sch.optInt("pending_days", 0), sch.optBool("paused", false));
        for (Obj r : o.objects("regions")) {
            RegionState rs = new RegionState(r.str("id"));
            rs.richness = r.optInt("richness", 100);
            s.regions.put(rs.id, rs);
        }
        for (Obj so : o.objects("sects")) {
            Sect sect = readSect(so);
            s.sects.put(sect.id, sect);
        }
        for (Sect sect : s.sects.values()) {
            if (sect.heritageRootSectId < 0) continue;
            Sect root = s.sects.get(sect.heritageRootSectId);
            Sect parent = s.sects.get(sect.parentSectId);
            if (root == null || root.heritageRootSectId >= 0 || root.heritageId.isEmpty()
                    || !root.tierId.equals("main") || parent == null
                    || !sect.heritageId.isEmpty() || !sect.basicTechniqueId.isEmpty() || !sect.signatureTechniqueId.isEmpty()
                    || !(sect.tierId.equals("headquarters") && parent == root
                    || sect.tierId.equals("branch") && parent.tierId.equals("headquarters")
                    && parent.heritageRootSectId == root.id))
                throw new SimFormatException("invalid shared sect heritage for " + sect.id);
        }
        for (Obj lo : o.optObjects("lost_heritages")) {
            s.lostHeritages.add(new LostHeritage(lo.str("heritage"), lo.optInt("sect", -1), lo.lng("day")));
        }
        for (Obj mo : o.optObjects("player_members")) {
            PlayerMember m = readPlayerMember(mo);
            for (var entry : m.sectSupplyRep.entrySet()) {
                Sect target = s.sects.get(entry.getKey());
                if (target == null || entry.getValue() > com.example.yuanxian.sim.commerce.SupplyRules.get()
                        .sectTiers().get(target.tierId).getLast().points())
                    throw new SimFormatException("宗门供货信誉超出档位");
            }
            if (s.playerMembers.put(m.playerId, m) != null) {
                throw new SimFormatException("player_members lists player \"" + m.playerId + "\" twice");
            }
        }
        s.social = SocialCodec.read(o.has("social") ? o.obj("social").json : null);
        if (o.integer("version") < 4) SocialEngine.backfillMembers(s.social, s);
        if (o.integer("version") >= 8 && (!o.has("life") || !o.obj("life").has("story_actors")))
            throw new SimFormatException("version 8 requires life.story_actors");
        if (o.integer("version") >= 10 && o.obj("life").integer("schema") != LifeCodec.SCHEMA)
            throw new SimFormatException("version 10 requires life schema " + LifeCodec.SCHEMA);
        if (o.integer("version") == 9 && o.obj("life").integer("schema") != 2)
            throw new SimFormatException("version 9 requires life schema 2");
        s.life = LifeCodec.read(o.has("life") ? o.obj("life").json : null);
        if (o.integer("version") >= 6 && !o.has("commerce")) throw new SimFormatException("version 6 requires commerce state");
        s.commerce = com.example.yuanxian.sim.commerce.CommerceCodec.read(o.has("commerce") ? o.obj("commerce").json : null, s);
        for (Obj po : o.objects("persons")) {
            Person p = readPerson(po, realms, pool, hearts);
            s.persons.put(p.id, p);
        }
        for (Obj to : o.objects("tombstones")) {
            Tombstone t = readTombstone(to, realms);
            s.tombstones.put(t.id, t);
        }
        if (o.integer("version") >= 5 && !o.has("combat")) throw new SimFormatException("version 5 requires combat state");
        s.combat = com.example.yuanxian.sim.combat.NpcCombatCodec.read(o.has("combat") ? o.obj("combat").json : null, s);
        long lastId = 0;
        for (Obj eo : o.objects("chronicle")) {
            SimEvent e = readEvent(eo);
            if (e.id() <= lastId) {
                throw new SimFormatException("chronicle ids must increase (" + e.id() + " after " + lastId + ")");
            }
            lastId = e.id();
            s.chronicle.add(e);
        }
        if (s.nextEventId <= lastId) {
            throw new SimFormatException("next_event_id " + s.nextEventId + " is not above the last event " + lastId);
        }
        return s;
    }

    private static PlayerMember readPlayerMember(Obj o) {
        PlayerMember m = new PlayerMember();
        m.playerId = o.str("player");
        readStipend(o.obj("stipend"), m.stipend);
        if (o.has("mentorship")) m.mentorship.load(o.obj("mentorship").json, GSON);
        if (o.has("promotion_books")) {
            for (var row : o.objects("promotion_books")) {
                var book = new com.example.yuanxian.sim.sect.PromotionBook(
                        row.lng("event"), row.str("aptitude"), row.integer("tier"));
                if (!m.promotionBooks.isEmpty() && book.event() <= m.promotionBooks.getLast().event())
                    throw new SimFormatException("宗门晋升奖励回执重复或顺序错误");
                m.promotionBooks.add(book);
            }
        }
        m.elderTrialPassed = o.bool("elder_trial_passed");
        if (o.has("elder_trial")) {
            var t = o.obj("elder_trial");
            m.elderTrial = new com.example.yuanxian.sim.sect.ElderAssessment.Trial(t.str("attempt"), t.str("target"),
                    t.str("dimension"), t.integer("x"), t.integer("y"), t.integer("z"), t.lng("deadline"));
        }
        m.playerName = o.optStr("name", "");
        m.sectId = o.optInt("sect", -1);
        m.rank = o.optStr("rank", "outer");
        m.joinedDay = o.optLong("joined_day", -1);
        m.masterId = o.optInt("master", -1);
        readSectLedger(o.obj("sect_contributions"), m.sectContributions);
        m.townSupplyRep = o.integer("town_supply_rep");
        int maxRep = com.example.yuanxian.sim.commerce.SupplyRules.get().townTiers().getLast().points();
        if (m.townSupplyRep < 0 || m.townSupplyRep > maxRep) throw new SimFormatException("商行信誉无效");
        readSectLedger(o.obj("sect_supply_rep"), m.sectSupplyRep);
        o.obj("supply_quotas").json.entrySet().forEach(entry -> m.supplyQuotas.put(entry.getKey(), GSON.fromJson(
                entry.getValue(), com.example.yuanxian.sim.commerce.ProductionOrders.Purchase.class)));
        if (o.has("book_order")) m.bookOrder = GSON.fromJson(o.obj("book_order").json,
                com.example.yuanxian.sim.commerce.TownSupplyEngine.BookOrder.class);
        o.arr("once_supply_goods").forEach(value -> m.onceSupplyGoods.add(value.getAsString()));
        o.arr("commissioned_manuals").forEach(value -> m.commissionedManuals.add(value.getAsString()));
        o.arr("guest_manuals").forEach(value -> m.guestManuals.add(value.getAsString()));
        o.obj("sect_monthly_contrib").json.entrySet().forEach(entry -> m.sectMonthlyContrib.put(
                Integer.parseInt(entry.getKey()), GSON.fromJson(entry.getValue(),
                        com.example.yuanxian.sim.economy.SectSupplyEngine.MonthCredit.class)));
        m.jianghuReputation = o.integer("jianghu_reputation");
        if (m.jianghuReputation < 0) throw new SimFormatException("负贡献或声望");
        if (o.has("task_reward")) m.taskReward = readReward(o.obj("task_reward"));
        for (var row : o.objects("town_task_days")) {
            String site = row.str("site"); long day = row.lng("day");
            if (!site.matches("[a-z0-9_]{1,96}") || day < 0 || m.townTaskDays.put(site, day) != null || m.townTaskDays.size() > 512)
                throw new SimFormatException("江湖事务日期无效");
        }
        if (o.has("town_task")) {
            var a = o.obj("town_task"); m.townTask = new com.example.yuanxian.sim.economy.TownAssignment(a.str("task"), a.str("site"), a.str("region"),
                    a.lng("day"), a.integer("progress"), readReward(a.obj("reward")));
        }
        if (o.has("borrowed")) {
            for (JsonElement b : o.arr("borrowed")) {
                m.borrowed.add(b.getAsString());
            }
        }
        for (Obj so : o.optObjects("standings")) {
            m.standings.put(so.integer("sect"), so.integer("value"));
        }
        m.leftSectId = o.optInt("left_sect", -1);
        m.leftDay = o.optLong("left_day", -1);
        m.realmId = o.optStr("realm", "mortal");
        m.stageIndex = o.optInt("stage", 0);
        m.awakened = o.optBool("awakened", false);
        m.rootPeak = o.optInt("root_peak", 0);
        m.taskId = o.optStr("task", "");
        m.taskProgress = o.optInt("task_progress", 0);
        m.taskTargetSectId = o.optInt("task_target", -1);
        m.taskYear = o.optLong("task_year", -1);
        return m;
    }

    private static void readSectLedger(Obj source, java.util.Map<Integer, Integer> target) {
        for (var entry : source.json.entrySet()) {
            int sect = Integer.parseInt(entry.getKey());
            int value = source.integer(entry.getKey());
            if (sect < 0 || value < 0 || target.putIfAbsent(sect, value) != null)
                throw new SimFormatException("宗门供货账本无效");
        }
    }

    private static Sect readSect(Obj o) {
        Sect s = new Sect();
        s.id = o.integer("id");
        s.name = o.str("name");
        s.homeRegionId = o.str("region");
        s.tierId = o.str("tier");
        if (!com.example.yuanxian.sim.data.SectProgressionRules.IDS.contains(s.tierId))
            throw new SimFormatException("unknown sect tier " + s.tierId);
        s.gateX = o.integer("gate_x");
        s.gateZ = o.integer("gate_z");
        s.gateRealized = o.optBool("gate_realized", false);
        s.founderId = o.optInt("founder", -1);
        s.foundedDay = o.lng("founded_day");
        s.masterId = o.integer("master");
        s.masterSinceDay = o.optLong("master_since", 0);
        s.resources = o.optDouble("resources", 0.0);
        s.prestige = o.optDouble("prestige", 0.0);
        s.signatureTechniqueId = o.optStr("signature_technique", "");
        s.basicTechniqueId = o.optStr("basic_technique", "");
        s.heritageId = o.optStr("heritage", "");
        s.heritageRootSectId = o.optInt("heritage_root", -1);
        for (Obj r : o.optObjects("relations")) {
            SectRelation rel = new SectRelation(r.integer("other"));
            rel.value = r.optInt("value", 0);
            rel.state = r.optStr("state", SectRelation.NONE);
            rel.causeEventId = r.optLong("cause", -1);
            rel.sinceDay = r.optLong("since", -1);
            rel.score = r.optInt("score", 0);
            rel.tributeUntilDay = r.optLong("tribute_until", -1);
            rel.lastWarEndDay = r.optLong("last_war_end", -1);
            rel.lastBattleDay = r.optLong("last_battle", -1);
            rel.noWarUntilDay = r.optLong("no_war_until", -1);
            rel.lastChampionA = r.optInt("last_champion_a", -1);
            rel.lastChampionB = r.optInt("last_champion_b", -1);
            s.relations.put(rel.other, rel);
        }
        if (o.has("procurement")) s.procurement = GSON.fromJson(o.obj("procurement").json,
                com.example.yuanxian.sim.economy.SectSupplyEngine.Procurement.class);
        s.state = o.str("state");
        s.destroyedDay = o.optLong("destroyed_day", -1);
        s.parentSectId = o.optInt("parent", -1);
        s.declineSinceDay = o.optLong("decline_since", -1);
        s.declineCauseEventId = o.optLong("decline_cause", -1);
        s.victories = o.optInt("victories", 0);
        s.vacancyCauseEventId = o.optLong("vacancy_cause", -1);
        return s;
    }

    private static Person readPerson(Obj o, RealmTable realms, com.example.yuanxian.sim.fate.NpcFatePool pool,
            com.example.yuanxian.sim.data.NpcHeartCatalogue catalogue) {
        Person p = new Person();
        p.id = o.integer("id");
        readStipend(o.obj("stipend"), p.stipend);
        if (o.has("teachings")) {
            var studies = o.obj("teachings");
            for (String id : studies.json.keySet()) {
                var path = com.example.yuanxian.sim.mentorship.MentorRules.get().path(id);
                int count = studies.integer(id);
                if (count <= 0 || count > path.volumes().size()) throw new SimFormatException("无效的师传卷数");
                p.teachings.put(id, count);
            }
        }
        p.lastTreatment = o.optLong("last_treatment", Long.MIN_VALUE);
        p.lastSupplyMonth = o.optLong("last_supply_month", -1);
        var manuals = o.obj("purchased_manuals").json;
        if (manuals.size() > Person.PURCHASED_MANUAL_LIMIT) throw new SimFormatException("NPC manual limit");
        manuals.entrySet().forEach(entry -> {
            var studied = entry.getValue();
            if (entry.getKey().length() > 128 || !entry.getKey().matches("[a-z0-9_.-]+:[a-z0-9_./-]+")
                    || !studied.isJsonPrimitive() || !studied.getAsJsonPrimitive().isBoolean())
                throw new SimFormatException("invalid purchased NPC manual");
            p.purchasedManuals.put(entry.getKey(), studied.getAsBoolean());
        });
        p.surname = o.str("surname");
        p.given = o.str("given");
        p.gender = o.optStr("gender", "m");
        p.birthDay = o.lng("birth");
        p.root = o.intArray("root", 5);
        p.rootEventId = o.optLong("root_event", -1);
        p.aptitudes = com.example.yuanxian.aptitude.AptitudeValues.fromJson(o.obj("aptitudes").json);
        for (int value : p.root) if (value < 0) throw new SimFormatException("Negative NPC root aptitude");
        p.realm = realmIndex(realms, o.str("realm"), "person " + p.id);
        p.stage = o.integer("stage");
        if (p.stage < 0 || p.stage > realms.get(p.realm).lastStage()) {
            throw new SimFormatException("person " + p.id + " has stage " + p.stage + " outside realm " + realms.get(p.realm).id());
        }
        p.progress = o.dbl("progress");
        p.prodigy = o.bool("prodigy");
        p.fates = readFates(o, p.prodigy);
        p.fateRuntime = o.str("fate_runtime");
        if (p.fateRuntime.length() > 65536) throw new SimFormatException("NPC fate runtime is too large");
        p.fates.validateRuntime(p.fateRuntime);
        p.foundationQuality = o.integer("foundation_quality");
        p.goldenCoreQuality = o.integer("golden_core_quality");
        p.nascentShattered = o.optBool("nascent_shattered", false);
        p.nascentReformsOn = o.optLong("nascent_reforms_on", Long.MAX_VALUE);
        p.nascentGraceUntil = o.optLong("nascent_grace_until", Long.MIN_VALUE);
        int nascent = realms.indexOf("nascent_soul");
        if ((p.nascentShattered || p.nascentGraceUntil != Long.MIN_VALUE) && (nascent < 0 || p.realm < nascent)
                || p.nascentReformsOn != Long.MAX_VALUE && !p.nascentShattered)
            throw new SimFormatException("Invalid nascent state for person " + p.id);
        p.spiritualPower = o.lng("spiritual_power");
        if (o.has("hearts")) {
            var hearts = o.obj("hearts");
            p.hearts = new com.example.yuanxian.sim.cultivation.NpcHeartLoadout(hearts.strings("found"),
                    hearts.strings("learned"), hearts.str("attack"), hearts.str("defense"), hearts.str("spirit"));
            for (String id : p.hearts.learned()) if (catalogue.get(id) == null)
                throw new SimFormatException("person " + p.id + " has unknown learned heart " + id);
            for (String id : p.hearts.found()) if (catalogue.get(id) == null)
                throw new SimFormatException("person " + p.id + " has unknown heart manual " + id);
            for (String slot : List.of("attack", "defense", "spirit")) {
                String id = p.hearts.equipped(slot);
                if (!id.isEmpty() && !catalogue.get(id).slot().equals(slot))
                    throw new SimFormatException("person " + p.id + " has a heart in the wrong slot " + id);
            }
        }
        com.example.yuanxian.sim.engine.NpcCultivation.validate(realms, p, pool, catalogue.capacity(p.hearts.spirit()));
        p.failures = o.optInt("failures", 0);
        p.bonusLifespanYears = o.optInt("bonus_lifespan", 0);
        p.lifespanEventId = o.optLong("lifespan_event", -1);
        p.sectId = o.optInt("sect", -1);
        p.rank = o.optStr("rank", "rogue");
        p.masterId = o.optInt("master", -1);
        p.joinedDay = o.optLong("joined", 0);
        p.regionId = o.str("region");
        p.status = o.optStr("status", "at_sect");
        p.statusUntil = o.optLong("status_until", -1);
        p.homeRegionId = o.optStr("home", p.regionId);
        p.awaitingCapitalHome = o.optBool("awaiting_capital_home", false);
        p.destRegionId = o.optStr("dest", "");
        int[] traits = o.intArray("traits", 5);
        p.ambition = traits[0];
        p.aggression = traits[1];
        p.caution = traits[2];
        p.wanderlust = traits[3];
        p.loyalty = traits[4];
        for (JsonArray ra : o.optArrays("relations")) {
            Relation rel = new Relation(ra.get(0).getAsInt(), ra.get(1).getAsString(), ra.get(2).getAsInt(),
                    ra.get(3).getAsLong());
            if (ra.size() > 4) {
                rel.reason = ra.get(4).getAsString();
            }
            p.relations.add(rel);
        }
        p.techniqueId = o.optStr("technique", "");
        p.techniqueEventId = o.optLong("technique_event", -1);
        for (JsonArray ba : o.optArrays("boons")) {
            p.boons.add(new Boon(ba.get(0).getAsString(), ba.get(1).getAsString(), ba.get(2).getAsDouble(),
                    ba.get(3).getAsLong()));
        }
        p.injury = o.optInt("injury", 0);
        p.injuryEventId = o.optLong("injury_event", -1);
        p.injurerId = o.optInt("injurer", -1);
        p.daoName = o.optStr("dao_name", "");
        p.quarryId = o.optInt("quarry", -1);
        p.insightDay = o.optLong("insight_day", -1);
        p.journeys = o.optInt("journeys", 0);
        p.kills = o.optInt("kills", 0);
        p.fortunes = o.optInt("fortunes", 0);
        return p;
    }

    private static Tombstone readTombstone(Obj o, RealmTable realms) {
        Tombstone t = new Tombstone();
        t.id = o.integer("id");
        t.name = o.str("name");
        t.title = o.optStr("title", "");
        t.daoName = o.optStr("dao_name", "");
        t.gender = o.optStr("gender", "m");
        t.sectId = o.optInt("sect", -1);
        t.rank = o.optStr("rank", "rogue");
        t.rootGrade = o.optStr("root_grade", "");
        t.realm = realmIndex(realms, o.str("realm"), "tombstone " + t.id);
        t.stage = o.optInt("stage", 0);
        t.prodigy = o.bool("prodigy");
        t.fates = readFates(o, t.prodigy);
        t.foundationQuality = o.integer("foundation_quality");
        t.goldenCoreQuality = o.integer("golden_core_quality");
        if (t.foundationQuality < 0 || t.foundationQuality > 3 || t.goldenCoreQuality < 0 || t.goldenCoreQuality > 3)
            throw new SimFormatException("invalid tombstone cultivation qualities");
        t.birthDay = o.lng("birth");
        t.deathDay = o.lng("death");
        t.cause = o.optStr("cause", "");
        t.killerId = o.optInt("killer", -1);
        t.killerActor = o.optStr("killer_actor", t.killerId > 0 ? "npc:" + t.killerId : "");
        t.killerName = o.optStr("killer_name", "");
        t.combatEpoch = o.optLong("combat_epoch", 0);
        t.deathEventId = o.optLong("death_event", -1);
        t.masterId = o.optInt("master", -1);
        t.techniqueId = o.optStr("technique", "");
        t.techniqueGrade = o.optStr("technique_grade", "");
        return t;
    }

    private static SimEvent readEvent(Obj o) {
        List<Integer> actors = new ArrayList<>();
        for (JsonElement a : o.arr("actors")) {
            actors.add(a.getAsInt());
        }
        List<Integer> sects = new ArrayList<>();
        for (JsonElement a : o.arr("sects")) {
            sects.add(a.getAsInt());
        }
        List<String> params = new ArrayList<>();
        for (JsonElement a : o.arr("params")) {
            params.add(a.getAsString());
        }
        return new SimEvent(o.lng("id"), o.lng("day"), o.str("type"), o.integer("importance"), actors, sects,
                o.optStr("region", ""), o.optLong("cause", -1), o.str("key"), params);
    }

    private static JsonObject stipend(com.example.yuanxian.sim.sect.StipendAccount account) {
        JsonObject out = new JsonObject(); out.addProperty("through_month", account.throughMonth);
        for (String stone : com.example.yuanxian.sim.data.SectProgressionRules.STONES)
            out.addProperty(stone, account.balance().getOrDefault(stone, java.math.BigInteger.ZERO).toString());
        return out;
    }
    private static void readStipend(Obj object, com.example.yuanxian.sim.sect.StipendAccount account) {
        account.throughMonth = object.lng("through_month");
        if (account.throughMonth < -1) throw new SimFormatException("invalid stipend month");
        var stones = new java.util.TreeMap<String, java.math.BigInteger>();
        for (String stone : com.example.yuanxian.sim.data.SectProgressionRules.STONES) {
            String raw = object.str(stone);
            if (!raw.matches("0|[1-9][0-9]*")) throw new SimFormatException("invalid stipend quantity");
            stones.put(stone, new java.math.BigInteger(raw));
        }
        account.replace(stones);
    }

    private static int realmIndex(RealmTable realms, String id, String owner) {
        int index = realms.indexOf(id);
        if (index < 0) {
            throw new SimFormatException(owner + " has unknown realm \"" + id + "\"");
        }
        return index;
    }

    /** JSON object accessor that names the path in every error. */
    private static com.example.yuanxian.sim.fate.NpcFateRoll readFates(Obj object, boolean prodigy) {
        try {
            return com.example.yuanxian.sim.fate.NpcFateRoll.fromJson(object.obj("fates").json, prodigy);
        } catch (RuntimeException e) {
            throw new SimFormatException("invalid NPC fates at " + object.path + ": " + e.getMessage());
        }
    }

    private static final class Obj {
        private final JsonObject json;
        private final String path;

        Obj(JsonObject json, String path) {
            this.json = json;
            this.path = path;
        }

        private JsonElement req(String key) {
            JsonElement e = json.get(key);
            if (e == null || e.isJsonNull()) {
                throw new SimFormatException("missing field " + path + key);
            }
            return e;
        }

        private SimFormatException bad(String key, String expected) {
            return new SimFormatException("field " + path + key + " must be " + expected);
        }

        String str(String key) {
            JsonElement e = req(key);
            if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) {
                throw bad(key, "a string");
            }
            return e.getAsString();
        }

        long lng(String key) {
            JsonElement e = req(key);
            if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) {
                throw bad(key, "a number");
            }
            try {
                return e.getAsJsonPrimitive().getAsBigDecimal().longValueExact();
            } catch (ArithmeticException ex) {
                throw bad(key, "an integer");
            }
        }

        int integer(String key) {
            long v = lng(key);
            if (v < Integer.MIN_VALUE || v > Integer.MAX_VALUE) {
                throw bad(key, "a 32-bit integer");
            }
            return (int) v;
        }

        double dbl(String key) {
            JsonElement e = req(key);
            if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) {
                throw bad(key, "a number");
            }
            return e.getAsDouble();
        }

        boolean bool(String key) {
            JsonElement e = req(key);
            if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isBoolean()) throw bad(key, "a boolean");
            return e.getAsBoolean();
        }

        boolean has(String key) {
            return json.has(key) && !json.get(key).isJsonNull();
        }

        String optStr(String key, String def) {
            return has(key) ? str(key) : def;
        }

        int optInt(String key, int def) {
            return has(key) ? integer(key) : def;
        }

        long optLong(String key, long def) {
            return has(key) ? lng(key) : def;
        }

        double optDouble(String key, double def) {
            return has(key) ? dbl(key) : def;
        }

        boolean optBool(String key, boolean def) {
            if (!has(key)) {
                return def;
            }
            JsonElement e = json.get(key);
            if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isBoolean()) {
                throw bad(key, "true or false");
            }
            return e.getAsBoolean();
        }

        JsonArray arr(String key) {
            JsonElement e = req(key);
            if (!e.isJsonArray()) {
                throw bad(key, "a list");
            }
            return e.getAsJsonArray();
        }

        List<String> strings(String key) {
            JsonArray values = arr(key);
            if (values.size() > 1024) throw bad(key, "a list of at most 1024 strings");
            var strings = new ArrayList<String>(values.size());
            for (var value : values) {
                if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString())
                    throw bad(key, "a list of strings");
                strings.add(value.getAsString());
            }
            return strings;
        }

        Obj obj(String key) {
            JsonElement e = req(key);
            if (!e.isJsonObject()) {
                throw bad(key, "an object");
            }
            return new Obj(e.getAsJsonObject(), path + key + ".");
        }

        int[] intArray(String key, int size) {
            JsonArray a = arr(key);
            if (a.size() != size) {
                throw bad(key, "a list of " + size + " integers");
            }
            int[] out = new int[size];
            for (int i = 0; i < size; i++) {
                out[i] = a.get(i).getAsInt();
            }
            return out;
        }

        List<Obj> objects(String key) {
            return objectsOf(arr(key), key);
        }

        List<Obj> optObjects(String key) {
            return has(key) ? objectsOf(arr(key), key) : List.of();
        }

        private List<Obj> objectsOf(JsonArray a, String key) {
            List<Obj> out = new ArrayList<>(a.size());
            for (int i = 0; i < a.size(); i++) {
                if (!a.get(i).isJsonObject()) {
                    throw bad(key + "[" + i + "]", "an object");
                }
                out.add(new Obj(a.get(i).getAsJsonObject(), path + key + "[" + i + "]."));
            }
            return out;
        }

        List<JsonArray> optArrays(String key) {
            if (!has(key)) {
                return List.of();
            }
            JsonArray a = arr(key);
            List<JsonArray> out = new ArrayList<>(a.size());
            for (int i = 0; i < a.size(); i++) {
                if (!a.get(i).isJsonArray() || a.get(i).getAsJsonArray().size() < 4) {
                    throw bad(key + "[" + i + "]", "a list of at least 4 values");
                }
                out.add(a.get(i).getAsJsonArray());
            }
            return out;
        }
    }
}
