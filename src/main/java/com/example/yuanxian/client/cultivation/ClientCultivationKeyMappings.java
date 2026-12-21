package com.example.yuanxian.client.cultivation;

import com.example.yuanxian.YuanxianMod;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;

@Mod(value = YuanxianMod.MOD_ID, dist = Dist.CLIENT)
public final class ClientCultivationKeyMappings {
    public static final KeyMapping OPEN_PROFILE = new KeyMapping(
            "key.yuanxian.open_cultivation_profile",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_H,
            "key.categories.yuanxian");
    public static final KeyMapping START_NORMAL_MEDITATION = new KeyMapping(
            "key.yuanxian.start_normal_meditation",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_SEMICOLON,
            "key.categories.yuanxian");
    public static final KeyMapping START_SPIRIT_MEDITATION = new KeyMapping(
            "key.yuanxian.start_spirit_meditation",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_APOSTROPHE,
            "key.categories.yuanxian");
    public static final KeyMapping STOP_MEDITATION = new KeyMapping(
            "key.yuanxian.stop_meditation",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_PERIOD,
            "key.categories.yuanxian");
    public static final KeyMapping START_ADVANCEMENT = new KeyMapping(
            "key.yuanxian.start_advancement",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_COMMA,
            "key.categories.yuanxian");

    public ClientCultivationKeyMappings(IEventBus modEventBus) {
        ClientCultivationEvents.initialize();
        modEventBus.addListener(ClientCultivationKeyMappings::registerKeyMappings);
    }

    static void registerKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(OPEN_PROFILE);
        event.register(START_NORMAL_MEDITATION);
        event.register(START_SPIRIT_MEDITATION);
        event.register(STOP_MEDITATION);
        event.register(START_ADVANCEMENT);
    }
}
