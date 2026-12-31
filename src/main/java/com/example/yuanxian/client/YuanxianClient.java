package com.example.yuanxian.client;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.block.ModBlocks;
import com.example.yuanxian.client.entity.RideableFlyingSwordRenderer;
import com.example.yuanxian.client.entity.SimpleFoxRenderer;
import com.example.yuanxian.client.entity.beast.BeastRenderer;
import com.example.yuanxian.client.entity.beast.HumanBossRenderer;
import com.example.yuanxian.client.entity.beast.FinalBossRenderer;
import com.example.yuanxian.client.entity.beast.NascentBossRenderer;
import com.example.yuanxian.client.entity.beast.NineTailedFoxRenderer;
import com.example.yuanxian.client.entity.npc.NpcRenderer;
import com.example.yuanxian.entity.npc.RidgeReaverEntity;
import com.example.yuanxian.client.entity.npc.NpcSkins;
import com.example.yuanxian.client.market.StreetCrowd;
import com.example.yuanxian.client.portrait.PortraitTextures;
import com.example.yuanxian.entity.ModEntities;
import com.example.yuanxian.entity.npc.CultivatorEntity;
import com.example.yuanxian.worldplan.roads.RoadContent;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/**
 * Client-only setup for Yuanxian decor blocks (add-hero-rockery task 2.6).
 *
 * <p>Registers model tint handlers for decorative water and the hero
 * {@link ModBlocks#ROCKERY_BLOCK}. Hero models use tint index 0 for their baked
 * micro-water and tint index 1 for miniature oak foliage.
 */
@EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
public final class YuanxianClient {
    /** Vanilla default still-water color (used when no level/pos is available). */
    private static final int DEFAULT_WATER = 0x3F76E4;

    private YuanxianClient() {
    }

    @SubscribeEvent
    static void registerEntityRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(com.example.yuanxian.sect.SectCourtContent.LIFT.get(),
            com.example.yuanxian.client.entity.SectLiftRenderer::new);
        event.registerEntityRenderer(ModEntities.NASCENT_DEMON.get(), com.example.yuanxian.client.entity.NascentDemonRenderer::new);
        for (var type : com.example.yuanxian.entity.undead.UndeadEntities.TYPES.values()) BeastRenderer.register(event, type);
        for (var type : com.example.yuanxian.legacy.LegacyContent.BEASTS.values()) event.registerEntityRenderer(type.get(),context->new com.example.yuanxian.client.entity.beast.LegacyBeastRenderer(context,type.getId()));
        event.registerEntityRenderer(com.example.yuanxian.legacy.LegacyContent.PROJECTION.get(),com.example.yuanxian.client.entity.beast.LegacyProjectionRenderer::new);
        event.registerEntityRenderer(com.example.yuanxian.entity.undead.UndeadEntities.ARROW.get(), com.example.yuanxian.client.entity.UndeadArrowRenderer::new);
        event.registerBlockEntityRenderer(com.example.yuanxian.block.ModBlockEntities.QUENCHING_TROUGH.get(),
                com.example.yuanxian.client.forging.QuenchingTroughRenderer::new);
        event.registerBlockEntityRenderer(com.example.yuanxian.block.ModBlockEntities.FORGING_DING.get(),
                com.example.yuanxian.client.forging.FoundryStationRenderer::new);
        event.registerBlockEntityRenderer(com.example.yuanxian.block.ModBlockEntities.HEATING_KILN.get(),com.example.yuanxian.client.forging.FoundryStationRenderer::new);
        event.registerBlockEntityRenderer(com.example.yuanxian.block.ModBlockEntities.ASSEMBLY_TABLE.get(),com.example.yuanxian.client.forging.FoundryStationRenderer::new);
        event.registerBlockEntityRenderer(com.example.yuanxian.block.ModBlockEntities.FORGING_ANVIL.get(),
                com.example.yuanxian.client.forging.ForgingAnvilRenderer::new);
        event.registerEntityRenderer(ModEntities.SIMPLE_FOX.get(), SimpleFoxRenderer::new);
        event.registerEntityRenderer(
                ModEntities.RIDEABLE_FLYING_SWORD.get(),
                RideableFlyingSwordRenderer::new);
        NpcRenderer.register(event, ModEntities.EVIL_CULTIVATOR);
        NpcRenderer.register(event, ModEntities.RIDGE_REAVER, RidgeReaverEntity.LOOKS);
        BeastRenderer.register(event, ModEntities.ASH_TALISMANIST);
        BeastRenderer.register(event, ModEntities.THORNBACK_BADGER);
        BeastRenderer.register(event, ModEntities.REDPLATE_LIZARD);
        BeastRenderer.register(event, ModEntities.FROSTPLUME_PHEASANT);
        BeastRenderer.register(event, ModEntities.LANTERN_SPORELING);
        BeastRenderer.register(event, ModEntities.DEMON_WOLF);
        BeastRenderer.register(event, ModEntities.THUNDER_TIGER);
        BeastRenderer.register(event, ModEntities.LOTUS_GUARD);
        BeastRenderer.register(event, ModEntities.TOMB_CORPSE_KING);
        NascentBossRenderer.registerBoss(event, ModEntities.PEI_SHOUDENG);
        NascentBossRenderer.registerBoss(event, ModEntities.ZHAOPO_PEACOCK);
        FinalBossRenderer.registerBoss(event, ModEntities.YAN_DENGZHEN);
        FinalBossRenderer.registerBoss(event, ModEntities.ZHU_JIUYIN);
        event.registerEntityRenderer(ModEntities.NINE_TAILED_FOX.get(), NineTailedFoxRenderer::new);
        for (var type : ModEntities.HUMAN_BOSSES.values())
            event.registerEntityRenderer(type.get(), context -> new HumanBossRenderer(context, type.getId()));
        BeastRenderer.register(event, ModEntities.LANTERN_CARRIER);
        BeastRenderer.register(event, ModEntities.CLIFF_RAY);
        BeastRenderer.register(event, ModEntities.TIDE_MUD_CRAB);
        BeastRenderer.register(event, ModEntities.HOOK_JAW_SCORPION);
        BeastRenderer.register(event, ModEntities.TIDE_DRAGON);
        BeastRenderer.register(event, ModEntities.STELE_APE);
        for (var type : ModEntities.PROVINCIAL_FAUNA.values()) BeastRenderer.register(event, type);
        for (var type : ModEntities.PROVINCIAL_ENEMIES.values()) BeastRenderer.register(event, type);
        NpcRenderer.register(event, ModEntities.CULTIVATOR, CultivatorEntity.LOOKS);
    }

    @SubscribeEvent
    static void registerWorkshopModels(net.neoforged.neoforge.client.event.ModelEvent.RegisterAdditional event) {
        com.example.yuanxian.client.forging.ForgingAnvilRenderer.registerModels(event);
    }

    @SubscribeEvent
    static void registerLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        for (var type : com.example.yuanxian.entity.undead.UndeadEntities.TYPES.values()) BeastRenderer.registerLayer(event, type.getId());
        for (var type : com.example.yuanxian.legacy.LegacyContent.BEASTS.values()) BeastRenderer.registerLayer(event,type.getId());
        NpcRenderer.registerLayer(event, ModEntities.EVIL_CULTIVATOR.getId());
        NpcRenderer.registerLayer(event, ModEntities.RIDGE_REAVER.getId(), RidgeReaverEntity.LOOKS);
        BeastRenderer.registerLayer(event, ModEntities.ASH_TALISMANIST.getId());
        BeastRenderer.registerLayer(event, ModEntities.THORNBACK_BADGER.getId());
        BeastRenderer.registerLayer(event, ModEntities.REDPLATE_LIZARD.getId());
        BeastRenderer.registerLayer(event, ModEntities.FROSTPLUME_PHEASANT.getId());
        BeastRenderer.registerLayer(event, ModEntities.LANTERN_SPORELING.getId());
        BeastRenderer.registerLayer(event, ModEntities.DEMON_WOLF.getId());
        BeastRenderer.registerLayer(event, ModEntities.THUNDER_TIGER.getId());
        BeastRenderer.registerLayer(event, ModEntities.LOTUS_GUARD.getId());
        BeastRenderer.registerLayer(event, ModEntities.TOMB_CORPSE_KING.getId());
        BeastRenderer.registerLayer(event, ModEntities.PEI_SHOUDENG.getId());
        BeastRenderer.registerLayer(event, ModEntities.ZHAOPO_PEACOCK.getId());
        BeastRenderer.registerLayer(event, ModEntities.YAN_DENGZHEN.getId());
        BeastRenderer.registerLayer(event, ModEntities.ZHU_JIUYIN.getId());
        for (var type : ModEntities.HUMAN_BOSSES.values()) BeastRenderer.registerLayer(event, type.getId());
        BeastRenderer.registerLayer(event, ModEntities.LANTERN_CARRIER.getId());
        BeastRenderer.registerLayer(event, ModEntities.CLIFF_RAY.getId());
        BeastRenderer.registerLayer(event, ModEntities.TIDE_MUD_CRAB.getId());
        BeastRenderer.registerLayer(event, ModEntities.HOOK_JAW_SCORPION.getId());
        BeastRenderer.registerLayer(event, ModEntities.TIDE_DRAGON.getId());
        BeastRenderer.registerLayer(event, ModEntities.STELE_APE.getId());
        for (var type : ModEntities.PROVINCIAL_FAUNA.values()) BeastRenderer.registerLayer(event, type.getId());
        for (var type : ModEntities.PROVINCIAL_ENEMIES.values()) BeastRenderer.registerLayer(event, type.getId());
        NpcRenderer.registerLayer(event, ModEntities.CULTIVATOR.getId(), CultivatorEntity.LOOKS);
    }

    /**
     * Composed textures (recoloured NPC skins, ledger portraits) are built from resources on first
     * use; a resource reload releases them so the next frame rebuilds them from the new files.
     */
    @SubscribeEvent
    static void registerReloadListeners(RegisterClientReloadListenersEvent event) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                (net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut ignored) ->
                        com.example.yuanxian.tuning.GameplayTuning.disconnect());
        com.example.yuanxian.resources.AppearanceResources.bind(net.minecraft.client.Minecraft.getInstance().getResourceManager());
        event.registerReloadListener((ResourceManagerReloadListener) resources -> {
            com.example.yuanxian.client.entity.FlyingSwordVisuals.reload();
            NpcSkins.clear();
            StreetCrowd.reload(resources);
            PortraitTextures.clear();
            com.example.yuanxian.client.cultivation.panel.PanelAssets.reload(resources);
        });
    }

    @SubscribeEvent
    static void registerBlockColors(RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tintIndex) -> level != null && pos != null
                ? BiomeColors.getAverageGrassColor(level, pos) : 0x91BD59, RoadContent.DIAGONAL.get());
        event.register(
                (state, level, pos, tintIndex) ->
                        (level != null && pos != null)
                                ? BiomeColors.getAverageWaterColor(level, pos)
                                : DEFAULT_WATER,
                ModBlocks.ROCKERY_CASCADE.get());
        event.register(
                (state, level, pos, tintIndex) -> {
                    if (tintIndex == 1) {
                        return (level != null && pos != null)
                                ? BiomeColors.getAverageFoliageColor(level, pos)
                                : 0x48B518;
                    }
                    return (level != null && pos != null)
                            ? BiomeColors.getAverageWaterColor(level, pos)
                            : DEFAULT_WATER;
                },
                ModBlocks.ROCKERY_BLOCK.get());
    }
}
