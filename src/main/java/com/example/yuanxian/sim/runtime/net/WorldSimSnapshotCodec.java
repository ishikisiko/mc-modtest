package com.example.yuanxian.sim.runtime.net;

import com.example.yuanxian.portrait.PortraitSpec;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;

/**
 * The wire layout of a {@link WorldSimSnapshot}: the query (as in {@link WorldSimQueryPayload}),
 * the header, then each section in record order. A nullable section is prefixed with a boolean,
 * a list with its varint size. Needs no registry access, so it runs on a plain
 * {@link FriendlyByteBuf}.
 */
public final class WorldSimSnapshotCodec {
    /** Longest string in a {@link WorldSimSnapshot.MySect} (names and the rank). */
    static final int MAX_MINE_TEXT = 64;
    /** Longest bearing ({@code nw}). */
    static final int MAX_BEARING = 2;

    private WorldSimSnapshotCodec() {
    }

    public static void write(FriendlyByteBuf buf, WorldSimSnapshot s) {
        WorldSimQueryPayload.STREAM_CODEC.encode(buf, new WorldSimQueryPayload(s.query()));
        buf.writeBoolean(s.active());
        buf.writeUtf(s.inactiveReason());
        buf.writeVarLong(s.day());
        buf.writeVarLong(s.prehistoryDays());
        buf.writeVarInt(s.daysPerYear());
        writeNullable(buf, s.overview(), WorldSimSnapshotCodec::writeOverview);
        buf.writeCollection(s.sects(), WorldSimSnapshotCodec::writeSectSummary);
        writeNullable(buf, s.sect(), WorldSimSnapshotCodec::writeSectDetail);
        buf.writeCollection(s.persons(), WorldSimSnapshotCodec::writePersonSummary);
        writeNullable(buf, s.person(), WorldSimSnapshotCodec::writePersonDetail);
        buf.writeCollection(s.events(), WorldSimSnapshotCodec::writeEvent);
        buf.writeCollection(s.causes(), WorldSimSnapshotCodec::writeEvent);
        writeNullable(buf, s.region(), WorldSimSnapshotCodec::writeRegion);
        writeNullable(buf, s.mine(), WorldSimSnapshotCodec::writeMine);
        writeNullable(buf, s.atlas(), WorldSimSnapshotCodec::writeAtlas);
        if (s.query().asksMentorship()) {
            writeNullable(buf, s.mentorship(), WorldSimSnapshotCodec::writeMentorship);
        }
    }

    public static WorldSimSnapshot read(FriendlyByteBuf buf) {
        WorldSimQuery query = WorldSimQueryPayload.STREAM_CODEC.decode(buf).query();
        boolean active = buf.readBoolean();
        String inactiveReason = buf.readUtf();
        long day = buf.readVarLong();
        long prehistoryDays = buf.readVarLong();
        int daysPerYear = buf.readVarInt();
        WorldSimSnapshot.Overview overview = buf.readBoolean() ? readOverview(buf) : null;
        var sects = buf.readList(WorldSimSnapshotCodec::readSectSummary);
        WorldSimSnapshot.SectDetail sect = buf.readBoolean() ? readSectDetail(buf) : null;
        List<WorldSimSnapshot.PersonSummary> persons;
        if (query.asksMentorship()) {
            persons = new ArrayList<>();
            for (int i = MentorRoster.count(buf, MentorRoster.MAX_TEACHERS + 2); i > 0; i--)
                persons.add(readPersonSummary(buf));
        } else persons = buf.readList(WorldSimSnapshotCodec::readPersonSummary);
        WorldSimSnapshot.PersonDetail person = buf.readBoolean() ? readPersonDetail(buf) : null;
        var events = buf.readList(WorldSimSnapshotCodec::readEvent);
        var causes = buf.readList(WorldSimSnapshotCodec::readEvent);
        WorldSimSnapshot.Region region = buf.readBoolean() ? readRegion(buf) : null;
        WorldSimSnapshot.MySect mine = buf.readBoolean() ? readMine(buf) : null;
        var atlas = buf.readBoolean() ? readAtlas(buf) : null;
        var mentorship = query.asksMentorship() && buf.readBoolean() ? readMentorship(buf) : null;
        return new WorldSimSnapshot(query, active, inactiveReason, day, prehistoryDays, daysPerYear, overview, sects,
                sect, persons, person, events, causes, region, mine, atlas, mentorship);
    }

    private static void writeMentorship(FriendlyByteBuf buf, WorldSimSnapshot.Mentorship data) {
        data.roster().write(buf);
        buf.writeVarInt(data.gates().size());
        for (var gate : data.gates()) {
            buf.writeVarInt(gate.sectId());
            buf.writeInt(gate.x());
            buf.writeInt(gate.y());
            buf.writeInt(gate.z());
        }
    }

    private static WorldSimSnapshot.Mentorship readMentorship(FriendlyByteBuf buf) {
        var roster = MentorRoster.read(buf);
        var gates = new ArrayList<WorldSimSnapshot.Gate>();
        for (int i = MentorRoster.count(buf, MentorRoster.MAX_TEACHERS + 2); i > 0; i--) {
            gates.add(new WorldSimSnapshot.Gate(buf.readVarInt(), buf.readInt(), buf.readInt(), buf.readInt()));
        }
        return new WorldSimSnapshot.Mentorship(roster, gates);
    }

    private static void writeAtlas(FriendlyByteBuf buf, com.example.yuanxian.worldplan.atlas.WorldAtlas a) {
        buf.writeEnum(a.status());
        if (a.status()!=com.example.yuanxian.worldplan.atlas.WorldAtlas.Status.READY) return;
        buf.writeUtf(a.fingerprint(),64); buf.writeVarInt(a.resolution());
        buf.writeVarInt(a.radius()); buf.writeVarInt(a.coreRadius()); buf.writeVarInt(a.regions().size());
        for (var r:a.regions()) { buf.writeUtf(r.id(),96);buf.writeUtf(r.name(),96);buf.writeDouble(r.x());buf.writeDouble(r.z()); }
        buf.writeVarInt(a.cities().size());
        for(var city:a.cities()) {
            buf.writeUtf(city.id(),96);buf.writeUtf(city.name(),96);buf.writeUtf(city.regionId(),96);
            buf.writeInt(city.x());buf.writeInt(city.y());buf.writeInt(city.z());
        }
        buf.writeVarInt(a.sects().size());
        for(var sect:a.sects()){
            buf.writeVarInt(sect.sectId());buf.writeUtf(sect.name(),96);buf.writeUtf(sect.regionId(),96);
            buf.writeInt(sect.x());buf.writeInt(sect.y());buf.writeInt(sect.z());
        }
        buf.writeUtf(a.raster(),com.example.yuanxian.worldplan.atlas.WorldAtlas.MAX_RASTER_TEXT);
        a.detail().write(buf);
    }
    private static com.example.yuanxian.worldplan.atlas.WorldAtlas readAtlas(FriendlyByteBuf buf) {
        var status=buf.readEnum(com.example.yuanxian.worldplan.atlas.WorldAtlas.Status.class);
        if (status!=com.example.yuanxian.worldplan.atlas.WorldAtlas.Status.READY)
            return com.example.yuanxian.worldplan.atlas.WorldAtlas.state(status);
        String hash=buf.readUtf(64);int n=buf.readVarInt(), radius=buf.readVarInt(), core=buf.readVarInt(), count=buf.readVarInt();
        if (count<1 || count>com.example.yuanxian.worldplan.atlas.WorldAtlas.MAX_REGIONS)
            throw new IllegalArgumentException("Atlas region count");
        var regions=new java.util.ArrayList<com.example.yuanxian.worldplan.atlas.WorldAtlas.Region>();
        for (int i=0;i<count;i++) regions.add(new com.example.yuanxian.worldplan.atlas.WorldAtlas.Region(
                buf.readUtf(96),buf.readUtf(96),buf.readDouble(),buf.readDouble()));
        int cityCount=buf.readVarInt();
        if(cityCount<0||cityCount>com.example.yuanxian.worldplan.atlas.WorldAtlas.MAX_CITIES)throw new IllegalArgumentException("Atlas capital count");
        var cities=new java.util.ArrayList<com.example.yuanxian.worldplan.atlas.WorldAtlas.City>();
        for(int i=0;i<cityCount;i++)cities.add(new com.example.yuanxian.worldplan.atlas.WorldAtlas.City(
            buf.readUtf(96),buf.readUtf(96),buf.readUtf(96),buf.readInt(),buf.readInt(),buf.readInt()));
        int sectCount=buf.readVarInt();
        if(sectCount<0||sectCount>com.example.yuanxian.worldplan.atlas.WorldAtlas.MAX_SECTS)throw new IllegalArgumentException("宗门地图标记数量越界");
        var sects=new java.util.ArrayList<com.example.yuanxian.worldplan.atlas.WorldAtlas.Sect>();
        for(int i=0;i<sectCount;i++)sects.add(new com.example.yuanxian.worldplan.atlas.WorldAtlas.Sect(
            buf.readVarInt(),buf.readUtf(96),buf.readUtf(96),buf.readInt(),buf.readInt(),buf.readInt()));
        return new com.example.yuanxian.worldplan.atlas.WorldAtlas(status,hash,n,radius,core,regions,cities,sects,
                buf.readUtf(com.example.yuanxian.worldplan.atlas.WorldAtlas.MAX_RASTER_TEXT),
                com.example.yuanxian.worldplan.atlas.AtlasDetail.read(buf));
    }

    private interface Writer<T> {
        void write(FriendlyByteBuf buf, T value);
    }

    private static <T> void writeNullable(FriendlyByteBuf buf, T value, Writer<T> writer) {
        buf.writeBoolean(value != null);
        if (value != null) {
            writer.write(buf, value);
        }
    }

    // ------------------------------------------------------------------ overview

    private static void writeOverview(FriendlyByteBuf buf, WorldSimSnapshot.Overview o) {
        buf.writeUtf(o.tierId());
        buf.writeVarInt(o.population());
        buf.writeVarInt(o.targetPopulation());
        buf.writeCollection(o.livingByRealm(), (b, r) -> {
            b.writeUtf(r.realmId());
            b.writeVarInt(r.count());
        });
        buf.writeVarInt(o.activeSects());
        buf.writeVarInt(o.destroyedSects());
        buf.writeVarInt(o.deadCount());
        buf.writeVarLong(o.eventCount());
        buf.writeBoolean(o.paused());
        buf.writeVarInt(o.pendingDays());
        buf.writeVarLong(o.calendarDay());
    }

    private static WorldSimSnapshot.Overview readOverview(FriendlyByteBuf buf) {
        String tierId = buf.readUtf();
        int population = buf.readVarInt();
        int target = buf.readVarInt();
        var realms = buf.readList(b -> new WorldSimSnapshot.RealmCount(b.readUtf(), b.readVarInt()));
        int active = buf.readVarInt();
        int destroyed = buf.readVarInt();
        int dead = buf.readVarInt();
        long eventCount = buf.readVarLong();
        boolean paused = buf.readBoolean();
        int pending = buf.readVarInt();
        long calendarDay = buf.readVarLong();
        return new WorldSimSnapshot.Overview(tierId, population, target, realms, active, destroyed, dead, eventCount,
                paused, pending, calendarDay);
    }

    // ------------------------------------------------------------------ sects

    private static void writeSectSummary(FriendlyByteBuf buf, WorldSimSnapshot.SectSummary s) {
        buf.writeVarInt(s.id());
        buf.writeUtf(s.name());
        buf.writeUtf(s.regionName());
        buf.writeUtf(s.masterName());
        buf.writeVarInt(s.memberCount());
        buf.writeUtf(s.topRealmId());
        buf.writeVarInt(s.prestige());
        buf.writeVarInt(s.gateX());
        buf.writeVarInt(s.gateZ());
        buf.writeBoolean(s.gateRealized());
        buf.writeBoolean(s.active());
        buf.writeVarInt(s.distance());
        buf.writeUtf(s.bearing(), MAX_BEARING);
        buf.writeUtf(s.tierName(), 16);
    }

    private static WorldSimSnapshot.SectSummary readSectSummary(FriendlyByteBuf buf) {
        int id = buf.readVarInt();
        String name = buf.readUtf();
        String regionName = buf.readUtf();
        String masterName = buf.readUtf();
        int members = buf.readVarInt();
        String topRealm = buf.readUtf();
        int prestige = buf.readVarInt();
        int gateX = buf.readVarInt();
        int gateZ = buf.readVarInt();
        boolean realized = buf.readBoolean();
        boolean active = buf.readBoolean();
        int distance = buf.readVarInt();
        String bearing = buf.readUtf(MAX_BEARING);
        return new WorldSimSnapshot.SectSummary(id, name, regionName, masterName, members, topRealm, prestige, gateX,
                gateZ, realized, active, distance, bearing, buf.readUtf(16));
    }

    private static void writeSectDetail(FriendlyByteBuf buf, WorldSimSnapshot.SectDetail d) {
        writeSectSummary(buf, d.summary());
        buf.writeVarLong(d.foundedDay());
        buf.writeVarInt(d.founderId());
        buf.writeUtf(d.founderName());
        buf.writeVarInt(d.masterId());
        buf.writeVarInt(d.parentSectId());
        buf.writeUtf(d.parentSectName());
        buf.writeVarLong(d.destroyedDay());
        buf.writeVarInt(d.resources());
        buf.writeUtf(d.signatureTechniqueName());
        writeNullable(buf, d.heritageName(), FriendlyByteBuf::writeUtf);
        buf.writeCollection(d.relations(), (b, r) -> {
            b.writeVarInt(r.otherSectId());
            b.writeUtf(r.otherSectName());
            b.writeVarInt(r.value());
            b.writeUtf(r.state());
        });
    }

    private static WorldSimSnapshot.SectDetail readSectDetail(FriendlyByteBuf buf) {
        WorldSimSnapshot.SectSummary summary = readSectSummary(buf);
        long foundedDay = buf.readVarLong();
        int founderId = buf.readVarInt();
        String founderName = buf.readUtf();
        int masterId = buf.readVarInt();
        int parentId = buf.readVarInt();
        String parentName = buf.readUtf();
        long destroyedDay = buf.readVarLong();
        int resources = buf.readVarInt();
        String technique = buf.readUtf();
        String heritage = buf.readBoolean() ? buf.readUtf() : null;
        var relations = buf.readList(b -> new WorldSimSnapshot.SectRelation(b.readVarInt(), b.readUtf(),
                b.readVarInt(), b.readUtf()));
        return new WorldSimSnapshot.SectDetail(summary, foundedDay, founderId, founderName, masterId, parentId,
                parentName, destroyedDay, resources, technique, heritage, relations);
    }

    // ------------------------------------------------------------------ persons

    private static void writePersonSummary(FriendlyByteBuf buf, WorldSimSnapshot.PersonSummary p) {
        buf.writeVarInt(p.id());
        buf.writeUtf(p.name());
        buf.writeUtf(p.title());
        buf.writeBoolean(p.alive());
        buf.writeUtf(p.realmId());
        buf.writeVarInt(p.stage());
        buf.writeVarInt(p.sectId());
        buf.writeUtf(p.sectName());
        buf.writeUtf(p.rank());
        p.portrait().write(buf);
    }

    private static WorldSimSnapshot.PersonSummary readPersonSummary(FriendlyByteBuf buf) {
        int id = buf.readVarInt();
        String name = buf.readUtf();
        String title = buf.readUtf();
        boolean alive = buf.readBoolean();
        String realmId = buf.readUtf();
        int stage = buf.readVarInt();
        int sectId = buf.readVarInt();
        String sectName = buf.readUtf();
        String rank = buf.readUtf();
        PortraitSpec portrait = PortraitSpec.read(buf);
        return new WorldSimSnapshot.PersonSummary(id, name, title, alive, realmId, stage, sectId, sectName, rank,
                portrait);
    }

    private static void writePersonDetail(FriendlyByteBuf buf, WorldSimSnapshot.PersonDetail d) {
        writePersonSummary(buf, d.summary());
        buf.writeUtf(d.gender());
        buf.writeVarLong(d.birthDay());
        buf.writeVarLong(d.deathDay());
        buf.writeUtf(d.deathCause());
        buf.writeVarInt(d.killerId());
        buf.writeUtf(d.killerName());
        buf.writeUtf(d.rootGrade());
        buf.writeCollection(d.root(), FriendlyByteBuf::writeVarInt);
        buf.writeDouble(d.progress());
        buf.writeVarInt(d.masterId());
        buf.writeUtf(d.masterName());
        buf.writeUtf(d.regionName());
        buf.writeUtf(d.status());
        buf.writeUtf(d.techniqueName());
        buf.writeVarInt(d.injury());
        buf.writeCollection(d.relations(), (b, r) -> {
            b.writeVarInt(r.otherId());
            b.writeUtf(r.otherName());
            b.writeUtf(r.kind());
            b.writeVarInt(r.strength());
        });
        buf.writeMap(d.aptitudes().values(), FriendlyByteBuf::writeUtf, FriendlyByteBuf::writeVarInt);
        com.example.yuanxian.npc.NpcFateSync.write(buf, d.fates());
    }

    private static WorldSimSnapshot.PersonDetail readPersonDetail(FriendlyByteBuf buf) {
        WorldSimSnapshot.PersonSummary summary = readPersonSummary(buf);
        String gender = buf.readUtf();
        long birthDay = buf.readVarLong();
        long deathDay = buf.readVarLong();
        String deathCause = buf.readUtf();
        int killerId = buf.readVarInt();
        String killerName = buf.readUtf();
        String rootGrade = buf.readUtf();
        var root = buf.readList(FriendlyByteBuf::readVarInt);
        double progress = buf.readDouble();
        int masterId = buf.readVarInt();
        String masterName = buf.readUtf();
        String regionName = buf.readUtf();
        String status = buf.readUtf();
        String technique = buf.readUtf();
        int injury = buf.readVarInt();
        var relations = buf.readList(b -> new WorldSimSnapshot.PersonRelation(b.readVarInt(), b.readUtf(),
                b.readUtf(), b.readVarInt()));
        return new WorldSimSnapshot.PersonDetail(summary, gender, birthDay, deathDay, deathCause, killerId, killerName,
                rootGrade, root, progress, masterId, masterName, regionName, status, technique, injury, relations,
                new com.example.yuanxian.aptitude.AptitudeValues(buf.readMap(FriendlyByteBuf::readUtf, FriendlyByteBuf::readVarInt)),
                com.example.yuanxian.npc.NpcFateSync.read(buf));
    }

    // ------------------------------------------------------------------ events and region

    private static void writeEvent(FriendlyByteBuf buf, WorldSimSnapshot.EventLine e) {
        buf.writeVarLong(e.id());
        buf.writeVarLong(e.day());
        buf.writeVarInt(e.importance());
        buf.writeVarInt(e.subjectId());
        buf.writeUtf(e.textKey());
        buf.writeCollection(e.params(), FriendlyByteBuf::writeUtf);
        buf.writeVarLong(e.causeId());
    }

    private static WorldSimSnapshot.EventLine readEvent(FriendlyByteBuf buf) {
        long id = buf.readVarLong();
        long day = buf.readVarLong();
        int importance = buf.readVarInt();
        int subjectId = buf.readVarInt();
        String textKey = buf.readUtf();
        var params = buf.readList(FriendlyByteBuf::readUtf);
        long causeId = buf.readVarLong();
        return new WorldSimSnapshot.EventLine(id, day, importance, subjectId, textKey, params, causeId);
    }

    private static void writeRegion(FriendlyByteBuf buf, WorldSimSnapshot.Region r) {
        buf.writeUtf(r.id());
        buf.writeUtf(r.displayName());
        buf.writeVarInt(r.tier());
        buf.writeVarInt(r.qiLo());
        buf.writeVarInt(r.qiHi());
        buf.writeVarInt(r.dangerLo());
        buf.writeVarInt(r.dangerHi());
        buf.writeBoolean(r.admitsSects());
        buf.writeVarInt(r.livingCount());
    }

    private static void writeMine(FriendlyByteBuf buf, WorldSimSnapshot.MySect m) {
        buf.writeVarInt(m.sectId());
        buf.writeUtf(m.sectName(), MAX_MINE_TEXT);
        buf.writeUtf(m.rank(), MAX_MINE_TEXT);
        buf.writeVarLong(m.joinedDay());
        buf.writeUtf(m.masterName(), MAX_MINE_TEXT);
        buf.writeVarInt(m.contribution());
        buf.writeVarInt(m.standing());
        buf.writeVarInt(m.borrowedCount());
        buf.writeBoolean(m.sectActive());
        buf.writeUtf(m.taskName(), MAX_MINE_TEXT);
        buf.writeVarInt(m.taskProgress());
        buf.writeVarInt(m.taskCount());
    }

    private static WorldSimSnapshot.MySect readMine(FriendlyByteBuf buf) {
        int sectId = buf.readVarInt();
        String sectName = buf.readUtf(MAX_MINE_TEXT);
        String rank = buf.readUtf(MAX_MINE_TEXT);
        long joinedDay = buf.readVarLong();
        String masterName = buf.readUtf(MAX_MINE_TEXT);
        int contribution = buf.readVarInt();
        int standing = buf.readVarInt();
        int borrowed = buf.readVarInt();
        boolean sectActive = buf.readBoolean();
        String taskName = buf.readUtf(MAX_MINE_TEXT);
        int taskProgress = buf.readVarInt();
        int taskCount = buf.readVarInt();
        return new WorldSimSnapshot.MySect(sectId, sectName, rank, joinedDay, masterName, contribution, standing,
                borrowed, sectActive, taskName, taskProgress, taskCount);
    }

    private static WorldSimSnapshot.Region readRegion(FriendlyByteBuf buf) {
        String id = buf.readUtf();
        String displayName = buf.readUtf();
        int tier = buf.readVarInt();
        int qiLo = buf.readVarInt();
        int qiHi = buf.readVarInt();
        int dangerLo = buf.readVarInt();
        int dangerHi = buf.readVarInt();
        boolean admits = buf.readBoolean();
        int living = buf.readVarInt();
        return new WorldSimSnapshot.Region(id, displayName, tier, qiLo, qiHi, dangerLo, dangerHi, admits, living);
    }
}
