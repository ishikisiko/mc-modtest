package com.example.yuanxian.client.housing;

import com.example.yuanxian.housing.HousingOffer;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;

@Mod(value="yuanxian",dist=Dist.CLIENT)
public final class HousingClient {
    public HousingClient() {
        HousingOffer.installReceiver(offer -> {
            var mc = Minecraft.getInstance();
            if (mc.screen instanceof HousingScreen screen) screen.update(offer);
            else if (offer.open()) mc.setScreen(new HousingScreen(offer));
        });
    }
}
