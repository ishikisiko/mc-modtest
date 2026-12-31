package com.example.yuanxian.compat.waystones;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.worldplan.mine.CavernSite;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

/** The optional API is resolved only after Waystones has been found. */
@EventBusSubscriber(modid = YuanxianMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class WaystonesBootstrap {
    private WaystonesBootstrap() { }

    @SubscribeEvent
    static void setup(FMLCommonSetupEvent event) {
        if (ModList.get().isLoaded("waystones")) {
            event.enqueueWork(WaystonesCompatibility::register);
        }
    }

    public static void placeCavernStone(CavernSite site, ChunkAccess chunk) {
        if (ModList.get().isLoaded("waystones")) {
            CapitalWaystonesCompatibility.placeStone(chunk, site.waystone(), site.facing().getOpposite(),
                    "waystones:waystone", site.name());
        }
    }

    /** 公共生成代码的可选入口；缺少 Waystones 时不解析其类型。 */
    public static void placeCapitalStones(com.example.yuanxian.worldplan.capital.CapitalCity city,
                                          net.minecraft.world.level.WorldGenLevel level,
                                          net.minecraft.world.level.chunk.ChunkAccess chunk) {
        if (ModList.get().isLoaded("waystones")) CapitalWaystonesCompatibility.place(city, level, chunk);
    }

    public static boolean isLoaded() {
        return ModList.get().isLoaded("waystones");
    }

    /** 在洞天浮岛放置或激活传送石碑；未安装 Waystones 时返回 false。 */
    public static boolean ensureDongtianStone(net.minecraft.server.level.ServerLevel level,
                                              net.minecraft.core.BlockPos preferred,
                                              java.util.List<net.minecraft.core.BlockPos> fallbacks,
                                              String name,
                                              @javax.annotation.Nullable net.minecraft.server.level.ServerPlayer owner,
                                              boolean allowPlace) {
        return ModList.get().isLoaded("waystones")
                && CapitalWaystonesCompatibility.ensureDongtianStone(level, preferred, fallbacks, name, owner, allowPlace);
    }
}
