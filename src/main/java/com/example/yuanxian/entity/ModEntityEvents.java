package com.example.yuanxian.entity;

import com.example.yuanxian.entity.npc.EvilCultivatorEntity;
import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.entity.beast.BeastDefinitions;
import com.example.yuanxian.entity.beast.BeastEntity;
import com.example.yuanxian.entity.beast.DemonWolfEntity;
import com.example.yuanxian.entity.beast.ThunderTigerEntity;
import com.example.yuanxian.entity.beast.LotusGuardEntity;
import com.example.yuanxian.entity.beast.LanternCarrierEntity;
import com.example.yuanxian.entity.beast.CliffRayEntity;
import com.example.yuanxian.entity.beast.LotusGuardRules;
import com.example.yuanxian.entity.beast.HumanBossRules;
import com.example.yuanxian.entity.beast.ProvincialEnemy;
import com.example.yuanxian.entity.beast.ProvincialHostiles;
import com.example.yuanxian.entity.npc.CultivatorEntity;
import com.example.yuanxian.wilderness.WildernessRules;
import com.example.yuanxian.wilderness.runtime.WildernessRuntime;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Fox;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import com.example.yuanxian.entity.beast.FieldAmbientBeast;

@EventBusSubscriber(modid = YuanxianMod.MOD_ID)
public final class ModEntityEvents {
    private ModEntityEvents() {
    }

    @SubscribeEvent
    public static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(ModEntities.NASCENT_DEMON.get(), NascentDemon.createAttributes().build());
        for (var type : com.example.yuanxian.legacy.LegacyContent.BEASTS.values())
            event.put(type.get(), BeastEntity.createAttributes(BeastDefinitions.bundled().require(type.getId())).build());
        for (var type : com.example.yuanxian.entity.undead.UndeadEntities.TYPES.values()) {
            event.put(type.get(), BeastEntity.createAttributes(BeastDefinitions.bundled().require(type.getId())).build());
        }
        com.example.yuanxian.wilderness.ExpeditionRules.get();
        event.put(ModEntities.EVIL_CULTIVATOR.get(), EvilCultivatorEntity.createAttributes().build());
        event.put(ModEntities.RIDGE_REAVER.get(), com.example.yuanxian.entity.npc.RidgeReaverEntity.createAttributes().build());
        event.put(ModEntities.ASH_TALISMANIST.get(), BeastEntity.createAttributes(BeastDefinitions.bundled().require(com.example.yuanxian.entity.beast.AshTalismanistEntity.ID)).build());
        event.put(ModEntities.THORNBACK_BADGER.get(), BeastEntity.createAttributes(BeastDefinitions.bundled().require(com.example.yuanxian.entity.beast.ThornbackBadgerEntity.ID)).build());
        event.put(ModEntities.REDPLATE_LIZARD.get(), BeastEntity.createAttributes(BeastDefinitions.bundled().require(com.example.yuanxian.entity.beast.RedplateLizardEntity.ID)).build());
        event.put(ModEntities.FROSTPLUME_PHEASANT.get(), BeastEntity.createAttributes(BeastDefinitions.bundled().require(com.example.yuanxian.entity.beast.FrostplumePheasantEntity.ID)).build());
        event.put(ModEntities.LANTERN_SPORELING.get(), BeastEntity.createAttributes(BeastDefinitions.bundled().require(com.example.yuanxian.entity.beast.LanternSporelingEntity.ID)).build());
        WildernessRules.bundled(); // reject malformed encounter ranges at startup
        com.example.yuanxian.entity.beast.ThunderTigerRules.bundled();
        event.put(ModEntities.SIMPLE_FOX.get(), Fox.createAttributes().build());
        // Beast data loads here on both sides; a broken file stops startup.
        event.put(ModEntities.DEMON_WOLF.get(),
                BeastEntity.createAttributes(BeastDefinitions.bundled().require(DemonWolfEntity.ID)).build());
        event.put(ModEntities.CULTIVATOR.get(), CultivatorEntity.createAttributes().build());
        event.put(ModEntities.THUNDER_TIGER.get(),
                BeastEntity.createAttributes(BeastDefinitions.bundled().require(ThunderTigerEntity.ID)).build());
        event.put(ModEntities.LANTERN_CARRIER.get(), BeastEntity.createAttributes(
                BeastDefinitions.bundled().require(LanternCarrierEntity.ID)).build());
        var ray = BeastDefinitions.bundled().require(CliffRayEntity.ID);
        CliffRayEntity.validateMoves(ray);
        event.put(ModEntities.CLIFF_RAY.get(), BeastEntity.createAttributes(ray).build());
        var lotus = BeastDefinitions.bundled().require(LotusGuardEntity.ID);
        LotusGuardRules.validateMoves(lotus);
        event.put(ModEntities.LOTUS_GUARD.get(), BeastEntity.createAttributes(lotus).build());
        event.put(ModEntities.TOMB_CORPSE_KING.get(),
                BeastEntity.createAttributes(BeastDefinitions.bundled().require(ModEntities.TOMB_CORPSE_KING.getId())).build());
        event.put(ModEntities.PEI_SHOUDENG.get(),
                BeastEntity.createAttributes(BeastDefinitions.bundled().require(ModEntities.PEI_SHOUDENG.getId())).build());
        event.put(ModEntities.ZHAOPO_PEACOCK.get(),
                BeastEntity.createAttributes(BeastDefinitions.bundled().require(ModEntities.ZHAOPO_PEACOCK.getId())).build());
        event.put(ModEntities.YAN_DENGZHEN.get(),
                BeastEntity.createAttributes(BeastDefinitions.bundled().require(ModEntities.YAN_DENGZHEN.getId())).build());
        event.put(ModEntities.ZHU_JIUYIN.get(),
                BeastEntity.createAttributes(BeastDefinitions.bundled().require(ModEntities.ZHU_JIUYIN.getId())).build());
        event.put(ModEntities.NINE_TAILED_FOX.get(),
                BeastEntity.createAttributes(BeastDefinitions.bundled().require(ModEntities.NINE_TAILED_FOX.getId())).build());
        for (var type : ModEntities.HUMAN_BOSSES.values()) {
            var definition = BeastDefinitions.bundled().require(type.getId());
            HumanBossRules.get().check(definition);
            event.put(type.get(), BeastEntity.createAttributes(definition).build());
        }
        for (var type : java.util.List.of(ModEntities.TIDE_MUD_CRAB.get(), ModEntities.HOOK_JAW_SCORPION.get(),
                ModEntities.TIDE_DRAGON.get(), ModEntities.STELE_APE.get())) {
            var definition = BeastDefinitions.bundled().require(net.minecraft.world.entity.EntityType.getKey(type));
            event.put(type, BeastEntity.createAttributes(definition).build());
        }
        for (var type : ModEntities.PROVINCIAL_FAUNA.values()) {
            var definition = BeastDefinitions.bundled().require(type.getId());
            var attributes = BeastEntity.createAttributes(definition);
            var rule = com.example.yuanxian.entity.beast.ProvincialFauna.require(type.getId().getPath());
            if (rule.behavior() == com.example.yuanxian.entity.beast.ProvincialFauna.Behavior.FLY)
                attributes.add(net.minecraft.world.entity.ai.attributes.Attributes.FLYING_SPEED, definition.attributes().movementSpeed());
            event.put(type.get(), attributes.build());
        }
        for (var type : ModEntities.PROVINCIAL_ENEMIES.values()) {
            var definition = BeastDefinitions.bundled().require(type.getId());
            var rule = ProvincialHostiles.require(type.getId());
            if (definition.moves().size() != rule.moveContexts().size()
                    || definition.moves().stream().anyMatch(move -> !rule.moveContexts().containsKey(move.id()))) {
                throw new IllegalArgumentException("州域敌人的招式规则不完整 " + type.getId());
            }
            var attributes = BeastEntity.createAttributes(definition);
            if (rule.behavior() == ProvincialHostiles.Behavior.WING) {
                attributes.add(Attributes.FLYING_SPEED, definition.attributes().movementSpeed());
            }
            event.put(type.get(), attributes.build());
        }
    }

    @SubscribeEvent
    public static void registerSpawnPlacements(RegisterSpawnPlacementsEvent event) {
        for (var type : ModEntities.PROVINCIAL_FAUNA.values())
            event.register(type.get(), SpawnPlacementTypes.NO_RESTRICTIONS, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    com.example.yuanxian.entity.beast.ProvincialAnimal::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE);
        for (var type : ModEntities.PROVINCIAL_ENEMIES.values())
            event.register(type.get(), SpawnPlacementTypes.NO_RESTRICTIONS, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    ProvincialEnemy::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE);
        // The crab's mud floor is lower than a full cube. Its own predicate checks the substrate.
        event.register(ModEntities.TIDE_MUD_CRAB.get(), SpawnPlacementTypes.NO_RESTRICTIONS,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, FieldAmbientBeast::checkSpawn,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(ModEntities.HOOK_JAW_SCORPION.get(), SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, FieldAmbientBeast::checkSpawn,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(ModEntities.LANTERN_CARRIER.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                LanternCarrierEntity::checkSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(ModEntities.CLIFF_RAY.get(), SpawnPlacementTypes.NO_RESTRICTIONS, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                CliffRayEntity::checkSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE);
        for (var entry : com.example.yuanxian.legacy.LegacyContent.BEASTS.entrySet()) {
            if(com.example.yuanxian.legacy.LegacyRules.get().beast(entry.getKey()).spawn().equals("natural"))
                event.register(entry.getValue().get(),SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        com.example.yuanxian.legacy.LegacyEvents::checkSpawn,RegisterSpawnPlacementsEvent.Operation.REPLACE);
        }
        for (var type : com.example.yuanxian.entity.undead.UndeadEntities.TYPES.values()) {
            event.register(type.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    com.example.yuanxian.entity.undead.UndeadSpawns::check, RegisterSpawnPlacementsEvent.Operation.REPLACE);
        }
        event.register(ModEntities.EVIL_CULTIVATOR.get(), SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, EvilCultivatorEntity::checkSpawn,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(ModEntities.RIDGE_REAVER.get(), SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, com.example.yuanxian.wilderness.WildernessRosterRuntime::checkSpawn,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(ModEntities.ASH_TALISMANIST.get(), SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, com.example.yuanxian.wilderness.WildernessRosterRuntime::checkSpawn,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(ModEntities.THORNBACK_BADGER.get(), SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, com.example.yuanxian.wilderness.WildernessRosterRuntime::checkSpawn,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(ModEntities.REDPLATE_LIZARD.get(), SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, com.example.yuanxian.wilderness.WildernessRosterRuntime::checkSpawn,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(ModEntities.FROSTPLUME_PHEASANT.get(), SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, com.example.yuanxian.wilderness.WildernessRosterRuntime::checkSpawn,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(ModEntities.LANTERN_SPORELING.get(), SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, com.example.yuanxian.wilderness.WildernessRosterRuntime::checkSpawn,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(ModEntities.DEMON_WOLF.get(), SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, WildernessRuntime::checkWolfSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(
                ModEntities.SIMPLE_FOX.get(),
                SpawnPlacementTypes.NO_RESTRICTIONS,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                (entityType, level, spawnType, pos, random) ->
                        Fox.checkFoxSpawnRules(EntityType.FOX, level, spawnType, pos, random),
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }
}
