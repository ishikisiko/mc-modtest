package com.example.yuanxian.quest;

import com.example.yuanxian.combat.art.AscendantArt;

import com.example.yuanxian.stats.RealmKey;
import com.example.yuanxian.wilderness.WildernessRules;
import com.google.gson.Gson;
import java.util.*;

/** Saved state owns admission, frozen assignments and reward receipts; never player cultivation. */
public final class QuestState {
    private static final Gson JSON=new Gson();
    public int schema=2;
    public Map<UUID,Instance> instances=new LinkedHashMap<>();
    public Map<UUID,Member> members=new LinkedHashMap<>();
    public static final class Place {
        public String dimension;public double x,y,z;public float yaw,pitch;
        public Place(String d,double x,double y,double z,float yaw,float pitch){this.dimension=d;this.x=x;this.y=y;this.z=z;this.yaw=yaw;this.pitch=pitch;}
        public boolean valid(){return dimension!=null&&dimension.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")&&Double.isFinite(x)&&Double.isFinite(y)&&Double.isFinite(z)&&Math.abs(x)<30_000_000&&Math.abs(z)<30_000_000&&y>=-2048&&y<=2048&&Float.isFinite(yaw)&&Float.isFinite(pitch);}
    }
    public static final class Instance {
        public UUID id,leader;public String map,layout,site,sourceName,region,hash,state="FORMING";
        public long seed,expiresAt,lightingAt;
        public int buildRun,buildOffset,lightMinimum=-1;
        public List<UUID> party=new ArrayList<>();public List<Slot> slots=new ArrayList<>();
        public Map<String,Encounter> encounters=new LinkedHashMap<>();
        String marker() { return id + "\n" + hash + "\n" + layout; }
    }
    public static final class Encounter {public String state="WAITING";public int notice;}
    public static final class Slot {
        public UUID id;public String group,realm;public int stage,index;public boolean spawned,dead;
        public Slot(UUID id,String group,int index,RealmKey realm){this.id=id;this.group=group;this.index=index;this.realm=realm.realmId();this.stage=realm.stage();}
        public RealmKey key(){return new RealmKey(realm,stage);}
    }
    public static final class Member {
        public Map<String,List<String>> recentLayouts = new LinkedHashMap<>();
        public UUID instance;public Place outside,inside;public String result="ACTIVE";
        public int rescues,stones,reputation;public boolean participated,pendingReward,claiming,claimed,ascendantManual;
    }
    public static String dimension(UUID id){return "yuanxian:expedition/"+id;}
    public static Optional<UUID> identity(String key){
        if(!key.startsWith("yuanxian:expedition/"))return Optional.empty();
        try{return Optional.of(UUID.fromString(key.substring("yuanxian:expedition/".length())));}catch(IllegalArgumentException ignored){return Optional.empty();}
    }
    public static boolean reserved(String key){return key.equals("yuanxian:expedition_template")||key.startsWith("yuanxian:expedition/");}
    Member register(Instance run, UUID player) {
        Member previous = members.get(player);
        var member = new Member();
        if (previous != null) member.recentLayouts.putAll(previous.recentLayouts);
        member.instance = run.id;
        var recent = new ArrayList<>(member.recentLayouts.getOrDefault(run.map, List.of()));
        if (recent.size() == QuestMap.layouts(run.map).size()) recent.clear();
        // 跟队时沿用队长签发的地图，已见的布局只调整顺序。
        recent.remove(run.layout);
        recent.add(run.layout);
        member.recentLayouts.put(run.map, List.copyOf(recent));
        run.party.add(player);
        members.put(player, member);
        return member;
    }

    public Instance issue(UUID leader, String map, String site, String sourceName, String region, long seed) {
        var existing = members.get(leader);
        if (existing != null && (existing.pendingReward || existing.claiming
                || instances.containsKey(existing.instance) && existing.result.equals("ACTIVE")))
            throw new IllegalArgumentException("你还有未结束的远征或待领报酬。");
        List<String> recent = existing == null ? List.of() : existing.recentLayouts.getOrDefault(map, List.of());
        var definition = QuestMap.choose(map, seed, recent);
        var source = WildernessRules.bundled().region(region).orElseThrow();
        var range = definition.realmPool().equals("rogue") ? source.rogue() : source.beast();
        var run = new Instance();
        run.id = UUID.randomUUID();
        run.leader = leader;
        run.map = map;
        run.layout = definition.layout();
        run.site = site;
        run.sourceName = sourceName;
        run.region = region;
        run.seed = seed;
        run.hash = QuestRules.get().hash(map);
        for(var group:definition.groups()){
            run.encounters.put(group.id(),new Encounter());
            for(int i=0;i<group.actors().size();i++){
                var actor=group.actors().get(i);UUID uuid=UUID.randomUUID();
                RealmKey key=actor.boss()?source.encounterMax():range.sample(seed,region,uuid.getLeastSignificantBits());
                run.slots.add(new Slot(uuid,group.id(),i,key));
            }
        }
        instances.put(run.id,run);
        register(run, leader);
        return run;
    }
    public boolean killed(UUID instance,UUID guard){
        var run=instances.get(instance);if(run==null)return false;
        for(var slot:run.slots)if(slot.id.equals(guard)&&slot.spawned&&!slot.dead){slot.dead=true;return true;}return false;
    }
    public boolean goal(Instance run,QuestMap map){return map.groups().stream().filter(QuestMap.Group::required).allMatch(g->run.slots.stream().filter(s->s.group.equals(g.id())).allMatch(s->s.dead));}
    boolean earnsAscendantManual(Instance run, QuestMap map) {
        if (!AscendantArt.expeditionRegion().equals(run.region) || !goal(run, map)) return false;
        return run.slots.stream().anyMatch(slot -> slot.spawned && slot.dead
                && slot.realm.equals("yuanxian:spirit_transformation")
                && map.groups().stream().anyMatch(group -> group.id().equals(slot.group)
                        && group.actors().get(slot.index).boss()));
    }

    public String encode(){return JSON.toJson(this);}
    public static QuestState decode(String value){var result=JSON.fromJson(value,QuestState.class);result.validate();return result;}
    public void validate(){
        if(schema!=2||instances==null||members==null)throw new IllegalStateException("远征存档版本无效");
        var guards=new HashSet<UUID>();
        for(var entry:instances.entrySet()){
            var r=entry.getValue();
            if(r==null||!entry.getKey().equals(r.id)||r.leader==null||r.map==null||r.region==null||r.site==null||r.sourceName==null||r.hash==null||!r.hash.matches("[a-f0-9]{64}")||r.party==null||r.party.isEmpty()||r.party.size()>4||!r.party.contains(r.leader)||new HashSet<>(r.party).size()!=r.party.size()||r.slots==null||r.encounters==null||r.buildRun<0||r.buildOffset<0||r.expiresAt<0)
                throw new IllegalStateException("远征身份或成员无效");
            if(!Set.of("FORMING","BUILDING","LIGHTING","READY","RUNNING","SUSPENDED","GOAL","FAILED","RECLAIMING").contains(r.state))throw new IllegalStateException("远征状态无效");
            var map = QuestMap.get(r);
            if (!r.hash.equals(QuestRules.get().hash(r.map))
                    || r.buildRun > map.runs().size()
                    || r.buildRun == map.runs().size() && r.buildOffset != 0
                    || r.buildRun < map.runs().size() && r.buildOffset >= map.runs().get(r.buildRun).height())
                throw new IllegalStateException("远征布局与施工记录不符");
            var region=WildernessRules.bundled().region(r.region).orElseThrow(()->new IllegalStateException("远征签发地区无效"));
            var range=map.realmPool().equals("rogue")?region.rogue():region.beast();
            if(r.slots.size()!=map.groups().stream().mapToInt(g->g.actors().size()).sum()||r.encounters.size()!=map.groups().size())throw new IllegalStateException("远征守敌名单不完整");
            var positions=new HashSet<String>();
            for(var slot:r.slots){
                if(slot==null||slot.id==null||slot.group==null||slot.index<0||!guards.add(slot.id)||!r.encounters.containsKey(slot.group)||slot.dead&&!slot.spawned)throw new IllegalStateException("远征守敌身份无效");
                var group=map.groups().stream().filter(g->g.id().equals(slot.group)).findFirst().orElseThrow(()->new IllegalStateException("远征守敌分组无效"));
                if(slot.index>=group.actors().size()||!positions.add(slot.group+":"+slot.index))throw new IllegalStateException("远征守敌位置无效");
                boolean leader=group.actors().get(slot.index).boss();
                if(!range.contains(slot.key())&&!(leader&&slot.key().equals(region.encounterMax())))throw new IllegalStateException("远征守敌境界无效");
            }
            for(var e:r.encounters.values())if(e==null||!Set.of("WAITING","NOTICE","ACTIVE","DONE").contains(e.state))throw new IllegalStateException("远征遭遇状态无效");
        }
        for(var e:members.entrySet()){
            var m=e.getValue();if(e.getKey()==null||m==null||m.instance==null||m.rescues<0||m.stones<0||m.reputation<0||m.outside!=null&&(!m.outside.valid()||reserved(m.outside.dimension))||m.inside!=null&&!m.inside.valid())throw new IllegalStateException("远征玩家记录无效");
            if (m.recentLayouts == null || !QuestRules.get().maps().containsAll(m.recentLayouts.keySet()))
                throw new IllegalStateException("远征布局记录无效");
            m.recentLayouts.forEach((map, list) -> {
                if (list == null || list.isEmpty() || list.size() != new HashSet<>(list).size()
                        || !QuestMap.layouts(map).keySet().containsAll(list))
                    throw new IllegalStateException("远征布局记录无效");
            });
            var active = instances.get(m.instance);
            if (active != null && (!m.recentLayouts.containsKey(active.map)
                    || !active.layout.equals(m.recentLayouts.get(active.map).getLast())))
                throw new IllegalStateException("队伍布局与远征记录不符");
            if(!Set.of("ACTIVE","SUCCESS","FAILED","ABANDONED").contains(m.result)||m.claimed&&(m.pendingReward||m.claiming)||m.claiming&&(!m.pendingReward||!m.result.equals("SUCCESS"))||m.ascendantManual&&!m.pendingReward&&!m.claimed)throw new IllegalStateException("远征回执无效");
        }
    }
}
