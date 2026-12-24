package com.example.yuanxian.sim.runtime.commerce;

import com.example.yuanxian.portrait.PortraitSpec;
import net.minecraft.network.RegistryFriendlyByteBuf;

/** 买卖界面左侧的店主。 */
public record Merchant(String name, String role, PortraitSpec portrait) {
    private static final int MAX_TEXT = 64;

    public Merchant {
        name = clip(name);
        role = clip(role);
    }

    private static String clip(String text) { return text.length() <= MAX_TEXT ? text : text.substring(0, MAX_TEXT); }

    void write(RegistryFriendlyByteBuf buf) {
        buf.writeUtf(name, MAX_TEXT);
        buf.writeUtf(role, MAX_TEXT);
        portrait.write(buf);
    }

    static Merchant read(RegistryFriendlyByteBuf buf) {
        return new Merchant(buf.readUtf(MAX_TEXT), buf.readUtf(MAX_TEXT), PortraitSpec.read(buf));
    }
}
