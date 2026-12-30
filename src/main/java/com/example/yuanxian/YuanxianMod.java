package com.example.yuanxian;

import com.example.yuanxian.command.ModCommands;

import com.example.yuanxian.block.ModBlockEntities;
import com.example.yuanxian.alchemy.AlchemyMenus;
import com.example.yuanxian.alchemy.AlchemyRules;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import com.example.yuanxian.block.ModBlocks;
import com.example.yuanxian.combat.CombatAttachments;
import com.example.yuanxian.combat.CombatCommands;
import com.example.yuanxian.combat.CombatEvents;
import com.example.yuanxian.combat.CombatParticles;
import com.example.yuanxian.combat.CombatSounds;
import com.example.yuanxian.cultivation.CultivationAttachments;
import com.example.yuanxian.cultivation.CultivationCommands;
import com.example.yuanxian.cultivation.CultivationEvents;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.time.CultivationServerConfig;
import com.example.yuanxian.entity.ModEntities;
import com.example.yuanxian.entity.RideableFlyingSwordEntity;
import com.example.yuanxian.entity.beast.BeastCommands;
import com.example.yuanxian.item.ModDataComponents;
import com.example.yuanxian.item.ModItems;
import com.example.yuanxian.network.ModPayloads;
import com.example.yuanxian.region.runtime.RegionCommands;
import com.example.yuanxian.region.runtime.RegionRuntimeService;
import com.example.yuanxian.sect.SectGenerator;
import com.example.yuanxian.sect.SectStructures;
import com.example.yuanxian.sim.runtime.WorldSimCommands;
import com.example.yuanxian.sim.runtime.WorldSimRuntime;
import com.example.yuanxian.sim.runtime.WorldSimServerConfig;
import com.example.yuanxian.stats.runtime.ModStatsAttributes;
import com.example.yuanxian.stats.runtime.StatsCommands;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import com.example.yuanxian.wilderness.runtime.WildernessRuntime;
import com.example.yuanxian.town.TownGenerator;
import com.example.yuanxian.town.ModBlockFallback;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Comparator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Ships yuanxian structure NBTs as datapack resources and exposes small
 * debug commands for in-game NeoForge validation. Registers the cultivation
 * sect as a custom worldgen {@link SectStructures#SECT structure} — a rare,
 * biome-gated landmark whose mountain is derived from the compound's terrace
 * profile (反推山形) and baked into chunks; locatable via
 * {@code /locate structure yuanxian:sect} and force-generatable via
 * {@code /yuanxian sect worldgen [seed] [variant]}.
 */
@Mod(YuanxianMod.MOD_ID)
public final class YuanxianMod {
    public static final String MOD_ID = ModBrand.NAMESPACE;
    private static final int GALLERY_SPACING = 128;
    private static final List<String> GALLERY_GROUP_ORDER = List.of(
            "house",
            "shop",
            "blacksmith",
            "chinese_courtyard",
            "civic",
            "cultivation_town",
            "cultivation_sect",
            "chinese_review",
            "test",
            "other");
    private static final Logger LOGGER = LoggerFactory.getLogger(YuanxianMod.class);

    public YuanxianMod(IEventBus modEventBus, ModContainer modContainer) {
        com.example.yuanxian.resources.BuiltinResources.initialize(modContainer);
        com.example.yuanxian.tuning.GameplayTuning.register();
        LOGGER.info("{}模组已载入", ModBrand.DISPLAY_NAME);
        com.example.yuanxian.legacy.LegacyContent.initialize();
        modContainer.registerConfig(ModConfig.Type.SERVER, CultivationServerConfig.SPEC);
        modContainer.registerConfig(ModConfig.Type.SERVER, com.example.yuanxian.forging.WorkshopChainConfig.SPEC,
                com.example.yuanxian.forging.WorkshopChainConfig.FILE_NAME);
        modContainer.registerConfig(ModConfig.Type.SERVER, com.example.yuanxian.housing.HousingConfig.SPEC,"yuanxian-housing-server.toml");
        modContainer.registerConfig(ModConfig.Type.SERVER, WorldSimServerConfig.SPEC, WorldSimServerConfig.FILE_NAME);
        modContainer.registerConfig(ModConfig.Type.COMMON, com.example.yuanxian.worldplan.runtime.FoundingSiteConfig.SPEC,
                com.example.yuanxian.worldplan.runtime.FoundingSiteConfig.FILE_NAME);
        modContainer.registerConfig(ModConfig.Type.SERVER, com.example.yuanxian.exploration.ExplorationServerConfig.SPEC,
                com.example.yuanxian.exploration.ExplorationServerConfig.FILE_NAME);
        modContainer.registerConfig(ModConfig.Type.SERVER, com.example.yuanxian.compat.waystones.WaystonesPricingConfig.SPEC,
                com.example.yuanxian.compat.waystones.WaystonesPricingConfig.FILE_NAME);
        modEventBus.addListener(com.example.yuanxian.compat.waystones.WaystonesPricingConfig::validate);
        modEventBus.addListener(CultivationServerConfig::onConfigLoading);
        modEventBus.addListener(CultivationServerConfig::onConfigReloading);
        ModEntities.register(modEventBus);
        com.example.yuanxian.golem.GolemContent.register(modEventBus);
        com.example.yuanxian.wilderness.VanillaMonsterSpawnModifier.register(modEventBus);
        com.example.yuanxian.entity.npc.CultivatorAppearance.register();
        ModBlocks.register(modEventBus);
        com.example.yuanxian.block.OtherworldHerbFeature.register(modEventBus);
        com.example.yuanxian.courtyard.CourtyardContent.register(modEventBus);
        com.example.yuanxian.housing.HousingContent.register(modEventBus);
        ModBlockEntities.register(modEventBus);
        com.example.yuanxian.forging.ForgingMenus.register(modEventBus);
        com.example.yuanxian.sim.runtime.commerce.CommerceMenus.register(modEventBus);
        com.example.yuanxian.forging.ForgingFeatures.register(modEventBus);
        com.example.yuanxian.forging.ForgingMinerals.register(modEventBus);
        modEventBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> { com.example.yuanxian.forging.ForgingRules.get(); }));
        AlchemyMenus.register(modEventBus);
        com.example.yuanxian.talisman.TalismanContent.register(modEventBus);
        com.example.yuanxian.alchemy.array.AlchemyArrayContent.register(modEventBus);
        com.example.yuanxian.arrayterminal.ArrayTerminalMenu.register(modEventBus);
        com.example.yuanxian.qiankun.QiankunContent.register(modEventBus);
        com.example.yuanxian.arrayterminal.QiankunTerminalMenu.register(modEventBus);
        com.example.yuanxian.forging.array.ForgingArrayContent.register(modEventBus);
        com.example.yuanxian.enchanting.EnchantingContent.register(modEventBus);
        com.example.yuanxian.gathering.GatheringContent.register(modEventBus);
        com.example.yuanxian.production.ProductionContent.register(modEventBus);
        com.example.yuanxian.industry.IndustryContent.register(modEventBus);
        com.example.yuanxian.logistics.LogisticsContent.register(modEventBus, modContainer);
        com.example.yuanxian.spiritstone.SpiritStoneInterfaceContent.register(modEventBus);
        if (net.neoforged.fml.ModList.get().isLoaded("curios")) {
            com.example.yuanxian.compat.curios.CuriosSpiritStones.register();
        }
        com.example.yuanxian.machine.ChamberContent.register(modEventBus);
        com.example.yuanxian.logistics.array.SpaceArrayContent.register(modEventBus);
        com.example.yuanxian.orchard.OrchardContent.register(modEventBus);
        com.example.yuanxian.decoration.SwordQiDecorationContent.register(modEventBus);
        com.example.yuanxian.decoration.DemonPactPillarContent.register(modEventBus);
        com.example.yuanxian.manor.ManorContent.register(modEventBus);
        com.example.yuanxian.qianji.QianjiContent.register(modEventBus);
        com.example.yuanxian.worldplan.roads.RoadContent.register(modEventBus);
        modEventBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> { AlchemyRules.get(); }));
        com.example.yuanxian.aptitude.AptitudeContent.bootstrap();
        com.example.yuanxian.storagebag.StorageBagContent.register(modEventBus);
        ModItems.register(modEventBus);
        com.example.yuanxian.kitchen.KitchenContent.register(modEventBus);
        com.example.yuanxian.citygate.CityGateContent.register(modEventBus);
        com.example.yuanxian.worldplan.landmark.CapitalLandmarkContent.register(modEventBus);
        com.example.yuanxian.market.MarketContent.register(modEventBus);
        com.example.yuanxian.wilderness.landmark.LandmarkContent.register(modEventBus);
        com.example.yuanxian.furniture.FurnitureContent.register(modEventBus);
        com.example.yuanxian.tempering.TubContent.register(modEventBus);
        com.example.yuanxian.wilderness.dungeon.RuinCompass.register(modEventBus);
        com.example.yuanxian.item.BeastMaterialContent.register(modEventBus);
        com.example.yuanxian.equipment.EquipmentContent.register(modEventBus);
        com.example.yuanxian.equipment.immortal.ImmortalEquipmentContent.register(modEventBus);
        com.example.yuanxian.block.IngotBlockContent.register(modEventBus);
        com.example.yuanxian.block.WayBedContent.register(modEventBus);
        com.example.yuanxian.sect.SectCourtContent.register(modEventBus);
        com.example.yuanxian.exploration.ExplorationLoot.register(modEventBus);
        com.example.yuanxian.journey.JourneyTriggers.register(modEventBus);
        ModDataComponents.register(modEventBus);
        CombatSounds.register(modEventBus);
        com.example.yuanxian.forging.WorkshopSounds.register(modEventBus);
        com.example.yuanxian.entity.beast.ThunderTigerSounds.register(modEventBus);
        CombatParticles.register(modEventBus);
        ModStatsAttributes.register(modEventBus);
        ModPayloads.register(modEventBus);
        ModCultivationRegistries.register(modEventBus);
        CultivationAttachments.register(modEventBus);
        CombatAttachments.register(modEventBus);
        com.example.yuanxian.player.StarterSupplies.register(modEventBus, modContainer);
        com.example.yuanxian.worldplan.roads.RoadTravel.register(modContainer);
        CultivationEvents.register();
        com.example.yuanxian.tide.BeastTideRuntime.register();
        com.example.yuanxian.aptitude.AptitudeCultivation.register();
        com.example.yuanxian.sim.runtime.player.MentorCopies.register();
        com.example.yuanxian.sim.runtime.player.MentorTrial.register();
        CombatEvents.register();
        SectStructures.register(modEventBus);
        com.example.yuanxian.regiongen.BayTerracesStructures.register(modEventBus);
        com.example.yuanxian.worldplan.runtime.WorldPlanRuntime.register(modEventBus);
        com.example.yuanxian.worldplan.townmap.TownMapRuntime.register();
        NeoForge.EVENT_BUS.addListener(this::registerCommands);
        com.example.yuanxian.estate.EstateRuntime.register();
        com.example.yuanxian.housing.HousingRuntime.register();
        NeoForge.EVENT_BUS.addListener(this::onServerStarted);
        NeoForge.EVENT_BUS.addListener(RegionRuntimeService::onServerStarted);
        NeoForge.EVENT_BUS.addListener(RegionRuntimeService::onServerStopping);
        com.example.yuanxian.story.realm.QianzhenRealms.register();
        com.example.yuanxian.manor.ManorCommands.registerRuntime();
        WorldSimRuntime.register(); // after the region runtime: genesis needs its graph
        com.example.yuanxian.story.scene.QianzhenScene.register();
        com.example.yuanxian.story.npc.QianzhenActors.register();
        com.example.yuanxian.story.StoryRuntime.register(modEventBus);
        com.example.yuanxian.story.capital.CapitalOpeningRuntime.register();
        StatsRuntime.register();
        com.example.yuanxian.equipment.immortal.ArmorSetAbilities.register();
        // Aegis consumes damage after typed resistance, without altering vanilla absorption.
        com.example.yuanxian.cultivation.fate.PillAegisRuntime.register();
        com.example.yuanxian.combat.foundation.FoundationRuntime.register();
        com.example.yuanxian.cultivation.fate.FateDefenses.register();
        com.example.yuanxian.cultivation.fate.HeavyHandRuntime.register();
        com.example.yuanxian.cultivation.fate.TemperedBonesRuntime.register();
        com.example.yuanxian.cultivation.fate.SwordHeartRuntime.register();
        com.example.yuanxian.cultivation.fate.FireSpiritRuntime.register();
        com.example.yuanxian.cultivation.tribulation.TribulationManager.register();
        NeoForge.EVENT_BUS.addListener(com.example.yuanxian.ruins.RuinGuardians::onJoin);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, com.example.yuanxian.ruins.BattleReceipts::death);
        NeoForge.EVENT_BUS.addListener(com.example.yuanxian.ruins.BattleReceipts::leave);
        NeoForge.EVENT_BUS.addListener(com.example.yuanxian.ruins.BattleReceipts::conversion);
        com.example.yuanxian.wilderness.dungeon.DungeonRuntime.register();
        com.example.yuanxian.quest.QuestRuntime.register();
        com.example.yuanxian.drops.DropRuntime.register();
        ModCommands.register();
        WildernessRuntime.register();
        com.example.yuanxian.exploration.boss.BossRuntime.register();
        com.example.yuanxian.exploration.ExplorationRuntime.register();
        com.example.yuanxian.arrival.ArrivalRuntime.register();
        // Judge lethal tournament hits after the regular LOWEST damage modifiers.
        com.example.yuanxian.sim.runtime.player.SectTournamentRuntime.register();
        NeoForge.EVENT_BUS.addListener(this::onPlayerLoggedOut);
        NeoForge.EVENT_BUS.addListener(this::onPlayerChangedDimension);
    }

    private void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            RideableFlyingSwordEntity.recallOwned(player);
        }
    }

    private void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            RideableFlyingSwordEntity.recallOwned(player);
        }
    }

    private void onServerStarted(ServerStartedEvent event) {
        ModBlocks.verifyRegistered();
        ModBlockFallback.onServerStarted(event);
    }

    private void registerCommands(RegisterCommandsEvent event) {
        com.example.yuanxian.aptitude.AptitudeCommands.register(event.getDispatcher());
        com.example.yuanxian.manor.ManorCommands.register(event.getDispatcher());
        com.example.yuanxian.qianji.QianjiCommands.register(event.getDispatcher());
        com.example.yuanxian.combat.foundation.FoundationCommands.register(event.getDispatcher());
        com.example.yuanxian.spiritstone.SpiritStoneCommands.register(event.getDispatcher());
        event.getDispatcher().register(
                ModCommands.adminRoot()
                        .then(Commands.literal("place")
                                .then(Commands.argument("structure_id", StringArgumentType.string())
                                        .executes(ctx -> placeNamedStructure(
                                                ctx.getSource(),
                                                StringArgumentType.getString(ctx, "structure_id")))))
                        .then(Commands.literal("placeat")
                                .then(Commands.argument("structure_id", StringArgumentType.string())
                                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                                .executes(ctx -> placeNamedStructureAt(
                                                        ctx.getSource(),
                                                        StringArgumentType.getString(ctx, "structure_id"),
                                                        BlockPosArgument.getBlockPos(ctx, "pos"))))))
                        .then(Commands.literal("list")
                                .executes(ctx -> listStructures(ctx.getSource())))
                        .then(Commands.literal("town")
                                .executes(ctx -> TownGenerator.generate(
                                        ctx.getSource(),
                                        TownGenerator.seedFromSource(ctx.getSource())))
                                .then(Commands.argument("seed", LongArgumentType.longArg())
                                        .executes(ctx -> TownGenerator.generate(
                                                ctx.getSource(),
                                                LongArgumentType.getLong(ctx, "seed")))))
                        .then(Commands.literal("townat")
                                .then(Commands.argument("seed", LongArgumentType.longArg())
                                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                                .executes(ctx -> TownGenerator.generateAt(
                                                        ctx.getSource(),
                                                        LongArgumentType.getLong(ctx, "seed"),
                                                        BlockPosArgument.getBlockPos(ctx, "pos"))))))
                        .then(Commands.literal("sect")
                                .executes(ctx -> SectGenerator.generate(
                                        ctx.getSource(),
                                        SectGenerator.seedFromSource(ctx.getSource())))
                                .then(Commands.argument("seed", LongArgumentType.longArg())
                                        .executes(ctx -> SectGenerator.generate(
                                                ctx.getSource(),
                                                LongArgumentType.getLong(ctx, "seed"))))
                                .then(Commands.literal("worldgen")
                                        .executes(ctx -> SectGenerator.generateForced(
                                                ctx.getSource(),
                                                SectGenerator.seedFromSource(ctx.getSource()), null))
                                        .then(Commands.argument("seed", LongArgumentType.longArg())
                                                .executes(ctx -> SectGenerator.generateForced(
                                                        ctx.getSource(),
                                                        LongArgumentType.getLong(ctx, "seed"), null))
                                                .then(Commands.argument("variant", StringArgumentType.string())
                                                        .executes(ctx -> SectGenerator.generateForced(
                                                                ctx.getSource(),
                                                                LongArgumentType.getLong(ctx, "seed"),
                                                                StringArgumentType.getString(ctx, "variant")))))))
                        .then(Commands.literal("sectat")
                                .then(Commands.argument("seed", LongArgumentType.longArg())
                                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                                .executes(ctx -> SectGenerator.generateAt(
                                                        ctx.getSource(),
                                                        LongArgumentType.getLong(ctx, "seed"),
                                                        BlockPosArgument.getBlockPos(ctx, "pos")))))
                                .then(Commands.literal("worldgen")
                                        .then(Commands.argument("seed", LongArgumentType.longArg())
                                                .then(Commands.argument("variant", StringArgumentType.string())
                                                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                                                .executes(ctx -> SectGenerator.generateForcedAt(
                                                                        ctx.getSource(),
                                                                        LongArgumentType.getLong(ctx, "seed"),
                                                                        StringArgumentType.getString(ctx, "variant"),
                                                                        BlockPosArgument.getBlockPos(ctx, "pos"))))))))
                        .then(Commands.literal("gallery")
                                .executes(ctx -> placeGallery(ctx.getSource(), GalleryScope.ALL))
                                .then(Commands.literal("original")
                                        .executes(ctx -> placeGallery(ctx.getSource(), GalleryScope.ORIGINAL)))
                                .then(Commands.literal("cultivation")
                                        .executes(ctx -> placeGallery(ctx.getSource(), GalleryScope.CULTIVATION))))
                        .then(Commands.literal("galleryat")
                                .then(Commands.literal("all")
                                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                                .executes(ctx -> placeGalleryAt(
                                                        ctx.getSource(),
                                                        GalleryScope.ALL,
                                                        BlockPosArgument.getBlockPos(ctx, "pos")))))
                                .then(Commands.literal("original")
                                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                                .executes(ctx -> placeGalleryAt(
                                                        ctx.getSource(),
                                                        GalleryScope.ORIGINAL,
                                                        BlockPosArgument.getBlockPos(ctx, "pos")))))
                                .then(Commands.literal("cultivation")
                                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                                .executes(ctx -> placeGalleryAt(
                                                        ctx.getSource(),
                                                        GalleryScope.CULTIVATION,
                                                        BlockPosArgument.getBlockPos(ctx, "pos"))))))
                        .then(Commands.literal("spawn")
                                .then(Commands.literal("info")
                                        .executes(ctx -> RegionCommands.spawnInfo(ctx.getSource())))
                                .then(Commands.literal("recompute")
                                        .executes(ctx -> RegionCommands.spawnRecompute(ctx.getSource()))))
                        .then(CultivationCommands.command())
                        .then(CultivationCommands.pinyinCommand())
                        .then(CombatCommands.command())
                        .then(BeastCommands.command())
                        .then(StatsCommands.command())
                        .then(WorldSimCommands.command())
                        .then(com.example.yuanxian.sim.runtime.life.NpcLifeCommands.command()));
    }

    private int placeNamedStructure(CommandSourceStack source, String rawId) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        return placeNamedStructureAt(source, rawId, player.blockPosition());
    }

    private int placeNamedStructureAt(CommandSourceStack source, String rawId, BlockPos origin) {
        ResourceLocation structureId = parseStructureId(rawId);
        if (structureId == null) {
            source.sendFailure(Component.literal("Invalid yuanxian structure id: " + rawId));
            return 0;
        }

        return placeStructure(source, structureId, origin);
    }

    private int placeGallery(CommandSourceStack source, GalleryScope scope) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        return placeGalleryAt(source, scope, player.blockPosition());
    }

    private int placeGalleryAt(CommandSourceStack source, GalleryScope scope, BlockPos origin) {
        ServerLevel level = source.getLevel();
        List<ResourceLocation> structures = yuanxianStructures(level);

        if (structures.isEmpty()) {
            source.sendFailure(Component.literal("No yuanxian structures are loaded"));
            return 0;
        }

        int placed = 0;
        Map<String, List<ResourceLocation>> columns = groupedGalleryStructures(structures, scope);
        if (columns.isEmpty()) {
            source.sendFailure(Component.literal("No yuanxian " + scope.label() + " structures are loaded"));
            return 0;
        }

        int column = 0;
        for (List<ResourceLocation> columnStructures : columns.values()) {
            int row = 0;
            for (ResourceLocation id : columnStructures) {
                BlockPos pos = origin.offset(column * GALLERY_SPACING, 0, row * GALLERY_SPACING);
                if (placeStructure(source, id, pos) == 1) {
                    placed++;
                    row++;
                }
            }
            column++;
        }

        final int placedCount = placed;
        source.sendSuccess(
                () -> Component.literal("Placed yuanxian " + scope.label() + " gallery: "
                        + placedCount + " structures"),
                false);
        return placedCount;
    }

    private int listStructures(CommandSourceStack source) {
        List<ResourceLocation> structures = yuanxianStructures(source.getLevel());
        if (structures.isEmpty()) {
            source.sendFailure(Component.literal("No yuanxian structures are loaded"));
            return 0;
        }

        String names = structures.stream()
                .map(ResourceLocation::toString)
                .reduce((a, b) -> a + ", " + b)
                .orElse("");
        source.sendSuccess(
                () -> Component.literal("Loaded yuanxian structures (" + structures.size() + "): " + names),
                false);
        return structures.size();
    }

    private int placeStructure(CommandSourceStack source, ResourceLocation structureId, BlockPos origin) {
        ServerLevel level = source.getLevel();
        Optional<ModBlockFallback.LoadedTemplate> loadedTemplate = ModBlockFallback.loadTemplate(level, structureId);
        if (loadedTemplate.isEmpty()) {
            source.sendFailure(Component.literal("Missing structure template: " + structureId));
            return 0;
        }

        StructureTemplate template = loadedTemplate.get().template();
        BlockPos placementOrigin = origin.offset(0, placementYOffset(structureId), 0);
        boolean placed = template.placeInWorld(
                level,
                placementOrigin,
                placementOrigin,
                new StructurePlaceSettings(),
                level.getRandom(),
                Block.UPDATE_CLIENTS);
        if (!placed) {
            source.sendFailure(Component.literal("Failed to place structure template: " + structureId));
            return 0;
        }

        int substitutions = loadedTemplate.get().substitutions();
        source.sendSuccess(
                () -> Component.literal("Placed " + structureId + " at "
                        + placementOrigin.getX() + " " + placementOrigin.getY() + " " + placementOrigin.getZ()
                        + (substitutions > 0 ? " fallback_substitutions=" + substitutions : "")),
                false);
        return 1;
    }

    private static int placementYOffset(ResourceLocation structureId) {
        return structureId.getPath().startsWith("test_") ? 0 : -1;
    }

    private static ResourceLocation parseStructureId(String rawId) {
        String trimmed = rawId.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.indexOf(':') >= 0) {
            return ResourceLocation.tryParse(trimmed);
        }
        return ResourceLocation.tryBuild(MOD_ID, trimmed);
    }

    private static List<ResourceLocation> yuanxianStructures(ServerLevel level) {
        return level.getStructureManager()
                .listTemplates()
                .filter(id -> MOD_ID.equals(id.getNamespace()))
                .sorted(Comparator.comparing(ResourceLocation::getPath))
                .toList();
    }

    private static Map<String, List<ResourceLocation>> groupedGalleryStructures(
            List<ResourceLocation> structures,
            GalleryScope scope) {
        Map<String, List<ResourceLocation>> columns = new LinkedHashMap<>();
        for (String group : GALLERY_GROUP_ORDER) {
            columns.put(group, new ArrayList<>());
        }
        for (ResourceLocation id : structures) {
            String group = galleryGroup(id.getPath());
            if (scope.includesGroup(group)) {
                columns.computeIfAbsent(group, ignored -> new ArrayList<>()).add(id);
            }
        }
        columns.get("civic").sort(
                Comparator.<ResourceLocation>comparingInt(id -> civicGalleryOrder(id.getPath()))
                        .thenComparing(ResourceLocation::getPath));
        columns.entrySet().removeIf(entry -> entry.getValue().isEmpty());
        return columns;
    }

    private static String galleryGroup(String path) {
        if (path.startsWith("small_shop") || path.startsWith("medium_shop")) {
            return "shop";
        }
        if (path.startsWith("small_house") || path.startsWith("medium_house") || path.startsWith("big_house")) {
            return "house";
        }
        if (path.startsWith("blacksmith")) {
            return "blacksmith";
        }
        if (path.startsWith("chinese_courtyard")) {
            return "chinese_courtyard";
        }
        if (path.startsWith("tavern") || path.startsWith("lord_manor")) {
            return "civic";
        }
        if (path.startsWith("sect_") || path.startsWith("scripture_pavilion")
                || path.startsWith("alchemy_room") || path.startsWith("disciple_quarters")
                || path.startsWith("cultivation_sect")) {
            return "cultivation_sect";
        }
        if (path.startsWith("cultivation_") || path.startsWith("town_shrine")) {
            return "cultivation_town";
        }
        if (path.endsWith("_review")) {
            return "chinese_review";
        }
        if (path.startsWith("test_")) {
            return "test";
        }
        return "other";
    }

    private enum GalleryScope {
        ALL("all"),
        ORIGINAL("original"),
        CULTIVATION("cultivation");

        private final String label;

        GalleryScope(String label) {
            this.label = label;
        }

        private String label() {
            return label;
        }

        private boolean includesGroup(String group) {
            boolean cultivation = group.equals("cultivation_town") || group.equals("cultivation_sect");
            return switch (this) {
                case ALL -> true;
                case ORIGINAL -> !cultivation;
                case CULTIVATION -> cultivation;
            };
        }
    }

    private static int civicGalleryOrder(String path) {
        if (path.startsWith("tavern")) {
            return 0;
        }
        if (path.startsWith("lord_manor")) {
            return 1;
        }
        return 2;
    }

}
