package com.example.yuanxian.client.cultivation;

import com.example.yuanxian.cultivation.network.CoreTechniqueSwitchPayload;
import com.example.yuanxian.cultivation.network.MeditationIntentAction;
import com.example.yuanxian.cultivation.network.MeditationIntentPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Objects;

public final class ClientCultivationIntentSender {
    private ClientCultivationIntentSender() {
    }

    public static boolean sendGrowth(ResourceLocation technique, int action, long revision) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.getConnection() == null) return false;
        PacketDistributor.sendToServer(new com.example.yuanxian.cultivation.network.TechniqueGrowthIntentPayload(technique, action, revision));
        return true;
    }

    public static boolean sendFate(int action, long revision, int value, long sessionToken) {
        return sendFate(action,revision,value,sessionToken,"");
    }
    public static boolean sendFate(int action,long revision,int value,long sessionToken,String school) {
        return sendFate(action,revision,value,sessionToken,school,-1);
    }
    public static boolean sendFate(int action,long revision,int value,long sessionToken,String school,int weapon) {
        Minecraft minecraft = Minecraft.getInstance();
        if (sessionToken <= 0 || minecraft.player == null || minecraft.getConnection() == null) return false;
        PacketDistributor.sendToServer(new com.example.yuanxian.cultivation.network.FateIntentPayload((byte) action, revision, (byte) value, sessionToken,school,(byte)weapon));
        return true;
    }
    public static boolean sendAwakeningClose(long sessionToken) {
        Minecraft minecraft = Minecraft.getInstance();
        if (sessionToken <= 0 || minecraft.player == null || minecraft.getConnection() == null) return false;
        PacketDistributor.sendToServer(new com.example.yuanxian.cultivation.network.AwakeningClosePayload(sessionToken));
        return true;
    }
    public static boolean send(MeditationIntentAction action) {
        Objects.requireNonNull(action, "action");
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.getConnection() == null) {
            return false;
        }
        PacketDistributor.sendToServer(new MeditationIntentPayload(action));
        return true;
    }

    /**
     * Asks the server to run another learned core technique (运转此心法). The id is the only data;
     * the server checks it and answers with a new snapshot, or with nothing when it refuses.
     */
    public static boolean sendCoreSwitch(ResourceLocation techniqueId) {
        Objects.requireNonNull(techniqueId, "techniqueId");
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.getConnection() == null) {
            return false;
        }
        PacketDistributor.sendToServer(new CoreTechniqueSwitchPayload(techniqueId));
        return true;
    }

}
