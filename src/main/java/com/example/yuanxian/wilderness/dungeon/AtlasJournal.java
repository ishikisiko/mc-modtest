package com.example.yuanxian.wilderness.dungeon;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.worldplan.atlas.AtlasNotes;
import com.example.yuanxian.worldplan.atlas.AtlasPinIntent;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringUtil;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** 每名玩家自己的舆图记录，随玩家存档。ruins 的值表示是否亲自到过。 */
public record AtlasJournal(Map<String, Boolean> ruins, List<AtlasNotes.Pin> pins) {
    private static final int MAX_PINS = 64;
    private static final int LIMIT = 100_000;
    private static final AtlasJournal EMPTY = new AtlasJournal(Map.of(), List.of());
    private static final Codec<AtlasJournal> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.unboundedMap(Codec.STRING, Codec.BOOL).fieldOf("ruins").forGetter(AtlasJournal::ruins),
            AtlasNotes.Pin.CODEC.listOf().fieldOf("pins").forGetter(AtlasJournal::pins)
    ).apply(i, AtlasJournal::new));
    private static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, YuanxianMod.MOD_ID);
    private static final DeferredHolder<AttachmentType<?>, AttachmentType<AtlasJournal>> TYPE = TYPES.register("atlas_journal",
            () -> AttachmentType.builder(() -> EMPTY).serialize(CODEC).copyOnDeath().build());

    public AtlasJournal {
        ruins = Map.copyOf(ruins);
        pins = List.copyOf(pins);
    }

    static void register(IEventBus bus) {
        TYPES.register(bus);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) sync(player, "");
        });
    }

    static AtlasJournal get(ServerPlayer player) { return player.getData(TYPE.get()); }

    private void ruin(ServerPlayer player, String site, boolean visited) {
        var next = new TreeMap<>(ruins);
        next.put(site, visited);
        player.setData(TYPE.get(), new AtlasJournal(next, pins));
    }

    static void lead(ServerPlayer player, String site) {
        get(player).ruin(player, site, false);
        sync(player, site);
    }

    static void visit(ServerPlayer player, String site) {
        var journal = get(player);
        if (journal.ruins.getOrDefault(site, false)) return;
        journal.ruin(player, site, true);
        sync(player, "");
    }

    public static void edit(ServerPlayer player, AtlasPinIntent intent) {
        var pin = intent.pin();
        var journal = get(player);
        var pins = new ArrayList<>(journal.pins);
        int at = -1, last = 0;
        for (int i = 0; i < pins.size(); i++) {
            last = Math.max(last, pins.get(i).number());
            if (pins.get(i).number() == pin.number()) at = i;
        }
        if (intent.remove()) {
            if (at < 0) return;
            pins.remove(at);
        } else {
            String name = StringUtil.filterText(pin.name()).strip();
            if (!AtlasNotes.ICONS.contains(pin.icon()) || name.isEmpty() || name.length() > AtlasNotes.MAX_NAME
                    || Math.abs((long) pin.x()) > LIMIT || Math.abs((long) pin.z()) > LIMIT || pin.number() != 0 && at < 0) return;
            if (at < 0 && pins.size() >= MAX_PINS) {
                player.displayClientMessage(Component.literal("舆图最多记 " + MAX_PINS + " 处标记，请先删去不用的。"), false);
                return;
            }
            var saved = new AtlasNotes.Pin(at < 0 ? last + 1 : pin.number(), pin.icon(), name, pin.x(), pin.z());
            if (at < 0) pins.add(saved);
            else pins.set(at, saved);
        }
        player.setData(TYPE.get(), new AtlasJournal(journal.ruins, pins));
        sync(player, "");
    }

    static void sync(ServerPlayer player, String track) {
        PacketDistributor.sendToPlayer(player, new AtlasNotes(RuinCompass.known(player), get(player).pins, track));
    }
}
