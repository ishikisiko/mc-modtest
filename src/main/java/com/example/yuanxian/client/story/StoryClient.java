package com.example.yuanxian.client.story;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.client.atlas.ClientAtlasNotes;
import com.example.yuanxian.client.townmap.ClientTownMap;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/** Independent, physical-client-only entry point; common bootstrap needs no client imports. */
@Mod(value = YuanxianMod.MOD_ID, dist = Dist.CLIENT)
public final class StoryClient {
    public static final KeyMapping TRACKER = new KeyMapping("key.yuanxian.story_tracker",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, "key.categories.yuanxian");
    public static final KeyMapping JOURNAL = new KeyMapping("key.yuanxian.story_journal",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O, "key.categories.yuanxian");

    public StoryClient(IEventBus modBus) {
        ClientStory.install();
        ClientTownMap.install();
        ClientAtlasNotes.install();
        NpcDialogueScreen.install();
        com.example.yuanxian.client.combat.ClientMentorTrial.install();
        modBus.addListener(StoryClient::keys);
        modBus.addListener(StoryTracker::register);
        NeoForge.EVENT_BUS.addListener(ClientStory::tick);
        NeoForge.EVENT_BUS.addListener(ClientStory::logout);
        NeoForge.EVENT_BUS.addListener(ClientTownMap::logout);
        NeoForge.EVENT_BUS.addListener(ClientAtlasNotes::logout);
        NeoForge.EVENT_BUS.addListener(StoryMarker::capture);
        NeoForge.EVENT_BUS.addListener(CraftCues::crafting);
    }
    private static void keys(RegisterKeyMappingsEvent event) { event.register(TRACKER); event.register(JOURNAL); }
}
