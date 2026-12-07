package com.example.yuanxian.client.combat;

import com.example.yuanxian.YuanxianMod;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;

@Mod(value = YuanxianMod.MOD_ID, dist = Dist.CLIENT)
public final class ClientCombatKeyMappings {
    public static final KeyMapping TOGGLE_COMBAT_MODE = new KeyMapping(
            "key.yuanxian.toggle_combat_mode",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_R,
            "key.categories.yuanxian");
    /** 身法闪避: the direction comes from the movement keys held when it is pressed. */
    public static final KeyMapping DODGE = new KeyMapping(
            "key.yuanxian.dodge",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_LEFT_ALT,
            "key.categories.yuanxian");

    public static final KeyMapping ART_PRIMARY = new KeyMapping(
            "key.yuanxian.art_primary", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, "key.categories.yuanxian");
    public static final KeyMapping ART_SECONDARY = new KeyMapping(
            "key.yuanxian.art_secondary", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, "key.categories.yuanxian");

    public static final KeyMapping SKILL_I=new KeyMapping("key.yuanxian.skill_i",InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_I,"key.categories.yuanxian");
    public static final KeyMapping SKILL_J=new KeyMapping("key.yuanxian.skill_j",InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_J,"key.categories.yuanxian");
    public static final KeyMapping SKILL_K=new KeyMapping("key.yuanxian.skill_k",InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_K,"key.categories.yuanxian");
    public static final KeyMapping SKILL_M=new KeyMapping("key.yuanxian.skill_m",InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_M,"key.categories.yuanxian");
    public static final java.util.List<KeyMapping> SKILL_KEYS=java.util.List.of(ART_PRIMARY,ART_SECONDARY,SKILL_I,SKILL_J,SKILL_K,SKILL_M);

    public static final KeyMapping TARGET_LOCK = new KeyMapping("key.yuanxian.target_lock",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, "key.categories.yuanxian");
    public static final KeyMapping TARGET_LEFT = new KeyMapping("key.yuanxian.target_left",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_BRACKET, "key.categories.yuanxian");
    public static final KeyMapping TARGET_RIGHT = new KeyMapping("key.yuanxian.target_right",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_BRACKET, "key.categories.yuanxian");
    public static final KeyMapping TARGET_CAMERA = new KeyMapping("key.yuanxian.target_camera",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_U, "key.categories.yuanxian");

    public ClientCombatKeyMappings(IEventBus modEventBus) {
        ClientAdvancedArts.install(modEventBus);
        ClientSkillBindings.install();
        ClientCombatTarget.install();
        modEventBus.addListener(ClientCombatKeyMappings::registerKeyMappings);
    }

    private static void registerKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(TOGGLE_COMBAT_MODE);
        event.register(DODGE);
        event.register(TARGET_LOCK);
        event.register(TARGET_LEFT);
        event.register(TARGET_RIGHT);
        event.register(TARGET_CAMERA);
        event.register(ART_PRIMARY);
        event.register(ART_SECONDARY);
        event.register(SKILL_I);event.register(SKILL_J);event.register(SKILL_K);event.register(SKILL_M);
    }
}
