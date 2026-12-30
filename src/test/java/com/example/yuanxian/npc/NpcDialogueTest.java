package com.example.yuanxian.npc;

import static org.junit.jupiter.api.Assertions.*;
import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.cultivation.TechniqueProgress;
import com.example.yuanxian.cultivation.data.HeartMethod;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.story.StorySessions;
import com.example.yuanxian.sim.life.LifeResidentView;
import com.example.yuanxian.story.net.StoryDialoguePayload;
import com.example.yuanxian.story.net.StoryIntentPayload;
import com.example.yuanxian.portrait.PortraitAssign;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.*;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.Test;

class NpcDialogueTest {
    @Test void headlessPagesResolveChineseLabelsWithoutTheServersLocale() {
        assertEquals("炼气",NpcDialogueText.of(com.example.yuanxian.sim.runtime.WorldSimText.realm("qi_refining")));
        assertEquals("采药",NpcDialogueText.of(com.example.yuanxian.sim.runtime.life.NpcLifeInteraction.activityText(activity("gather", "gather_herbs"))));
        assertEquals("正在赶路",NpcDialogueText.of(net.minecraft.network.chat.Component.translatable("message.yuanxian.life.phase.moving")));
        assertEquals("近况未明",NpcDialogueText.of(net.minecraft.network.chat.Component.translatable("world_sim.realm.unknown")));
        assertEquals("炼制丹药",NpcDialogueText.of(com.example.yuanxian.sim.runtime.life.NpcLifeInteraction.activityText(activity("brew", "brew_pills"))));
        assertTrue(NpcDialogueText.of(com.example.yuanxian.sim.runtime.life.NpcLifeInteraction.reasonText(activity("brew", "brew_pills"))).contains("丹方"));
    }
    private static LifeResidentView activity(String activity, String reason) {
        return new LifeResidentView(1, "town", "alchemist", "home", "shop", "moving", activity, "shop",
                0, 0, false, 0, 64, 0, 0, 1, 0, reason, 0, 0, 0, 0, false);
    }

    private static List<String> ids(List<StoryDialoguePayload.Option> options) { return options.stream().map(StoryDialoguePayload.Option::id).toList(); }
    @Test void temporaryRoguesCannotGainServicesEvenWithForgedRoleFlags() {
        assertTrue(NpcDialogueOptions.services(new NpcDialogueOptions.Capabilities(false,true,true,true,true,true)).isEmpty());
        assertEquals(List.of("chat","status","services_0","close"), ids(NpcDialogueOptions.home()));
        assertEquals(List.of("home"), ids(NpcDialogueOptions.servicesPage(new NpcDialogueOptions.Capabilities(false,false,false,false,false,false),0)));
    }
    @Test void sectMemberTopicDoesNotGrantOfficeAndIndependentServicesCompose() {
        assertEquals(List.of("sect_topic"), ids(NpcDialogueOptions.services(new NpcDialogueOptions.Capabilities(true,true,false,false,false,false))));
        assertEquals(List.of("story","trade","guide","sect_topic","sect_office"), ids(NpcDialogueOptions.services(new NpcDialogueOptions.Capabilities(true,true,true,true,true,true))));
        assertFalse(ids(NpcDialogueOptions.services(new NpcDialogueOptions.Capabilities(true,false,true,false,false,false))).contains("sect_office"));
    }
    @Test void allCapabilityCombinationsStayBoundedAndEveryServiceIsReachable() {
        for (int bits=0;bits<64;bits++) {
            var caps=new NpcDialogueOptions.Capabilities((bits&1)!=0,(bits&2)!=0,(bits&4)!=0,(bits&8)!=0,(bits&16)!=0,(bits&32)!=0);
            var seen=new HashSet<String>();
            for(int i=0;i<3;i++) {
                var options=NpcDialogueOptions.servicesPage(caps,i);
                assertTrue(options.size()<=4);
                assertEquals(options.size(),new HashSet<>(ids(options)).size());
                assertTrue(ids(options).contains("home"));
                seen.addAll(ids(options));
            }
            assertTrue(seen.containsAll(ids(NpcDialogueOptions.services(caps))));
        }
    }
    @Test void LongProfessionStatusIsReachableThroughBoundedPaperPages() {
        var lines = java.util.stream.IntStream.range(0, 37).mapToObj(i -> "药圃近况 " + i).toList();
        var seen = new ArrayList<String>();
        int page = 0;
        do {
            var current = NpcDialogueOptions.statusPage(lines, page);
            assertTrue(current.lines().size() <= StoryDialoguePayload.MAX_LINES);
            assertTrue(current.options().size() <= StoryDialoguePayload.MAX_OPTIONS);
            assertEquals(current.options().size(), new HashSet<>(ids(current.options())).size());
            assertTrue(ids(current.options()).containsAll(List.of("home", "close")));
            seen.addAll(current.lines());
            if (!ids(current.options()).contains("status_" + (page + 1))) break;
            page++;
        } while (page < 20);
        assertEquals(lines, seen);
        assertEquals(NpcDialogueOptions.statusPage(lines, 0), NpcDialogueOptions.statusPage(lines, -1));
        assertEquals(NpcDialogueOptions.statusPage(lines, page), NpcDialogueOptions.statusPage(lines, Integer.MAX_VALUE));
        String longLine = "药".repeat(255) + "🌿" + "药".repeat(300);
        var split = NpcDialogueOptions.statusPage(List.of(longLine), 0).lines();
        assertEquals(longLine, String.join("", split));
        assertTrue(split.stream().allMatch(s -> s.length() <= StoryDialoguePayload.MAX_LINE));
        assertFalse(Character.isHighSurrogate(split.getFirst().charAt(split.getFirst().length() - 1)));
        assertEquals(List.of("home", "close"), ids(NpcDialogueOptions.statusPage(List.of(), 0).options()));
    }

    @Test void StatusPaginationCannotSkipOfferedPagesOrReuseAChangedLifeLease() {
        var sessions = new StorySessions();
        UUID player = UUID.randomUUID(), entity = UUID.randomUUID();
        var identity = new StorySessions.Identity(entity, 12, 7, 21, "-1:rogue:at_sect", "minecraft:overworld", 0,
                "town:herb_child:40");
        var first = sessions.open(player, identity, 100, 100, Set.of("status_1", "home", "close"), false);
        assertNull(sessions.consume(player, first.nonce(), "status_5", identity, 101, true));
        assertNotNull(sessions.consume(player, first.nonce(), "status_1", identity, 101, true));
        var second = sessions.open(player, identity, 101, 100, Set.of("status_0", "status_2", "home", "close"), false);
        assertNull(sessions.consume(player, first.nonce(), "status_1", identity, 102, true));
        var replaced = new StorySessions.Identity(entity, 12, 7, 21, identity.role(), identity.dimension(), 0,
                "town:herb_child:41");
        assertNull(sessions.consume(player, second.nonce(), "status_2", replaced, 102, true));
    }
    private static StorySessions.Identity identity(UUID entity,int person,long epoch,String role,String dimension) {
        return new StorySessions.Identity(entity,12,person,epoch,role,dimension,0,"");
    }
    @Test void nonceRejectsReplaysUnseenOptionsOtherPlayerAndBodyReplacement() {
        var sessions=new StorySessions();var player=UUID.randomUUID();var entity=UUID.randomUUID();
        var id=identity(entity,-1,-1,"rogue","minecraft:overworld");
        var session=sessions.open(player,id,100,100,Set.of("chat","close"),false);
        assertNull(sessions.consume(UUID.randomUUID(),session.nonce(),"chat",id,101,true));
        assertNull(sessions.consume(player,session.nonce(),"sect_office",id,101,true));
        assertNotNull(sessions.consume(player,session.nonce(),"chat",id,101,true));
        assertNull(sessions.consume(player,session.nonce(),"chat",id,101,true));
        session=sessions.open(player,id,100,100,Set.of("chat"),false);
        assertNull(sessions.consume(player,session.nonce(),"chat",identity(UUID.randomUUID(),-1,-1,"rogue","minecraft:overworld"),101,true));
    }
    @Test void changesOfLeaseDimensionRoleExpiryAndEnvironmentInvalidateCapability() {
        UUID entity=UUID.randomUUID(),player=UUID.randomUUID();
        var id=identity(entity,7,21,"1:elder:at_sect","minecraft:overworld");
        for(var changed:List.of(identity(entity,7,22,id.role(),id.dimension()),identity(entity,8,21,id.role(),id.dimension()),
                identity(entity,7,21,"2:outer:at_sect",id.dimension()),identity(entity,7,21,id.role(),"minecraft:the_nether"))) {
            var sessions=new StorySessions();var s=sessions.open(player,id,100,100,Set.of("trade"),false);
            assertNull(sessions.consume(player,s.nonce(),"trade",changed,101,true));
        }
        for (boolean environment:List.of(false,true)) {
            var sessions=new StorySessions();var s=sessions.open(player,id,100,100,Set.of("trade"),false);
            assertNull(sessions.consume(player,s.nonce(),"trade",id,environment?200:101,environment));
        }
    }
    @Test void delayedCloseCannotCloseNewPageAndLogoutDropsCapability() {
        var sessions=new StorySessions();UUID player=UUID.randomUUID();var id=identity(UUID.randomUUID(),-1,-1,"rogue","minecraft:overworld");
        var a=sessions.open(player,id,100,100,Set.of("close"),false);
        var b=sessions.open(player,id,101,100,Set.of("close"),false);
        assertNull(sessions.consume(player,a.nonce(),"close",id,102,true));
        assertEquals(b,sessions.current(player));
        sessions.forget(player);assertNull(sessions.current(player));
    }
    private static com.example.yuanxian.sim.fate.NpcFateRoll fates() {
        return new com.example.yuanxian.sim.fate.NpcFateRoll(List.of("yuanxian:robust", "yuanxian:bright", "yuanxian:future_trait"), 9, 7);
    }
    private static NpcDialogueDetails details() {
        var spirit = ModCultivationRegistries.BASIC_BREATHING_TECHNIQUE_ID;
        var defense = net.minecraft.resources.ResourceLocation.parse("yuanxian:jingang_gong");
        var profile = CultivationProfile.defaultProfile()
                .withLearnedTechniques(Map.of(spirit, new TechniqueProgress(240), defense, TechniqueProgress.ZERO))
                .withActiveCoreTechnique(spirit).withCombatHeart(HeartMethod.Slot.DEFENSE, defense);
        var rows = NpcDialogueDetails.techniques(profile, spirit, id -> id.equals(spirit) ? "基础吐纳诀" : "金刚功");
        assertEquals(2, rows.size());
        assertTrue(rows.getFirst().primary());
        assertEquals(HeartMethod.Slot.SPIRIT, rows.getFirst().equipped().orElseThrow());
        assertEquals(240L, rows.getFirst().mastery().orElseThrow());
        assertEquals(HeartMethod.Slot.DEFENSE, rows.getLast().equipped().orElseThrow());
        return new NpcDialogueDetails(List.of(new NpcDialogueDetails.Stat("气血", "15 / 20", .75f)),
                rows, profile.realmId());
    }
    @Test void primaryWithoutAnAvatarProgressRecordHasNoInventedMastery() {
        var profile = CultivationProfile.defaultProfile();
        var rows = NpcDialogueDetails.techniques(profile, net.minecraft.resources.ResourceLocation.parse("yuanxian:jingang_gong"),
                id -> "金刚功");
        assertTrue(rows.getFirst().primary());
        assertTrue(rows.getFirst().mastery().isEmpty());
        assertTrue(rows.getFirst().equipped().isEmpty());
    }
    @Test void independentWireChannelsRoundTripChineseAndRetainBounds() {
        var b=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY,ConnectionType.NEOFORGE);
        try {
            var portrait=PortraitAssign.of(11,false,"qi_refining","rogue",-1,20,new int[]{2000,2000,2000,2000,2000},new int[]{50,50,50,50,50},0,true);
            var page=new NpcDialoguePayload(new StoryDialoguePayload(12,42,"散修","无名散修",portrait,"交谈",List.of("道友近来可好？"),NpcDialogueOptions.home()), fates(),
                    details());
            NpcDialoguePayload.STREAM_CODEC.encode(b,page);assertEquals(page,NpcDialoguePayload.STREAM_CODEC.decode(b));
            var intent=new NpcDialogueIntent(new StoryIntentPayload(12,42,"chat"));
            NpcDialogueIntent.STREAM_CODEC.encode(b,intent);assertEquals(intent,NpcDialogueIntent.STREAM_CODEC.decode(b));
            assertEquals(0,b.readableBytes());
            b.clear();b.writeVarInt(12);b.writeLong(42);b.writeUtf("bad option");
            assertThrows(DecoderException.class,()->NpcDialogueIntent.STREAM_CODEC.decode(b));
            assertNotEquals(NpcDialoguePayload.TYPE,StoryDialoguePayload.TYPE);
        } finally { b.release(); }
    }
    @Test void mentorRowsCarryOnlyOfferedActionsAndRejectUnboundedLists() {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
        try {
            var row = new MentorPage.Row("授业", "sword", "剑术", "+5", "yuanxian:qingfeng_sword", "",
                    "师父的剑术 156", List.of("=120 → 125", "本次学费 25 枚下品灵石"),
                    List.of(new MentorPage.Action("mentor_lesson_sword_120_25_5", "请教剑术", "", true)));
            var page = new MentorPage("授业", "sword", "剑术 156", List.of(row));
            page.write(buf);
            assertEquals(page, MentorPage.read(buf));
            assertEquals(0, buf.readableBytes());
            buf.clear();
            buf.writeUtf("").writeUtf("").writeUtf("").writeVarInt(129);
            assertThrows(DecoderException.class, () -> MentorPage.read(buf));
            assertThrows(IllegalArgumentException.class, () -> new MentorPage.Action("chat", "", "", true));
        } finally {
            buf.release();
        }
    }
    @Test void rejectsOutOfBoundsDetailListsBeforeAllocation() {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
        try {
            buf.writeVarInt(0).writeVarInt(513);
            assertThrows(DecoderException.class, () -> NpcDialogueDetails.read(buf));
            buf.clear();
            buf.writeVarInt(-1);
            assertThrows(DecoderException.class, () -> NpcDialogueDetails.read(buf));
            buf.clear();
            buf.writeVarInt(0).writeVarInt(1).writeUtf("yuanxian:basic_breathing").writeUtf("基础吐纳诀");
            buf.writeBoolean(true).writeByte(99);
            assertThrows(DecoderException.class, () -> NpcDialogueDetails.read(buf));
        } finally {
            buf.release();
        }
    }

    @Test void professionDetailsRoundTripEveryStatusPageWithinTheExistingWireBounds() {
        var resident = new com.example.yuanxian.sim.profession.ProfessionView(7, "spirit_grower", 0, 0, 21, 1, 0, 0,
                Map.of("yuanxian:spirit_leaf", 2), 3);
        var gardens = java.util.stream.IntStream.range(0, 12)
                .mapToObj(i -> new com.example.yuanxian.sim.profession.ProfessionSupplyView.GardenView("garden_" + i,
                        "yuanxian:spirit_leaf", 50, 200, i % 2 == 0)).toList();
        var lines = new ArrayList<>(NpcProfessionText.resident(resident));
        lines.addAll(NpcProfessionText.supply(new com.example.yuanxian.sim.profession.ProfessionSupplyView("town",
                Map.of("yuanxian:spirit_leaf", 4), 5, gardens), 100));
        var portrait = PortraitAssign.of(7, false, "qi_refining", "rogue", -1, 20,
                new int[]{2000,2000,2000,2000,2000}, new int[]{50,50,50,50,50}, 0, true);
        var b = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
        try {
            var seen = new ArrayList<String>();
            for (int i = 0; i < 20; i++) {
                var page = NpcDialogueOptions.statusPage(lines, i);
                var payload = new NpcDialoguePayload(new StoryDialoguePayload(12, 42 + i, "灵植师", "药圃居民",
                        portrait, "询问近况", page.lines(), page.options()), fates(),
                        new NpcDialogueDetails(List.of(), List.of(), ModCultivationRegistries.MORTAL_REALM_ID));
                NpcDialoguePayload.STREAM_CODEC.encode(b, payload);
                assertEquals(payload, NpcDialoguePayload.STREAM_CODEC.decode(b));
                assertEquals(0, b.readableBytes()); b.clear();
                seen.addAll(page.lines());
                if (!ids(page.options()).contains("status_" + (i + 1))) break;
            }
            assertEquals(lines, seen);
        } finally { b.release(); }
    }
    @Test void authoredRulesAreLoadedAndRejectNonfiniteOrUnboundedValues() {
        var r=NpcInteractionRules.get();assertTrue(r.wanderRadius()>0);assertTrue(r.pauseTicks()<=r.sessionTicks());
        assertThrows(IllegalArgumentException.class,()->new NpcInteractionRules(1,Double.NaN,600,100,4,256,12));
        assertThrows(IllegalArgumentException.class,()->new NpcInteractionRules(1,6,600,100,4,256,0));
        assertThrows(IllegalArgumentException.class,()->new NpcInteractionRules(1,6,600,601,4,256,12));
    }
}
