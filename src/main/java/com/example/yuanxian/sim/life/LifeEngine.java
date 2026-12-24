package com.example.yuanxian.sim.life;

import com.example.yuanxian.sim.engine.SimContext;
import com.example.yuanxian.sim.model.Person;
import com.example.yuanxian.sim.profession.ProfessionEngine;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Persistent short plans shared by embodied and distant residents. Mutated through WorldSim. */
public final class LifeEngine {
    public static final Set<String> ROLES = Set.of("innkeeper", "herbalist", "smith", "rogue", "visitor", "guide", "herb_child", "spirit_grower", "alchemist");
    public static final Set<String> PHASES = Set.of("waiting", "moving", "working");
    public static final Set<String> FAILURES = Set.of("facility_missing", "target_blocked", "path_unavailable",
            "path_timeout", "stuck", "target_unloaded", "too_far", "stale_target");

    private static final String AUCTION_VISIT = "tianheng_auction";
    private static final String HOUSEHOLD_STROLL = "household_stroll";

    private LifeEngine() { }

    public static boolean isStrolling(LifeResidentView resident) {
        return HOUSEHOLD_STROLL.equals(resident.reason()) && "waiting".equals(resident.phase());
    }

    public static void observeDaylight(SimContext ctx, double fraction) {
        if (!Double.isFinite(fraction) || fraction < 0 || fraction >= 1)
            throw new IllegalArgumentException("invalid_daylight_fraction");
        ctx.state.life.daylightFraction = fraction;
    }

    public static boolean merchantDaytime(SimContext ctx) {
        return merchantDaytime(ctx, Math.max(0, ctx.state.life.clockTicks));
    }

    private static boolean merchantDaytime(SimContext ctx, long at) {
        double fraction = ctx.state.life.daylightFraction;
        if (Double.isNaN(fraction))
            fraction = Math.floorMod(at, ctx.state.life.ticksPerDay) / (double) ctx.state.life.ticksPerDay;
        return fraction < rules(ctx).restStartFraction() || fraction >= rules(ctx).restEndFraction();
    }

    private static boolean merchant(SimContext ctx, LifeResident r) {
        return com.example.yuanxian.sim.commerce.CommerceRules.ROLES.contains(r.role)
                && ctx.state.commerce.markets.containsKey(r.siteId);
    }

    private static boolean onDuty(SimContext ctx, LifeResident r) { return r.role.equals("guide") || merchant(ctx, r); }
    private static String dutyActivity(LifeResident r) { return r.role.equals("guide") ? "social" : "work"; }

    /** Changing the sun changes intentions, never elapsed work or a paid recovery cooldown. */
    private static void reconcileShift(SimContext ctx, LifeResident r, long at) {
        if (StoryActors.protectedPerson(ctx.state, r.personId)) return;
        if (!onDuty(ctx, r) || "waiting".equals(r.phase) || AUCTION_VISIT.equals(r.reason)) return;
        boolean day = merchantDaytime(ctx, at);
        String activity = day ? dutyActivity(r) : "rest", target = day ? r.workId : r.homeId;
        if (r.activity.equals(activity) && r.targetId.equals(target)) return;
        r.revision = Math.incrementExact(r.revision);
        r.phase = "waiting";
        r.targetId = "";
        if (!r.activity.equals("brew")) r.recipeId = "";
        r.progressTicks = 0;
        r.requiredTicks = 0;
        r.pauseTicks = 0;
        r.retryAfter = at;
        r.reason = day ? "opening" : "closing";
    }

    public static boolean registerSite(SimContext ctx, LifeSite site) {
        LifeState state = ctx.state.life;
        LifeSite old = state.sites.get(site.id());
        if (site.equals(old)) return false;
        if (old != null) throw new IllegalArgumentException("site_already_bound");
        if (!ctx.hasRegion(site.regionId())) throw new IllegalArgumentException("unknown_region");
        if (state.sites.size() >= rules(ctx).maxSites()) throw new IllegalArgumentException("site_limit");
        if (site.places().size() > rules(ctx).maxPlacesPerSite()) throw new IllegalArgumentException("place_limit");
        state.sites.put(site.id(), site);
        LifeState.Supply supply = new LifeState.Supply();
        supply.treasury = rules(ctx).initialTreasury();
        state.supplies.put(site.id(), supply);
        return true;
    }

    public static boolean addPlace(SimContext ctx, String siteId, LifePlace place) {
        LifeSite site = requireSite(ctx, siteId);
        LifePlace old = site.place(place.id()).orElse(null);
        if (place.equals(old)) return false;
        if (old != null) throw new IllegalArgumentException("place_already_bound");
        if (site.places().size() >= rules(ctx).maxPlacesPerSite()) throw new IllegalArgumentException("place_limit");
        List<LifePlace> places = new ArrayList<>(site.places());
        places.add(place);
        ctx.state.life.sites.put(siteId, new LifeSite(site.id(), site.name(), site.dimension(), site.regionId(),
                site.anchorX(), site.anchorY(), site.anchorZ(), places));
        return true;
    }

    public static boolean assign(SimContext ctx, int id, String siteId, String role, String homeId, String workId) {
        Person person = ctx.state.persons.get(id);
        if (person == null) throw new IllegalArgumentException("npc_not_alive");
        LifeSite site = requireSite(ctx, siteId);
        if (!ROLES.contains(role)) throw new IllegalArgumentException("unknown_role");
        if (role.equals("guide") && ctx.state.life.guideAssignments.containsKey(siteId)
                && ctx.state.life.guideAssignments.get(siteId) != id) throw new IllegalArgumentException("guide_already_assigned");
        LifePlace home = site.place(homeId).orElseThrow(() -> new IllegalArgumentException("unknown_home"));
        LifePlace work = site.place(workId).orElseThrow(() -> new IllegalArgumentException("unknown_work"));
        if (role.equals("guide") && !Set.of("social", "entry").contains(work.kind()))
            throw new IllegalArgumentException("guide_work_must_be_social_or_entry");
        if (!"rest".equals(home.kind())) throw new IllegalArgumentException("home_must_be_rest");
        if (!Set.of("work", "gather", "cultivate", "market", "social", "entry", "garden").contains(work.kind())) {
            throw new IllegalArgumentException("invalid_work_kind");
        }
        if ((role.equals("herbalist") || role.equals("alchemist")) && !work.kind().equals("work"))
            throw new IllegalArgumentException("profession_work_must_be_work");
        if (role.equals("spirit_grower") && !work.kind().equals("garden"))
            throw new IllegalArgumentException("grower_work_must_be_garden");
        if (role.equals("herb_child") && !Set.of("gather", "garden").contains(work.kind()))
            throw new IllegalArgumentException("herb_child_work_must_be_gather_or_garden");
        LifeResident old = ctx.state.life.residents.get(id);
        if (old != null) {
            if (old.siteId.equals(siteId) && old.role.equals(role) && old.homeId.equals(homeId)
                    && old.workId.equals(workId)) return false;
            throw new IllegalArgumentException("resident_already_assigned");
        }
        if (!person.regionId.equals(site.regionId())) throw new IllegalArgumentException("npc_not_local");
        if (person.status.equals("travelling") || person.status.equals("secluded")) {
            throw new IllegalArgumentException("npc_not_settled");
        }
        long residents = ctx.state.life.residents.values().stream().filter(r -> r.siteId.equals(siteId)).count();
        if (residents >= rules(ctx).maxResidentsPerSite()) throw new IllegalArgumentException("resident_limit");
        long housed = ctx.state.life.residents.values().stream()
                .filter(r -> r.siteId.equals(siteId) && r.homeId.equals(homeId)).count();
        if (housed >= home.capacity()) throw new IllegalArgumentException("home_full");
        LifeResident resident = new LifeResident();
        resident.personId = id;
        resident.siteId = siteId;
        resident.role = role;
        resident.homeId = homeId;
        resident.workId = workId;
        resident.x = home.x(); resident.y = home.y(); resident.z = home.z();
        resident.coins = rules(ctx).initialCoins();
        var profession = ProfessionEngine.profile(ctx, id);
        if (profession.hasBelongings) {
            resident.coins = profession.savedCoins;
            resident.herbs = profession.savedHerbs;
            resident.fatigue = profession.savedFatigue;
            resident.herbInventory.putAll(profession.savedHerbInventory);
            profession.hasBelongings = false;
            profession.savedCoins = profession.savedHerbs = profession.savedFatigue = 0;
            profession.savedHerbInventory.clear();
        }
        ctx.state.life.residents.put(id, resident);
        if (role.equals("guide")) ctx.state.life.guideAssignments.put(siteId, id);
        // The town owns this person's location until unassigned; sect membership remains independent.
        person.homeRegionId = site.regionId();
        person.awaitingCapitalHome = false;
        person.destRegionId = "";
        person.status = "at_sect";
        person.statusUntil = -1;
        person.quarryId = -1;
        return true;
    }

    /** One local, existing person; unavailable buildings or people leave a visible vacancy. */
    public static int staffGuide(SimContext ctx, String siteId, String homeId, String workId) {
        Integer assigned = ctx.state.life.guideAssignments.get(siteId);
        if (assigned != null) return assigned;
        LifeSite site = requireSite(ctx, siteId);
        LifePlace home = site.place(homeId).orElse(null), work = site.place(workId).orElse(null);
        if (home == null || work == null || !home.kind().equals("rest")
                || !Set.of("social", "entry").contains(work.kind())
                || !knownAvailable(ctx, siteId, homeId) || !knownAvailable(ctx, siteId, workId)) return -1;
        long dx=(long)home.x()-work.x(), dy=(long)home.y()-work.y(), dz=(long)home.z()-work.z();
        if (dx*dx+dy*dy+dz*dz > (long)rules(ctx).maxPathDistance()*rules(ctx).maxPathDistance()) return -1;
        if (ctx.state.life.residents.values().stream().filter(r -> r.siteId.equals(siteId)).count() >= rules(ctx).maxResidentsPerSite()
                || ctx.state.life.residents.values().stream().filter(r -> r.siteId.equals(siteId) && r.homeId.equals(homeId)).count() >= home.capacity()) return -1;
        var person = ctx.state.persons.values().stream().filter(p -> !p.awaitingCapitalHome && p.regionId.equals(site.regionId()) && p.sectId < 0
                && !p.status.equals("travelling") && !p.status.equals("secluded") && !ctx.state.life.residents.containsKey(p.id)
                && !ctx.state.combat.leases.containsKey(p.id)
                && (ctx.state.combat.profiles.get(p.id) == null || ctx.state.combat.profiles.get(p.id).body() == null
                    || !ctx.state.combat.profiles.get(p.id).body().unresolved())).findFirst();
        if (person.isEmpty()) return -1;
        int id = person.get().id;
        return assign(ctx, id, siteId, "guide", homeId, workId) ? id : -1;
    }

    /** 已有本州散修入住可用院宅；不生成新人物，也不占用其他岗位的居民。 */
    public static int staffHousehold(SimContext ctx,String siteId,String homeId,String workId){
        var site=requireSite(ctx,siteId);var home=site.place(homeId).orElse(null);var work=site.place(workId).orElse(null);
        if(home==null||work==null||!home.kind().equals("rest")||!work.kind().equals("social"))return -1;
        var availability = ctx.state.life.availability;
        if ("blocked".equals(availability.get(LifeState.placeKey(siteId, homeId)))
                || "blocked".equals(availability.get(LifeState.placeKey(siteId, workId)))) return -1;
        if(ctx.state.life.residents.values().stream().anyMatch(r->r.siteId.equals(siteId)&&r.homeId.equals(homeId)))return -1;
        if(ctx.state.life.residents.values().stream().filter(r->r.siteId.equals(siteId)).count()>=rules(ctx).maxResidentsPerSite())return -1;
        long dx=(long)home.x()-work.x(),dy=(long)home.y()-work.y(),dz=(long)home.z()-work.z();
        if(dx*dx+dy*dy+dz*dz>(long)rules(ctx).maxPathDistance()*rules(ctx).maxPathDistance())return -1;
        // 常住名额跟着蓝图的真实床位登记，不要求玩家先加载所有院宅。普通散修仍需实地观察。
        boolean observed = knownAvailable(ctx,siteId,homeId) && knownAvailable(ctx,siteId,workId);
        var person=ctx.state.persons.values().stream().filter(p->p.regionId.equals(site.regionId())&&p.sectId<0&&!p.status.equals("travelling")&&!p.status.equals("secluded")
            && (p.awaitingCapitalHome || observed)
            &&!ctx.state.life.residents.containsKey(p.id)&&!ctx.state.combat.leases.containsKey(p.id)
            &&(ctx.state.combat.profiles.get(p.id)==null||ctx.state.combat.profiles.get(p.id).body()==null||!ctx.state.combat.profiles.get(p.id).body().unresolved()))
            .min(java.util.Comparator.comparing((Person p) -> !p.awaitingCapitalHome).thenComparingInt(p -> p.id));
        return person.isPresent()&&assign(ctx,person.get().id,siteId,"rogue",homeId,workId)?person.get().id:-1;
    }

    public static boolean unassign(SimContext ctx, int id) {
        if (StoryActors.forPerson(ctx.state, id).isPresent()) throw new IllegalArgumentException("story_actor_assignment_owned");
        LifeResident resident = ctx.state.life.residents.remove(id);
        if (resident == null) return false;
        var profession = ProfessionEngine.profile(ctx, id);
        profession.hasBelongings = true;
        profession.savedCoins = resident.coins;
        profession.savedHerbs = resident.herbs;
        profession.savedFatigue = resident.fatigue;
        profession.savedHerbInventory.clear();
        profession.savedHerbInventory.putAll(resident.herbInventory);
        Person person = ctx.state.persons.get(id);
        if (person != null && person.sectId >= 0 && ctx.sect(person.sectId) != null) {
            person.homeRegionId = ctx.sect(person.sectId).homeRegionId;
        }
        return true;
    }

    /** Unloaded is absence of a new observation, never proof that a building has disappeared. */
    public static boolean availability(SimContext ctx, String siteId, String placeId, String status) {
        requireSite(ctx, siteId).place(placeId).orElseThrow(() -> new IllegalArgumentException("unknown_place"));
        if ("unloaded".equals(status)) return false;
        if (!Set.of("available", "blocked").contains(status)) throw new IllegalArgumentException("invalid_availability");
        String key = LifeState.placeKey(siteId, placeId);
        return !status.equals(ctx.state.life.availability.put(key, status));
    }

    public static long activate(SimContext ctx, int id) {
        LifeResident r = requireResident(ctx, id);
        if (r.embodied) throw new IllegalArgumentException("resident_already_embodied");
        long next = Math.incrementExact(ctx.state.life.nextEpoch);
        r.epoch = ctx.state.life.nextEpoch;
        ctx.state.life.nextEpoch = next;
        r.embodied = true;
        return r.epoch;
    }

    public static boolean checkpoint(SimContext ctx, int id, long epoch, int x, int y, int z) {
        LifePlace.requirePosition(x, y, z);
        LifeResident r = lease(ctx, id, epoch);
        if (r == null || (r.x == x && r.y == y && r.z == z)) return false;
        r.x = x; r.y = y; r.z = z;
        return true;
    }

    public static boolean release(SimContext ctx, int id, long epoch, int x, int y, int z) {
        LifeResident r = lease(ctx, id, epoch);
        if (r == null) return false;
        checkpoint(ctx, id, epoch, x, y, z);
        r.embodied = false;
        r.pauseTicks = 0;
        if (HOUSEHOLD_STROLL.equals(r.reason)) endStroll(r, Math.max(0, ctx.state.life.clockTicks));
        if ("moving".equals(r.phase)) {
            LifePlace place = requireSite(ctx, r.siteId).place(r.targetId).orElse(null);
            if (place != null) {
                // Actual movement replaced the estimate. Work progress is deliberately left intact.
                r.progressTicks = 0;
                r.requiredTicks = travelTicks(ctx, r, place);
            }
        }
        return true;
    }

    public static boolean arrive(SimContext ctx, int id, long epoch, long revision) {
        LifeResident r = lease(ctx, id, epoch);
        if (r == null || r.revision != revision || !"moving".equals(r.phase) || r.pauseTicks > 0) return false;
        LifePlace p = requireSite(ctx, r.siteId).place(r.targetId).orElse(null);
        if (p == null || !knownAvailable(ctx, r.siteId, p.id())) return false;
        // Runtime checks exact body distance; this also rejects unrelated block checkpoints.
        int reach = (int) Math.ceil(rules(ctx).arrivalDistance());
        if (Math.abs((long) r.x - p.x()) > reach || Math.abs((long) r.y - p.y()) > reach
                || Math.abs((long) r.z - p.z()) > reach) return false;
        working(ctx, r, p);
        return true;
    }

    public static boolean fail(SimContext ctx, int id, long epoch, long revision, String reason) {
        LifeResident r = lease(ctx, id, epoch);
        if (r == null || r.revision != revision || "waiting".equals(r.phase)) return false;
        if (!FAILURES.contains(reason)) throw new IllegalArgumentException("invalid_failure_reason");
        fail(ctx, r, reason, Math.max(0, ctx.state.life.clockTicks));
        return true;
    }

    public static boolean visitAuction(SimContext ctx, int id, String siteId, String placeId) {
        LifeResident resident = ctx.state.life.residents.get(id);
        if (resident == null || !resident.siteId.equals(siteId) || resident.pauseTicks > 0
                || !ctx.state.persons.containsKey(id) || ctx.state.combat.engaged.contains(id)
                || StoryActors.protectedPerson(ctx.state, id) || "brew".equals(resident.activity)) return false;
        if (!placeId.equals("tianheng_seat_0") && !placeId.equals("tianheng_seat_1")) return false;
        var seat = requireSite(ctx, siteId).place(placeId).orElse(null);
        if (seat == null || !seat.kind().equals("social")) return false;
        double dx = resident.x - (double) seat.x(), dz = resident.z - (double) seat.z();
        double distance = rules(ctx).maxPathDistance();
        return dx * dx + dz * dz <= distance * distance && begin(ctx, resident, "social", seat, AUCTION_VISIT);
    }

    public static boolean leaveAuction(SimContext ctx, int id, String siteId) {
        LifeResident resident = ctx.state.life.residents.get(id);
        if (resident == null || !resident.siteId.equals(siteId) || !AUCTION_VISIT.equals(resident.reason)) return false;
        resident.revision = Math.incrementExact(resident.revision);
        resident.phase = "waiting";
        resident.targetId = "";
        resident.progressTicks = 0;
        resident.requiredTicks = 0;
        resident.retryAfter = Math.max(0, ctx.state.life.clockTicks);
        resident.reason = "auction_ended";
        return true;
    }

    public static boolean pause(SimContext ctx, int id, long ticks) {
        LifeResident r = requireResident(ctx, id);
        if (ticks < 0 || ticks > rules(ctx).conversationPauseTicks()) throw new IllegalArgumentException("invalid_pause");
        if (!r.embodied || ticks <= r.pauseTicks) return false;
        r.pauseTicks = ticks;
        return true;
    }

    public static boolean observed(SimContext ctx, int id, boolean observed) {
        LifeResident r = requireResident(ctx, id);
        if (r.observed == observed) return false;
        r.observed = observed;
        return true;
    }

    /** A real crop changed under an in-flight plan; restart selection without granting output. */
    public static boolean replanPhysical(SimContext ctx, LifeResident r) {
        if ("waiting".equals(r.phase) || !Set.of("plant", "tend", "harvest").contains(r.activity)) return false;
        LifeSite site = ctx.state.life.sites.get(r.siteId);
        LifePlace place = site == null ? null : site.place(r.targetId).orElse(null);
        var garden = ctx.state.life.gardens.get(LifeState.placeKey(r.siteId, r.targetId));
        if (place == null || garden == null || !garden.physical) return false;
        if (r.activity.equals(ProfessionEngine.gardenActivity(ctx, r, place, ctx.state.life.clockTicks))) return false;
        r.revision = Math.incrementExact(r.revision);
        r.phase = "waiting";
        r.targetId = "";
        r.progressTicks = 0;
        r.requiredTicks = 0;
        r.pauseTicks = 0;
        r.retryAfter = Math.max(0, ctx.state.life.clockTicks);
        r.reason = garden.observedAge == -2 ? "physical_crop_unknown" : "physical_crop_changed";
        return true;
    }

    /** Rebase while globally paused. No offline wall-clock catch-up or surprise resumption payout. */
    public static boolean clock(SimContext ctx, long now, int ticksPerDay, boolean paused) {
        if (now < 0 || ticksPerDay < 1) throw new IllegalArgumentException("invalid_life_clock");
        LifeState state = ctx.state.life;
        long previous = state.clockTicks;
        int previousDayTicks = state.ticksPerDay;
        boolean changed = state.ticksPerDay != ticksPerDay || previous != now;
        if (state.ticksPerDay != ticksPerDay) {
            int oldDayTicks = state.ticksPerDay;
            state.supplies.values().forEach(s -> s.quotaDay = rescaleQuotaDay(s.quotaDay, previous, oldDayTicks, ticksPerDay));
            state.gathering.values().forEach(g -> g.quotaDay = rescaleQuotaDay(g.quotaDay, previous, oldDayTicks, ticksPerDay));
        }
        state.ticksPerDay = ticksPerDay;
        state.clockTicks = now;
        changed |= com.example.yuanxian.sim.commerce.CommerceEngine.advanceClock(ctx,previous,now,previousDayTicks,ticksPerDay,paused);
        changed |= state.residents.entrySet().removeIf(e -> !ctx.state.persons.containsKey(e.getKey()));
        if (paused || previous < 0 || now <= previous) return changed;
        long elapsed = Math.min(now - previous, rules(ctx).catchUpTicks());
        long at = now - elapsed;
        while (at < now) {
            long untilDay = ticksPerDay - Math.floorMod(at, ticksPerDay);
            long step = Math.min(now - at, Math.min(untilDay, rules(ctx).runtimeIntervalTicks()));
            for (LifeResident r : state.residents.values()) advance(ctx, r, at, step);
            at += step;
        }
        return changed;
    }

    private static long rescaleQuotaDay(long day, long now, int oldTicks, int newTicks) {
        if (day < 0) return day;
        // A quota already used in the current day stays used, including repeated scale changes.
        if (now >= 0 && day == now / oldTicks) return now / newTicks;
        return java.math.BigInteger.valueOf(day).multiply(java.math.BigInteger.valueOf(oldTicks))
                .divide(java.math.BigInteger.valueOf(newTicks)).min(java.math.BigInteger.valueOf(Long.MAX_VALUE)).longValueExact();
    }

    /** The daily cultivation engine consumes only the time this resident actually cultivated. */
    public static double takeCultivationShare(SimContext ctx, int id) {
        LifeResident r = ctx.state.life.residents.get(id);
        if (r == null) return 1.0;
        double share = Math.min(1.0, r.cultivationTicks / (double) ctx.state.life.ticksPerDay);
        r.cultivationTicks = 0;
        return share;
    }

    /** Combat owns navigation and earnings until explicit release; conversations keep their bounded pause. */
    public static void combat(SimContext ctx, int id, boolean active) {
        LifeResident r = ctx.state.life.residents.get(id);
        if (r == null) return;
        r.pauseTicks = 0;
        r.reason = active ? "combat" : "combat_return";
        if (!active) {
            // A new route/arrival is required even when the old job's site still exists.
            r.phase = "waiting";
            r.targetId = "";
            if (!r.activity.equals("brew")) r.recipeId = "";
            r.progressTicks = 0;
            r.requiredTicks = 0;
            r.retryAfter = 0;
            r.revision = Math.incrementExact(r.revision);
        }
    }

    private static void advance(SimContext ctx, LifeResident r, long at, long elapsed) {
        // A nearby resident waiting for a safe body or a free avatar slot must not work invisibly.
        if (ctx.state.combat.engaged.contains(r.personId) || (r.observed && !r.embodied)) return;
        var owner=ctx.state.persons.get(r.personId);
        if(owner!=null&&com.example.yuanxian.sim.fate.NpcFateRoll.suspended(owner.fateRuntime))return;
        var combatProfile = ctx.state.combat.profiles.get(r.personId);
        if (!r.embodied && combatProfile != null && combatProfile.body() != null
                && combatProfile.body().unresolved()) return;
        long left = elapsed;
        int transitions = 0;
        while (left > 0 && transitions < rules(ctx).maxTransitionsPerTick()) {
            reconcileShift(ctx, r, at);
            if (HOUSEHOLD_STROLL.equals(r.reason) && !merchantDaytime(ctx, at)) endStroll(r, at);
            if (r.pauseTicks > 0) {
                long wait = Math.min(left, r.pauseTicks);
                r.pauseTicks -= wait; left -= wait; at += wait;
                continue;
            }
            if ("waiting".equals(r.phase)) {
                if (r.retryAfter > at) {
                    long wait = Math.min(left, r.retryAfter - at);
                    left -= wait; at += wait;
                    continue;
                }
                if (!choose(ctx, r, at)) {
                    r.retryAfter = add(at, rules(ctx).retryTicks());
                    continue;
                }
                transitions++;
            }
            LifePlace place = requireSite(ctx, r.siteId).place(r.targetId).orElse(null);
            if (place == null || !knownAvailable(ctx, r.siteId, r.targetId)) {
                fail(ctx, r, place == null ? "stale_target" : "target_blocked", at);
                transitions++;
                continue;
            }
            if (replanPhysical(ctx, r)) { transitions++; continue; }
            if ("moving".equals(r.phase) && r.embodied) return;
            if ("moving".equals(r.phase) && r.blockedTarget.equals(r.targetId)) {
                fail(ctx, r, "path_unavailable", at);
                transitions++;
                continue;
            }
            long used = Math.min(left, Math.max(0, r.requiredTicks - r.progressTicks));
            r.progressTicks += used; at += used; left -= used;
            if ("working".equals(r.phase) && "cultivate".equals(r.activity)) {
                r.cultivationTicks = Math.min(ctx.state.life.ticksPerDay, add(r.cultivationTicks, used));
            }
            if (r.progressTicks < r.requiredTicks) return;
            if ("moving".equals(r.phase)) {
                working(ctx, r, place);
            } else {
                complete(ctx, r, at, false);
            }
            transitions++;
        }
    }

    private static boolean choose(SimContext ctx, LifeResident r, long at) {
        Person p = ctx.state.persons.get(r.personId);
        LifeRules rules = rules(ctx);
        LifeSite site = requireSite(ctx, r.siteId);
        var actor = StoryActors.forPerson(ctx.state, r.personId);
        if (actor.isPresent()) {
            if (begin(ctx, r, "social", site.place(actor.get().currentPlaceId()).orElse(null), "story_reception")) return true;
            r.reason = "no_available_place";
            return false;
        }
        if (onDuty(ctx, r)) {
            boolean day = merchantDaytime(ctx, at);
            // A shopkeeper's daytime job outranks fatigue, social plans and abstract injuries.
            // Real combat still owns the body and suspends this entire executor in advance().
            if (begin(ctx, r, day ? dutyActivity(r) : "rest", site.place(day ? r.workId : r.homeId).orElse(null),
                    day ? r.role.equals("guide") ? "guide_service" : r.role.equals("herbalist") ? "herbal_shop_service"
                            : r.role.equals("smith") ? "smith_service" : "inn_service" : "night")) return true;
            r.reason = "no_available_place";
            return false;
        }
        LifePlace street = householdStreet(r, p, site);
        double dayFraction = Math.floorMod(at, ctx.state.life.ticksPerDay) / (double) ctx.state.life.ticksPerDay;
        var combat = ctx.state.combat.profiles.get(r.personId);
        if (combat != null && combat.health() < combat.maximumHealth()
                && begin(ctx, r, "rest", site.place(r.homeId).orElse(null), "combat_recovery")) return true;
        boolean night = street != null ? !merchantDaytime(ctx, at)
                : dayFraction >= rules.restStartFraction() && dayFraction < rules.restEndFraction();
        if (night || r.fatigue >= rules.fatigueThreshold() || p.injury >= rules.injuryRestThreshold()) {
            if (begin(ctx, r, "rest", site.place(r.homeId).orElse(null),
                    p.injury >= rules.injuryRestThreshold() ? "injured" : night ? "night" : "tired")) return true;
        }
        LifeState.Supply supply = supply(ctx, r.siteId, at);
        if (r.herbs > 0 && supply.treasury >= rules.herbPrice() && supply.stock < ProfessionEngine.stockCapacity(ctx, r.siteId)
                && beginKind(ctx, r, "deliver", "market", "sell_herbs")) return true;
        if (r.role.equals("herbalist") && !r.previousActivity.equals("work")
                && begin(ctx, r, "work", site.place(r.workId).orElse(null), "herbal_shop_service")) return true;
        if ((r.role.equals("innkeeper") || r.role.equals("smith")) && !r.previousActivity.equals("work")
                && begin(ctx, r, "work", site.place(r.workId).orElse(null), r.role.equals("smith") ? "smith_service" : "inn_service")) return true;
        if (r.role.equals("alchemist")) {
            var recipe = ProfessionEngine.availableRecipe(ctx, r);
            if (recipe != null && begin(ctx, r, "brew", site.place(r.workId).orElse(null), "brew_pills")) {
                r.recipeId = recipe.id();
                return true;
            }
        }
        if (r.role.equals("herb_child") || r.role.equals("spirit_grower")) {
            // Try another productive plot before retrying a route this body could not reach.
            for (int pass = 0; pass < 2; pass++) {
                for (LifePlace garden : site.places()) {
                    if (garden.id().equals(r.blockedTarget) != (pass == 1)) continue;
                    String activity = ProfessionEngine.gardenActivity(ctx, r, garden, at);
                    if (!activity.isEmpty() && begin(ctx, r, activity, garden, activity + "_herbs")) return true;
                }
            }
        }
        if ((r.role.equals("rogue") || r.role.equals("visitor") || r.role.equals("herb_child"))
                && (r.role.equals("herb_child") || r.coins < rules.desiredCoins())
                && r.herbs < rules.maxInventory() && supply.gatheredToday < rules.gatherQuotaPerDay()) {
            for (LifePlace gathering : site.places())
                if (gathering.kind().equals("gather") && ProfessionEngine.canGather(ctx, r, gathering, at)
                        && begin(ctx, r, "gather", gathering, "earn_living")) return true;
        }
        // A short completed plan gets reconsidered; stable identity traits bias the quiet alternatives.
        boolean preferSocial = (street != null && r.previousActivity.isEmpty()) || r.previousActivity.equals("cultivate")
                || (!r.previousActivity.equals("social") && p.wanderlust > p.ambition);
        if (preferSocial && beginSocial(ctx, r, street)) return true;
        if (r.coins >= rules.cultivationCost() && supply.treasury <= rules.maxInventory() - rules.cultivationCost()
                && beginKind(ctx, r, "cultivate", "cultivate", "cultivate")) return true;
        if (beginSocial(ctx, r, street)) return true;
        if (begin(ctx, r, "rest", site.place(r.homeId).orElse(null), "idle_rest")) return true;
        r.reason = "no_available_place";
        return false;
    }

    private static LifePlace householdStreet(LifeResident r, Person person, LifeSite site) {
        if (!r.role.equals("rogue") || person.sectId >= 0) return null;
        // 院宅住户的日常点是门外社交站位，普通采药散修的日常点是采集地。
        return site.place(r.workId).filter(p -> p.kind().equals("social")).orElse(null);
    }

    private static boolean beginSocial(SimContext ctx, LifeResident r, LifePlace street) {
        return begin(ctx, r, "social", street, "meet_neighbors")
                || beginKind(ctx, r, "social", "social", "meet_neighbors");
    }

    private static boolean beginKind(SimContext ctx, LifeResident r, String activity, String kind, String reason) {
        for (LifePlace place : requireSite(ctx, r.siteId).places()) {
            if (place.kind().equals(kind) && !place.id().startsWith("tianheng_seat_")
                    && begin(ctx, r, activity, place, reason)) return true;
        }
        return false;
    }

    private static boolean begin(SimContext ctx, LifeResident r, String activity, LifePlace place, String reason) {
        if (place == null || !knownAvailable(ctx, r.siteId, place.id())
                || (!r.embodied && r.blockedTarget.equals(place.id()))) return false;
        long users = ctx.state.life.residents.values().stream().filter(other -> other.personId != r.personId
                && other.siteId.equals(r.siteId) && other.targetId.equals(place.id())
                && !other.phase.equals("waiting")).count();
        if (users >= place.capacity()) return false;
        r.revision = Math.incrementExact(r.revision);
        r.phase = "moving";
        r.activity = activity;
        r.recipeId = "";
        r.targetId = place.id();
        r.progressTicks = 0;
        r.requiredTicks = travelTicks(ctx, r, place);
        r.reason = reason;
        return true;
    }

    private static long travelTicks(SimContext ctx, LifeResident r, LifePlace p) {
        double dx = (double) r.x - p.x(), dy = (double) r.y - p.y(), dz = (double) r.z - p.z();
        return Math.max(1, (long) Math.ceil(Math.sqrt(dx * dx + dy * dy + dz * dz) * rules(ctx).travelTicksPerBlock()));
    }

    private static void working(SimContext ctx, LifeResident r, LifePlace place) {
        r.phase = "working";
        r.progressTicks = 0;
        r.requiredTicks = ProfessionEngine.duration(ctx, r);
        r.x = place.x(); r.y = place.y(); r.z = place.z();
        if (r.blockedTarget.equals(place.id())) r.blockedTarget = "";
        if ("cultivate".equals(r.activity)) {
            int cost = rules(ctx).cultivationCost();
            if (r.coins < cost) {
                fail(ctx, r, "target_blocked", Math.max(0, ctx.state.life.clockTicks));
                r.reason = "cannot_afford_cultivation";
            } else {
                transferToSite(ctx, r, cost);
            }
        }
    }

    /** Finish a physical garden plan only after WorldSim accepted its real world callback. */
    public static void finishPhysical(SimContext ctx, LifeResident r) {
        complete(ctx, r, Math.max(0, ctx.state.life.clockTicks), true);
    }

    private static void complete(SimContext ctx, LifeResident r, long at, boolean physicalReceipt) {
        if (!physicalReceipt && Set.of("plant", "tend", "harvest").contains(r.activity)) {
            var garden = ctx.state.life.gardens.get(LifeState.placeKey(r.siteId, r.targetId));
            if (garden != null && garden.physical) return;
        }
        if (AUCTION_VISIT.equals(r.reason)) {
            r.progressTicks = 0;
            r.requiredTicks = rules(ctx).duration("social");
            return;
        }
        if (StoryActors.protectedPerson(ctx.state, r.personId)) {
            // Fixed reception is neither employment nor an invisible source of resources/fatigue.
            r.progressTicks = 0;
            r.requiredTicks = rules(ctx).duration("social");
            return;
        }
        if (r.completedRevision == r.revision) throw new IllegalStateException("life_activity_already_completed");
        LifeRules rules = rules(ctx);
        LifeState.Supply supply = supply(ctx, r.siteId, at);
        switch (r.activity) {
            case "gather" -> {
                int units = Math.min(rules.gatherUnits(), Math.min(rules.gatherQuotaPerDay() - supply.gatheredToday,
                        rules.maxInventory() - r.herbs));
                units = Math.max(0, units);
                units = ProfessionEngine.gather(ctx, r, units, at);
                r.herbs += units;
                supply.gatheredToday += units;
            }
            case "deliver" -> {
                int units = Math.min(r.herbs, Math.min(supply.treasury / rules.herbPrice(),
                        Math.min(Math.max(0, ProfessionEngine.stockCapacity(ctx, r.siteId) - supply.stock),
                                (rules.maxInventory() - r.coins) / rules.herbPrice())));
                ProfessionEngine.deliver(r, supply, units);
                int payment = units * rules.herbPrice();
                supply.treasury -= payment; r.coins += payment;
            }
            case "work" -> {
                boolean useful = r.role.equals("innkeeper") || r.role.equals("smith") || r.role.equals("herbalist");
                if (useful) {
                    supply.services = add(supply.services, 1);
                    int wage = Math.min(rules.workWage(), Math.min(supply.treasury, rules.maxInventory() - r.coins));
                    supply.treasury -= wage; r.coins += wage;
                }
            }
            case "plant", "tend", "harvest", "brew" -> {
                if (!physicalReceipt && !ProfessionEngine.complete(ctx, r, at)) r.reason = "profession_inputs_unavailable";
            }
            case "rest" -> {
                r.fatigue = Math.max(0, r.fatigue - rules.restRecovery());
                transferToSite(ctx, r, Math.min(r.coins, rules.restCost()));
            }
            case "cultivate", "social" -> { }
            default -> throw new IllegalStateException("unknown_life_activity");
        }
        if (!r.activity.equals("rest")) r.fatigue = Math.min(100, r.fatigue + rules.fatiguePerActivity());
        r.completedRevision = r.revision;
        r.completedActivities = add(r.completedActivities, 1);
        r.previousActivity = r.activity;
        r.previousTarget = r.targetId;
        if (onDuty(ctx, r) && r.activity.equals(dutyActivity(r)) && merchantDaytime(ctx, at)) {
            // One bounded productive cycle finished at this same verified workplace. Keep the
            // body on duty without a transient moving phase that closes every customer's menu.
            r.revision = Math.incrementExact(r.revision);
            working(ctx, r, requireSite(ctx, r.siteId).place(r.workId).orElseThrow());
            return;
        }
        LifePlace street = householdStreet(r, ctx.state.persons.get(r.personId), requireSite(ctx, r.siteId));
        boolean stroll = r.embodied && street != null && r.activity.equals("social") && r.targetId.equals(street.id())
                && r.fatigue < rules.fatigueThreshold() && merchantDaytime(ctx, at);
        r.phase = "waiting";
        r.targetId = "";
        if (!r.activity.equals("brew")) r.recipeId = "";
        r.progressTicks = 0;
        r.requiredTicks = 0;
        r.retryAfter = at;
        if (stroll) {
            r.reason = HOUSEHOLD_STROLL;
            r.retryAfter = add(at, rules.householdStroll().durationTicks());
        }
    }

    private static void endStroll(LifeResident resident, long at) {
        resident.reason = "meet_neighbors";
        resident.retryAfter = at;
    }

    private static void transferToSite(SimContext ctx, LifeResident r, int amount) {
        LifeState.Supply supply = ctx.state.life.supplies.get(r.siteId);
        int accepted = Math.min(amount, rules(ctx).maxInventory() - supply.treasury);
        r.coins -= accepted; supply.treasury += accepted;
    }

    private static LifeState.Supply supply(SimContext ctx, String siteId, long at) {
        LifeState.Supply supply = ctx.state.life.supplies.get(siteId);
        long day = at / ctx.state.life.ticksPerDay;
        if (day > supply.quotaDay) {
            supply.quotaDay = day;
            supply.gatheredToday = 0;
        }
        return supply;
    }

    private static void fail(SimContext ctx, LifeResident r, String reason, long at) {
        if (!r.targetId.isEmpty() && !reason.equals("target_unloaded")) r.blockedTarget = r.targetId;
        r.phase = "waiting";
        r.targetId = "";
        if (!r.activity.equals("brew")) r.recipeId = "";
        r.progressTicks = 0;
        r.requiredTicks = 0;
        r.reason = reason;
        r.retryAfter = add(at, rules(ctx).retryTicks());
    }

    private static boolean knownAvailable(SimContext ctx, String siteId, String placeId) {
        return "available".equals(ctx.state.life.availability.get(LifeState.placeKey(siteId, placeId)));
    }

    private static LifeRules rules(SimContext ctx) { return ctx.data.lifeRules(); }

    private static LifeSite requireSite(SimContext ctx, String id) {
        LifeSite site = ctx.state.life.sites.get(id);
        if (site == null) throw new IllegalArgumentException("unknown_site");
        return site;
    }

    private static LifeResident requireResident(SimContext ctx, int id) {
        LifeResident r = ctx.state.life.residents.get(id);
        if (r == null || !ctx.state.persons.containsKey(id)) throw new IllegalArgumentException("not_living_resident");
        return r;
    }

    private static LifeResident lease(SimContext ctx, int id, long epoch) {
        LifeResident r = ctx.state.life.residents.get(id);
        return r != null && ctx.state.persons.containsKey(id) && r.embodied && r.epoch == epoch ? r : null;
    }

    private static long add(long value, long increment) {
        return increment > Long.MAX_VALUE - value ? Long.MAX_VALUE : value + increment;
    }
}
