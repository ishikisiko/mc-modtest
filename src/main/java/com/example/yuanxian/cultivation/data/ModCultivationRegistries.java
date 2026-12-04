package com.example.yuanxian.cultivation.data;

import com.example.yuanxian.alchemy.AlchemyRules;
import com.example.yuanxian.cultivation.meditation.StageBreakthroughPillItem;
import net.minecraft.core.registries.BuiltInRegistries;
import com.example.yuanxian.YuanxianMod;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DataPackRegistryEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public final class ModCultivationRegistries {
    public static final ResourceKey<Registry<com.example.yuanxian.cultivation.fate.FateDefinition>> INNATE_FATES = registryKey("innate_fate");
    public static final ResourceKey<Registry<RealmDefinition>> REALMS = registryKey("realm");
    public static final ResourceKey<Registry<SpiritualElementDefinition>> SPIRITUAL_ELEMENTS =
            registryKey("spiritual_element");
    public static final ResourceKey<Registry<TechniqueDefinition>> TECHNIQUES = registryKey("technique");
    public static final ResourceKey<Registry<SchoolDefinition>> SCHOOLS = registryKey("school");
    public static final ResourceKey<Registry<HeritageDefinition>> HERITAGES = registryKey("heritage");

    public static final ResourceKey<Registry<RealmDefinition>> REALM_REGISTRY_KEY = REALMS;
    public static final ResourceKey<Registry<SpiritualElementDefinition>> SPIRITUAL_ELEMENT_REGISTRY_KEY =
            SPIRITUAL_ELEMENTS;
    public static final ResourceKey<Registry<TechniqueDefinition>> TECHNIQUE_REGISTRY_KEY = TECHNIQUES;
    public static final ResourceKey<Registry<SchoolDefinition>> SCHOOL_REGISTRY_KEY = SCHOOLS;
    public static final ResourceKey<Registry<HeritageDefinition>> HERITAGE_REGISTRY_KEY = HERITAGES;

    public static final ResourceLocation MORTAL_REALM_ID = id("mortal");
    public static final ResourceLocation QI_REFINING_REALM_ID = id("qi_refining");
    public static final ResourceLocation FOUNDATION_ESTABLISHMENT_REALM_ID = id("foundation_establishment");
    public static final ResourceLocation GOLDEN_CORE_REALM_ID = id("golden_core");
    public static final ResourceLocation NASCENT_SOUL_REALM_ID = id("nascent_soul");
    public static final ResourceLocation SPIRIT_TRANSFORMATION_REALM_ID = id("spirit_transformation");

    public static final ResourceLocation MORTAL_UNAWAKENED_STAGE_ID = id("mortal_unawakened");
    public static final ResourceLocation MORTAL_QI_SENSED_STAGE_ID = id("mortal_qi_sensed");
    public static final ResourceLocation QI_REFINING_1_STAGE_ID = id("qi_refining_1");
    public static final ResourceLocation QI_REFINING_2_STAGE_ID = id("qi_refining_2");
    public static final ResourceLocation QI_REFINING_3_STAGE_ID = id("qi_refining_3");
    public static final ResourceLocation QI_REFINING_4_STAGE_ID = id("qi_refining_4");
    public static final ResourceLocation QI_REFINING_5_STAGE_ID = id("qi_refining_5");
    public static final ResourceLocation QI_REFINING_6_STAGE_ID = id("qi_refining_6");
    public static final ResourceLocation QI_REFINING_7_STAGE_ID = id("qi_refining_7");
    public static final ResourceLocation QI_REFINING_8_STAGE_ID = id("qi_refining_8");
    public static final ResourceLocation QI_REFINING_9_STAGE_ID = id("qi_refining_9");
    public static final ResourceLocation FOUNDATION_EARLY_STAGE_ID = id("foundation_early");
    public static final ResourceLocation FOUNDATION_MIDDLE_STAGE_ID = id("foundation_middle");
    public static final ResourceLocation FOUNDATION_LATE_STAGE_ID = id("foundation_late");
    public static final ResourceLocation GOLDEN_EARLY_STAGE_ID = id("golden_early");
    public static final ResourceLocation GOLDEN_MIDDLE_STAGE_ID = id("golden_middle");
    public static final ResourceLocation GOLDEN_LATE_STAGE_ID = id("golden_late");

    public static final ResourceLocation METAL_ELEMENT_ID = id("metal");
    public static final ResourceLocation WOOD_ELEMENT_ID = id("wood");
    public static final ResourceLocation WATER_ELEMENT_ID = id("water");
    public static final ResourceLocation FIRE_ELEMENT_ID = id("fire");
    public static final ResourceLocation EARTH_ELEMENT_ID = id("earth");

    public static final ResourceLocation BASIC_BREATHING_TECHNIQUE_ID = id("basic_breathing");

    public static final List<ResourceLocation> QI_REFINING_STAGE_IDS = List.of(
            QI_REFINING_1_STAGE_ID,
            QI_REFINING_2_STAGE_ID,
            QI_REFINING_3_STAGE_ID,
            QI_REFINING_4_STAGE_ID,
            QI_REFINING_5_STAGE_ID,
            QI_REFINING_6_STAGE_ID,
            QI_REFINING_7_STAGE_ID,
            QI_REFINING_8_STAGE_ID,
            QI_REFINING_9_STAGE_ID);

    public static final Set<ResourceLocation> REQUIRED_REALM_IDS = orderedSet(List.of(
            MORTAL_REALM_ID,
            QI_REFINING_REALM_ID,
            FOUNDATION_ESTABLISHMENT_REALM_ID,
            GOLDEN_CORE_REALM_ID,
            NASCENT_SOUL_REALM_ID,
            SPIRIT_TRANSFORMATION_REALM_ID));
    public static final Set<ResourceLocation> REQUIRED_ELEMENT_IDS = orderedSet(List.of(
            METAL_ELEMENT_ID,
            WOOD_ELEMENT_ID,
            WATER_ELEMENT_ID,
            FIRE_ELEMENT_ID,
            EARTH_ELEMENT_ID));
    public static final Set<ResourceLocation> REQUIRED_TECHNIQUE_IDS =
            orderedSet(List.of(BASIC_BREATHING_TECHNIQUE_ID));
    public static final Map<ResourceLocation, ResourceLocation> REQUIRED_STAGE_OWNERS =
            requiredStageOwners();

    private ModCultivationRegistries() {
    }

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener(ModCultivationRegistries::registerDatapackRegistries);
    }

    private static void registerDatapackRegistries(DataPackRegistryEvent.NewRegistry event) {
        event.dataPackRegistry(REALMS, RealmDefinition.CODEC, RealmDefinition.CODEC);
        event.dataPackRegistry(
                SPIRITUAL_ELEMENTS,
                SpiritualElementDefinition.CODEC,
                SpiritualElementDefinition.CODEC);
        event.dataPackRegistry(TECHNIQUES, TechniqueDefinition.CODEC, TechniqueDefinition.CODEC);
        event.dataPackRegistry(SCHOOLS, SchoolDefinition.CODEC, SchoolDefinition.CODEC);
        event.dataPackRegistry(HERITAGES, HeritageDefinition.CODEC, HeritageDefinition.CODEC);
        event.dataPackRegistry(INNATE_FATES, com.example.yuanxian.cultivation.fate.FateDefinition.CODEC, com.example.yuanxian.cultivation.fate.FateDefinition.CODEC);
    }

    /** The technique {@code id} in the current registries, if registered. */
    public static Optional<TechniqueDefinition> technique(RegistryAccess registryAccess, ResourceLocation id) {
        return lookup(registryAccess, TECHNIQUES, id);
    }

    /** The school {@code id} in the current registries, if registered. */
    public static Optional<SchoolDefinition> school(RegistryAccess registryAccess, ResourceLocation id) {
        return lookup(registryAccess, SCHOOLS, id);
    }

    /** The heritage {@code id} in the current registries, if registered. */
    public static Optional<HeritageDefinition> heritage(RegistryAccess registryAccess, ResourceLocation id) {
        return lookup(registryAccess, HERITAGES, id);
    }

    /** Every heritage whose chain contains {@code techniqueId}, ordered by heritage id. */
    public static List<Map.Entry<ResourceLocation, HeritageDefinition>> heritagesContaining(
            RegistryAccess registryAccess, ResourceLocation techniqueId) {
        Objects.requireNonNull(registryAccess, "registryAccess");
        if (techniqueId == null) {
            return List.of();
        }
        return registryAccess.registry(HERITAGES)
                .map(registry -> sortedIds(registry).stream()
                        .filter(id -> registry.get(id).contains(techniqueId))
                        .<Map.Entry<ResourceLocation, HeritageDefinition>>map(id -> Map.entry(id, registry.get(id)))
                        .toList())
                .orElse(List.of());
    }

    private static <T> Optional<T> lookup(
            RegistryAccess registryAccess, ResourceKey<Registry<T>> key, ResourceLocation id) {
        Objects.requireNonNull(registryAccess, "registryAccess");
        if (id == null) {
            return Optional.empty();
        }
        return registryAccess.registry(key).flatMap(registry -> registry.getOptional(id));
    }

    public static RegistrySummary validateRequiredEntries(RegistryAccess registryAccess) {
        Objects.requireNonNull(registryAccess, "registryAccess");
        Registry<RealmDefinition> realms = registryAccess.registryOrThrow(REALMS);
        Registry<SpiritualElementDefinition> elements = registryAccess.registryOrThrow(SPIRITUAL_ELEMENTS);
        Registry<TechniqueDefinition> techniques = registryAccess.registryOrThrow(TECHNIQUES);
        Registry<SchoolDefinition> schools = registryAccess.registryOrThrow(SCHOOLS);
        Registry<HeritageDefinition> heritages = registryAccess.registryOrThrow(HERITAGES);
        List<String> errors = new ArrayList<>();

        requireIds("realm", realms, REQUIRED_REALM_IDS, errors);
        requireIds("spiritual element", elements, REQUIRED_ELEMENT_IDS, errors);
        requireIds("technique", techniques, REQUIRED_TECHNIQUE_IDS, errors);
        validateRealmDefinitions(realms, errors);
        validateTechniqueDefinitions(realms, elements, techniques, errors);
        validateSchoolsAndHeritages(elements, techniques, schools, heritages, errors);

        for (Map.Entry<ResourceLocation, ResourceLocation> entry : REQUIRED_STAGE_OWNERS.entrySet()) {
            RealmDefinition realm = realms.get(entry.getValue());
            if (realm != null && !realm.hasStage(entry.getKey())) {
                errors.add("required stage " + entry.getKey() + " is not owned by realm " + entry.getValue());
            }
        }

        validateNextRealm(realms, MORTAL_REALM_ID, QI_REFINING_REALM_ID, errors);
        validateNextRealm(realms, QI_REFINING_REALM_ID, FOUNDATION_ESTABLISHMENT_REALM_ID, errors);
        validateNextRealm(realms, FOUNDATION_ESTABLISHMENT_REALM_ID, GOLDEN_CORE_REALM_ID, errors);
        validateNextRealm(realms, GOLDEN_CORE_REALM_ID, NASCENT_SOUL_REALM_ID, errors);
        validateNextRealm(realms, NASCENT_SOUL_REALM_ID, SPIRIT_TRANSFORMATION_REALM_ID, errors);

        if (!errors.isEmpty()) {
            errors.sort(String::compareTo);
            throw new IllegalStateException("Invalid cultivation registry definitions: " + String.join("; ", errors));
        }
        return summary(registryAccess);
    }

    public static RegistrySummary summary(RegistryAccess registryAccess) {
        Objects.requireNonNull(registryAccess, "registryAccess");
        Registry<RealmDefinition> realms = registryAccess.registryOrThrow(REALMS);
        Registry<SpiritualElementDefinition> elements = registryAccess.registryOrThrow(SPIRITUAL_ELEMENTS);
        Registry<TechniqueDefinition> techniques = registryAccess.registryOrThrow(TECHNIQUES);
        int schoolCount = registryAccess.registry(SCHOOLS).map(Registry::size).orElse(0);
        int heritageCount = registryAccess.registry(HERITAGES).map(Registry::size).orElse(0);
        int stageCount = realms.stream().mapToInt(realm -> realm.stages().size()).sum();
        return new RegistrySummary(
                realms.size(), stageCount, elements.size(), techniques.size(), schoolCount, heritageCount);
    }

    public static String summaryText(RegistryAccess registryAccess) {
        return summary(registryAccess).toString();
    }

    private static void validateRealmDefinitions(
            Registry<RealmDefinition> realms,
            List<String> errors) {
        Map<ResourceLocation, ResourceLocation> stageOwners = new HashMap<>();
        for (ResourceLocation realmId : sortedIds(realms)) {
            RealmDefinition realm = realms.get(realmId);
            for (RealmStageDefinition stage : realm.stages()) {
                ResourceLocation previousOwner = stageOwners.putIfAbsent(stage.id(), realmId);
                if (previousOwner != null) {
                    errors.add("stage " + stage.id() + " is owned by both " + previousOwner + " and " + realmId);
                }
                if (stage.cultivationCap().isPresent() && stage.spiritStoneCost().isEmpty()) {
                    errors.add("stage " + stage.id() + " has cultivation_cap without spirit_stone_cost");
                }
                stage.advancement().ifPresent(advancement -> {
                    advancement.breakthroughPill().ifPresent(pill -> {
                        if (!realmId.equals(advancement.targetRealm())) {
                            errors.add("stage " + stage.id() + " requires a stage pill across realms");
                        }
                        if (!(BuiltInRegistries.ITEM.get(pill) instanceof StageBreakthroughPillItem)
                                || AlchemyRules.get().recipes().stream().noneMatch(recipe ->
                                        recipe.stageBreakthrough() && recipe.output().equals(pill.toString()))) {
                            errors.add("stage " + stage.id() + " references an unknown stage pill " + pill);
                        }
                    });
                    if (stage.cultivationCap().isEmpty()) {
                        errors.add("stage " + stage.id() + " has advancement without cultivation_cap");
                    }
                    if (realmId.equals(advancement.targetRealm())
                            && stage.id().equals(advancement.targetStage())) {
                        errors.add("stage " + stage.id() + " advancement targets itself");
                    }
                    RealmDefinition targetRealm = realms.get(advancement.targetRealm());
                    if (targetRealm == null) {
                        errors.add("stage " + stage.id() + " references missing advancement target realm "
                                + advancement.targetRealm());
                    } else if (!targetRealm.containsStage(advancement.targetStage())) {
                        errors.add("stage " + stage.id() + " advancement target stage "
                                + advancement.targetStage() + " does not belong to realm "
                                + advancement.targetRealm());
                    }
                });
            }
            realm.nextRealm().ifPresent(nextRealm -> {
                if (!realms.containsKey(nextRealm)) {
                    errors.add("realm " + realmId + " references missing next_realm " + nextRealm);
                }
            });
        }
    }

    private static void validateTechniqueDefinitions(
            Registry<RealmDefinition> realms,
            Registry<SpiritualElementDefinition> elements,
            Registry<TechniqueDefinition> techniques,
            List<String> errors) {
        for (ResourceLocation techniqueId : sortedIds(techniques)) {
            TechniqueDefinition technique = techniques.get(techniqueId);
            for (ResourceLocation elementId : technique.elements()) {
                if (!elements.containsKey(elementId)) {
                    errors.add("technique " + techniqueId + " references missing element " + elementId);
                }
            }
            for (ResourceLocation elementId : technique.requirements().minimumElementAptitude().keySet()) {
                if (!elements.containsKey(elementId)) {
                    errors.add("technique " + techniqueId
                            + " references missing minimum-affinity element " + elementId);
                }
            }

            TechniqueRequirements requirements = technique.requirements();
            requirements.minimumRealm().ifPresent(minimumRealm -> {
                var realm = realms.get(minimumRealm);
                if (realm == null) {
                    errors.add("technique " + techniqueId + " references missing minimum_realm " + minimumRealm);
                } else {
                    requirements.minimumStage().filter(stage -> !realm.containsStage(stage)).ifPresent(stage ->
                            errors.add("technique " + techniqueId + " references missing minimum_stage " + stage
                                    + " in " + minimumRealm));
                }
            });
        }
    }

    private static void validateSchoolsAndHeritages(
            Registry<SpiritualElementDefinition> elements,
            Registry<TechniqueDefinition> techniques,
            Registry<SchoolDefinition> schools,
            Registry<HeritageDefinition> heritages,
            List<String> errors) {
        for (ResourceLocation schoolId : sortedIds(schools)) {
            for (ResourceLocation elementId : schools.get(schoolId).elementLean()) {
                if (!elements.containsKey(elementId)) {
                    errors.add("school " + schoolId + " references missing element_lean element " + elementId);
                }
            }
        }
        for (ResourceLocation techniqueId : sortedIds(techniques)) {
            TechniqueDefinition technique = techniques.get(techniqueId);
            technique.school().ifPresent(schoolId -> {
                if (!schools.containsKey(schoolId)) {
                    errors.add("technique " + techniqueId + " references missing school " + schoolId);
                }
            });
            technique.previous().ifPresent(previous -> {
                if (previous.equals(techniqueId)) {
                    errors.add("technique " + techniqueId + " names itself as lineage.previous");
                } else if (!techniques.containsKey(previous)) {
                    errors.add("technique " + techniqueId + " references missing lineage.previous " + previous);
                }
            });
        }
        for (ResourceLocation heritageId : sortedIds(heritages)) {
            HeritageDefinition heritage = heritages.get(heritageId);
            heritage.school().ifPresent(schoolId -> {
                if (!schools.containsKey(schoolId)) {
                    errors.add("heritage " + heritageId + " references missing school " + schoolId);
                }
            });
            for (ResourceLocation techniqueId : heritage.techniques()) {
                if (!techniques.containsKey(techniqueId)) {
                    errors.add("heritage " + heritageId + " references missing technique " + techniqueId);
                }
            }
        }
    }

    private static <T> void requireIds(
            String definitionType,
            Registry<T> registry,
            Set<ResourceLocation> requiredIds,
            List<String> errors) {
        for (ResourceLocation id : requiredIds) {
            if (!registry.containsKey(id)) {
                errors.add("missing required " + definitionType + " " + id);
            }
        }
    }

    private static void validateNextRealm(
            Registry<RealmDefinition> realms,
            ResourceLocation realmId,
            ResourceLocation expectedNextRealm,
            List<String> errors) {
        RealmDefinition realm = realms.get(realmId);
        if (realm != null && !realm.nextRealm().equals(Optional.of(expectedNextRealm))) {
            errors.add("realm " + realmId + " must link next_realm " + expectedNextRealm);
        }
    }

    private static List<ResourceLocation> sortedIds(Registry<?> registry) {
        return registry.keySet().stream()
                .sorted(Comparator.comparing(ResourceLocation::toString))
                .toList();
    }

    private static Map<ResourceLocation, ResourceLocation> requiredStageOwners() {
        LinkedHashMap<ResourceLocation, ResourceLocation> result = new LinkedHashMap<>();
        result.put(MORTAL_UNAWAKENED_STAGE_ID, MORTAL_REALM_ID);
        result.put(MORTAL_QI_SENSED_STAGE_ID, MORTAL_REALM_ID);
        for (ResourceLocation stageId : QI_REFINING_STAGE_IDS) {
            result.put(stageId, QI_REFINING_REALM_ID);
        }
        result.put(FOUNDATION_EARLY_STAGE_ID, FOUNDATION_ESTABLISHMENT_REALM_ID);
        result.put(FOUNDATION_MIDDLE_STAGE_ID, FOUNDATION_ESTABLISHMENT_REALM_ID);
        result.put(FOUNDATION_LATE_STAGE_ID, FOUNDATION_ESTABLISHMENT_REALM_ID);
        result.put(GOLDEN_EARLY_STAGE_ID, GOLDEN_CORE_REALM_ID);
        result.put(GOLDEN_MIDDLE_STAGE_ID, GOLDEN_CORE_REALM_ID);
        result.put(GOLDEN_LATE_STAGE_ID, GOLDEN_CORE_REALM_ID);
        for (String stage : List.of("early", "middle", "late")) {
            result.put(id("nascent_" + stage), NASCENT_SOUL_REALM_ID);
            result.put(id("spirit_" + stage), SPIRIT_TRANSFORMATION_REALM_ID);
        }
        return Collections.unmodifiableMap(result);
    }

    private static Set<ResourceLocation> orderedSet(List<ResourceLocation> values) {
        return Collections.unmodifiableSet(new LinkedHashSet<>(values));
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, path);
    }

    private static <T> ResourceKey<Registry<T>> registryKey(String path) {
        return ResourceKey.createRegistryKey(id(path));
    }

    public record RegistrySummary(
            int realmCount,
            int stageCount,
            int elementCount,
            int techniqueCount,
            int schoolCount,
            int heritageCount) {
        @Override
        public String toString() {
            return "realms=" + realmCount + ", stages=" + stageCount
                    + ", elements=" + elementCount + ", techniques=" + techniqueCount
                    + ", schools=" + schoolCount + ", heritages=" + heritageCount;
        }
    }
}
