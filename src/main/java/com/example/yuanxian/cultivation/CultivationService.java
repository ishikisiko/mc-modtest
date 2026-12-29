package com.example.yuanxian.cultivation;

import com.example.yuanxian.aptitude.AptitudeLearning;
import com.example.yuanxian.cultivation.fate.FatePointGrant;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import com.example.yuanxian.cultivation.crafting.CraftingAptitudes;
import com.example.yuanxian.cultivation.crafting.CraftingGenerator;
import com.example.yuanxian.cultivation.crafting.CraftingRules;

import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.HeartMethod.Slot;
import com.example.yuanxian.cultivation.data.RealmDefinition;
import com.example.yuanxian.cultivation.data.SpiritualElementDefinition;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.fate.FateService;
import com.example.yuanxian.cultivation.fate.SacredHeart;
import com.example.yuanxian.cultivation.network.CultivationSnapshotPayload;
import com.example.yuanxian.cultivation.qi.SpiritualPower;
import com.example.yuanxian.cultivation.qi.SpiritualPowerRuntime;
import com.example.yuanxian.cultivation.technique.CoreTechniqueSwitch;
import com.example.yuanxian.cultivation.technique.HeartTechniques;
import com.example.yuanxian.cultivation.time.CultivationTimeMath;
import com.example.yuanxian.cultivation.time.CultivationTimeRuntime;
import com.example.yuanxian.sim.runtime.WorldSimRuntime;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.UnaryOperator;

public final class CultivationService {
    private static final Logger LOGGER = LoggerFactory.getLogger(CultivationService.class);

    private CultivationService() {
    }

    public static void replaceFates(net.minecraft.world.entity.LivingEntity actor,
            com.example.yuanxian.cultivation.fate.FateState replacement, boolean synchronize) {
        if (actor instanceof ServerPlayer player) replaceFates(player,replacement,synchronize);
        else if (actor instanceof com.example.yuanxian.entity.npc.NpcEntity npc)
            com.example.yuanxian.entity.npc.NpcFateRuntime.replace(npc,replacement);
        else throw new IllegalArgumentException("该实体没有天赋状态");
    }

    /** The sole writer of the independent immutable innate-fate attachment. */
    public static void replaceFates(ServerPlayer player, com.example.yuanxian.cultivation.fate.FateState replacement, boolean synchronize) {
        Objects.requireNonNull(replacement, "replacement");
        var previous = com.example.yuanxian.cultivation.fate.FateService.state(player);
        if (previous.confirmed() && !replacement.confirmed() && getProfile(player).spiritualRoot().isPresent()) {
            var current = getProfile(player);
            var reset = FatePointGrant.settle(current.spiritualRoot().orElseThrow(), aptitudes(player), java.util.List.of());
            replaceAptitudes(player, reset.state(), false);
            player.setData(CultivationAttachments.PROFILE.get(), current.withSpiritualRoot(reset.root()));
        }
        player.setData(CultivationAttachments.FATES.get(), replacement);
        if (!replacement.confirmed() || !previous.selected().equals(replacement.selected()))
            player.setData(CultivationAttachments.SCHOOL_INSIGHT.get(), com.example.yuanxian.cultivation.fate.SchoolInsightState.EMPTY);
        if (previous.confirmed() != replacement.confirmed() || !previous.selected().equals(replacement.selected())) {
            clampSpiritualPower(player);
            com.example.yuanxian.cultivation.fate.MartialRuntime.sync(player);
        }
        if (synchronize) {
            com.example.yuanxian.cultivation.fate.FateRuntime.refresh(player);
            syncToClient(player);
            if (previous.confirmed() != replacement.confirmed() || !previous.selected().equals(replacement.selected()))
                CultivationTimeRuntime.notifyStatus(player);
        }
    }

    /** 先复核天命、流派和伴生心法，再提交并同步确认结果。 */
    public static void confirmFates(ServerPlayer player, com.example.yuanxian.cultivation.fate.FateState replacement,
            com.example.yuanxian.cultivation.fate.SchoolInsightState school, int openingWeapon) {
        if (FateService.state(player).confirmed() || !replacement.confirmed())
            throw new IllegalArgumentException("confirmed");
        var definitions = FateService.definitions(player.registryAccess());
        com.example.yuanxian.cultivation.fate.SchoolInsight.confirm(replacement.selected(),
                definitions,school.school(),
                com.example.yuanxian.cultivation.fate.SchoolInsightRuntime.schools(player.registryAccess()).keySet());
        var current = getProfile(player);
        var inherited = SacredHeart.inherit(player.registryAccess(), current, replacement);
        var selected = replacement.selected().stream().map(definitions::get)
                .filter(def -> def != null && def.active(current.spiritualRoot())).toList();
        var originalRoot = current.spiritualRoot().orElseThrow();
        initializeAptitudes(player);
        var grant = FatePointGrant.settle(originalRoot, aptitudes(player), selected);
        if (grant.root() != originalRoot) inherited = inherited.withSpiritualRoot(grant.root());
        replaceAptitudes(player, grant.state(), false);
        if (inherited != current) player.setData(CultivationAttachments.PROFILE.get(), inherited);
        replaceFates(player,replacement,false);
        player.setData(CultivationAttachments.SCHOOL_INSIGHT.get(),school);
        if (openingWeapon >= 0)
            replaceFateExtras(player, com.example.yuanxian.cultivation.fate.FateExtras.of(player).choose(openingWeapon));
        com.example.yuanxian.cultivation.fate.FateRuntime.refresh(player);
        syncToClient(player); CultivationTimeRuntime.notifyStatus(player);
        com.example.yuanxian.journey.JourneyTriggers.cultivation(player);
    }

    public static void replaceFateExtras(ServerPlayer player, com.example.yuanxian.cultivation.fate.FateExtras replacement) {
        player.setData(CultivationAttachments.FATE_EXTRAS.get(), Objects.requireNonNull(replacement));
    }

    /** 长生累计状态的唯一写入口；进度持久化，只有入账时同步面板。 */
    public static void replaceEverlasting(ServerPlayer player,
            com.example.yuanxian.cultivation.fate.EverlastingState replacement, boolean synchronize) {
        Objects.requireNonNull(replacement, "replacement");
        player.setData(CultivationAttachments.EVERLASTING.get(), replacement);
        if (synchronize) {
            float health = player.getHealth();
            com.example.yuanxian.cultivation.fate.EverlastingRuntime.refresh(player);
            player.setHealth(Math.min(health, player.getMaxHealth()));
            syncToClient(player);
        }
    }

    public static CraftingAptitudes craftingAptitudes(ServerPlayer player) {
        return Objects.requireNonNull(player, "player").getData(CultivationAttachments.CRAFTING.get());
    }

    /** Sole installer; already-generated scores survive all profile/root lifecycle changes. */
    public static void initializeCraftingAptitudes(ServerPlayer player) {
        CraftingAptitudes current = craftingAptitudes(player);
        if (current.talismanInitialized() || getProfile(player).spiritualRoot().isEmpty()) return;
        CraftingAptitudes replacement = CraftingGenerator.ensure(current, true,
                player.getServer().overworld().getSeed(), player.getUUID(), CraftingRules.get(),
                com.example.yuanxian.cultivation.crafting.CraftingTalents.selection(player));
        player.setData(CultivationAttachments.CRAFTING.get(), replacement);
    }

    public static Result setCraftingAptitude(ServerPlayer player, CraftingAptitudes.Profession profession, int score) {
        initializeCraftingAptitudes(player);
        CraftingAptitudes current = craftingAptitudes(player);
        if (!current.initialized() || getProfile(player).spiritualRoot().isEmpty())
            return Result.failure("Target must have initialized awakened crafting aptitudes", getProfile(player));
        try {
            CraftingAptitudes replacement = current.withScore(profession, score);
            player.setData(CultivationAttachments.CRAFTING.get(), replacement);
            syncToClient(player);
            return Result.success("Updated crafting aptitude", getProfile(player));
        } catch (IllegalArgumentException | NullPointerException exception) {
            return Result.failure(message(exception), getProfile(player));
        }
    }

    public static com.example.yuanxian.aptitude.AptitudeState aptitudes(ServerPlayer player) {
        return player.getData(CultivationAttachments.APTITUDES.get());
    }
    public static void initializeAptitudes(ServerPlayer player) {
        var current = aptitudes(player);
        if (current.initialized() || !getProfile(player).awakened()) return;
        replaceAptitudes(player, new com.example.yuanxian.aptitude.AptitudeState(true,
                com.example.yuanxian.aptitude.AptitudeValues.generate(player.getServer().overworld().getSeed(), player.getUUID(), 0, false),
                java.util.Map.of(), java.util.Map.of(), java.util.Optional.empty()), false);
    }
    public static void replaceAptitudes(ServerPlayer player, com.example.yuanxian.aptitude.AptitudeState value, boolean synchronize) {
        Objects.requireNonNull(value, "aptitudes");
        player.setData(CultivationAttachments.APTITUDES.get(), value);
        if (synchronize) syncToClient(player);
    }

    public static CultivationProfile getProfile(ServerPlayer player) {
        Objects.requireNonNull(player, "player");
        return player.getData(CultivationAttachments.PROFILE.get());
    }

    static void prepareLoginProfile(ServerPlayer player) {
        CultivationProfile current = getProfile(player);
        if (!current.awakened()) return;
        CultivationProfile remembered = CultivationRecovery.remember(player.registryAccess(), current);
        try {
            remembered = SacredHeart.inherit(player.registryAccess(), remembered, FateService.state(player));
        } catch (IllegalArgumentException e) {
            LOGGER.warn("无法为玩家 {} 补授《厚土镇岳经》：{}", player.getUUID(), e.getMessage());
        }
        if (!remembered.equals(current)) player.setData(CultivationAttachments.PROFILE.get(), remembered);
    }

    static void settleDeath(ServerPlayer player) {
        CultivationProfile current = getProfile(player);
        CultivationProfile replacement = CultivationRecovery.death(player.registryAccess(), current);
        if (replacement.equals(current)) return;
        long cap = spiritualPowerCap(player, replacement);
        player.setData(CultivationAttachments.PROFILE.get(),
                replacement.withCurrentSpiritualPower(SpiritualPower.clamp(replacement.currentSpiritualPower(), cap)));
    }

    public static Result replaceProfile(ServerPlayer player, CultivationProfile replacement) {
        Objects.requireNonNull(player, "player");
        CultivationProfile oldProfile = getProfile(player);
        if (replacement == null) {
            return Result.failure("Replacement cultivation profile must not be null", oldProfile);
        }
        Optional<String> referenceError = validateChangedReferences(
                player.registryAccess(), oldProfile, replacement);
        if (referenceError.isPresent()) {
            return Result.failure(referenceError.get(), oldProfile);
        }
        return commit(player, replacement, "replaced cultivation profile");
    }

    public static Result updateProfile(ServerPlayer player, UnaryOperator<CultivationProfile> update) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(update, "update");
        CultivationProfile oldProfile = getProfile(player);
        try {
            CultivationProfile replacement = Objects.requireNonNull(
                    update.apply(oldProfile), "Cultivation profile update returned null");
            Optional<String> referenceError = validateChangedReferences(
                    player.registryAccess(), oldProfile, replacement);
            if (referenceError.isPresent()) {
                return Result.failure(referenceError.get(), oldProfile);
            }
            return commit(player, replacement, "updated cultivation profile");
        } catch (IllegalArgumentException | NullPointerException exception) {
            return Result.failure(message(exception), oldProfile);
        }
    }

    public static Result resetProfile(ServerPlayer player) {
        Objects.requireNonNull(player, "player");
        CultivationProfile oldProfile = getProfile(player);
        Optional<String> realmError = validateRealmAndStage(
                player.registryAccess(),
                CultivationProfile.DEFAULT_REALM_ID,
                CultivationProfile.DEFAULT_STAGE_ID);
        if (realmError.isPresent()) {
            return Result.failure("Cannot reset profile: " + realmError.get(), oldProfile);
        }
        return commit(player, CultivationProfile.defaultProfile(), "reset cultivation profile");
    }

    public static Result setRealmAndStage(
            ServerPlayer player,
            ResourceLocation realmId,
            ResourceLocation stageId) {
        Objects.requireNonNull(player, "player");
        CultivationProfile oldProfile = getProfile(player);
        if (realmId == null || stageId == null) {
            return Result.failure("Realm and stage ids must not be null", oldProfile);
        }
        Optional<String> error = validateRealmAndStage(player.registryAccess(), realmId, stageId);
        if (error.isPresent()) {
            return Result.failure(error.get(), oldProfile);
        }
        return constructAndCommit(
                player,
                oldProfile,
                profile -> {
                    var key = com.example.yuanxian.stats.StatsRules.bundled().playerKey(realmId.toString(),stageId.toString());
                    int order = com.example.yuanxian.stats.StatsRules.bundled().definition(key).order();
                    var next = profile.withRealmAndStage(realmId, stageId);
                    next = next.withFoundationQuality(order < 1 ? 0 : profile.foundationQuality() == 0 ? com.example.yuanxian.stats.CultivationStatsRules.bundled().defaultFoundation() : profile.foundationQuality());
                    return next.withGoldenCoreQuality(order < 2 ? 0 : profile.goldenCoreQuality() == 0 ? com.example.yuanxian.stats.CultivationStatsRules.bundled().defaultGolden() : profile.goldenCoreQuality());
                },
                "set realm=" + realmId + " stage=" + stageId);
    }

    public static Result setProgress(ServerPlayer player, long amount) {
        return updateScalar(
                player,
                profile -> profile.withCultivationProgress(amount),
                "set cultivation progress=" + amount);
    }

    public static Result setStability(ServerPlayer player, int amount) {
        return updateScalar(
                player,
                profile -> profile.withStability(amount),
                "set stability=" + amount);
    }

    public static Result setSpiritualPower(ServerPlayer player, long amount) {
        long cap = spiritualPowerCap(player);
        if (amount < 0 || amount > cap) {
            return Result.failure("Spiritual power must be in 0.." + cap, getProfile(player));
        }
        return updateScalar(
                player,
                profile -> profile.withCurrentSpiritualPower(amount),
                "set current spiritual power=" + amount);
    }

    /** Effective capacity includes confirmed, eligible fate data; an increase never grants power. */
    public static long spiritualPowerCap(ServerPlayer player) {
        return spiritualPowerCap(player, getProfile(player));
    }

    private static long spiritualPowerCap(ServerPlayer player, CultivationProfile profile) {
        return SpiritualPower.equippedCap(player.registryAccess(), profile,
                com.example.yuanxian.cultivation.fate.FateService.state(player), player);
    }

    public static long spiritualPowerCap(RegistryAccess registries, CultivationProfile profile) {
        return SpiritualPower.cap(registries, profile);
    }

    public static long spiritualPowerCap(RegistryAccess registries, CultivationProfile profile,
            com.example.yuanxian.cultivation.fate.FateState fates) {
        return SpiritualPower.cap(registries, profile, fates);
    }

    /** Server-thread atomic check-and-commit: insufficient qi never changes the profile or timer. */
    public static boolean spendSpiritualPower(ServerPlayer player, long amount) {
        CultivationProfile oldProfile = getProfile(player);
        var remaining = SpiritualPower.spend(oldProfile.currentSpiritualPower(), spiritualPowerCap(player), amount);
        if (remaining.isEmpty()) return false;
        if (amount == 0) return true;
        Result result = commit(player, oldProfile.withCurrentSpiritualPower(remaining.getAsLong()),
                "spent spiritual power=" + amount);
        if (result.success()) SpiritualPowerRuntime.spent(player);
        return result.success();
    }

    public static Result recoverSpiritualPower(ServerPlayer player, long amount) {
        return updateScalar(player, profile -> profile.withCurrentSpiritualPower(SpiritualPower.recover(
                profile.currentSpiritualPower(), spiritualPowerCap(player, profile), amount)),
                "recovered spiritual power=" + amount);
    }

    /** Normalize legacy values without sending an unchanged snapshot every server tick. */
    public static void clampSpiritualPower(ServerPlayer player) {
        CultivationProfile profile = getProfile(player);
        long bounded = SpiritualPower.clamp(profile.currentSpiritualPower(), spiritualPowerCap(player));
        if (bounded != profile.currentSpiritualPower()) {
            commit(player, profile.withCurrentSpiritualPower(bounded), "clamped spiritual power to stage cap");
        }
    }

    public static Result addLifespanConsumedTicks(ServerPlayer player, long amount) {
        Objects.requireNonNull(player, "player");
        CultivationProfile oldProfile = getProfile(player);
        if (amount < 0) {
            return Result.failure(
                    "Lifespan increment must be non-negative, got " + amount, oldProfile);
        }
        return constructAndCommit(
                player,
                oldProfile,
                profile -> profile.withLifespanConsumedTicks(CultivationTimeMath.saturatingAdd(
                        profile.lifespanConsumedTicks(), amount)),
                "added lifespan consumed ticks=" + amount);
    }

    public static Result setSpiritualRoot(ServerPlayer player, SpiritualRoot root) {
        Objects.requireNonNull(player, "player");
        CultivationProfile oldProfile = getProfile(player);
        if (root == null) {
            return Result.failure("Spiritual root must not be null", oldProfile);
        }
        Optional<Registry<SpiritualElementDefinition>> registry =
                player.registryAccess().registry(ModCultivationRegistries.SPIRITUAL_ELEMENTS);
        if (registry.isEmpty()) {
            return Result.failure("Cultivation spiritual-element registry is unavailable", oldProfile);
        }
        for (ResourceLocation elementId : root.points().keySet()) {
            if (!registry.get().containsKey(elementId)) {
                return Result.failure("Unknown spiritual element: " + elementId, oldProfile);
            }
        }
        return constructAndCommit(
                player,
                oldProfile,
                profile -> profile.withSpiritualRoot(Optional.of(root)),
                "set spiritual root");
    }

    public static Result clearSpiritualRoot(ServerPlayer player) {
        return updateScalar(
                player,
                profile -> profile.withSpiritualRoot(Optional.empty()),
                "cleared spiritual root");
    }

    public static Result learnTechnique(ServerPlayer player, ResourceLocation techniqueId) {
        Objects.requireNonNull(player, "player");
        CultivationProfile oldProfile = getProfile(player);
        Optional<String> registryError = validateTechnique(player.registryAccess(), techniqueId);
        if (registryError.isPresent()) {
            return Result.failure(registryError.get(), oldProfile);
        }
        if (com.example.yuanxian.cultivation.fate.FateReworkRules.HEART_ID.equals(techniqueId)
                && !com.example.yuanxian.cultivation.fate.FateService.has(player, com.example.yuanxian.cultivation.fate.SacredHeart.FATE))
            return Result.failure("这门心法由厚土圣胎传承", oldProfile);
        if (oldProfile.learnedTechniques().containsKey(techniqueId)) {
            return Result.failure("Technique is already learned: " + techniqueId, oldProfile);
        }
        TechniqueDefinition definition = player.registryAccess()
                .registryOrThrow(ModCultivationRegistries.TECHNIQUES).get(techniqueId);
        var shortfall = AptitudeLearning.shortfall(player, definition);
        if (shortfall.isPresent())
            return Result.failure(shortfall.get().message().getString(), oldProfile);
        return constructAndCommit(
                player,
                oldProfile,
                profile -> profile.learnTechnique(techniqueId, definition),
                "learned technique " + techniqueId);
    }

    /**
     * Changes the running core technique (心法). This is the only entry point: the technique must be
     * learned and of category core; the current one again succeeds without a change; otherwise
     * {@code rules.json techniques.switch_progress_loss} of the cultivation progress is lost (散功)
     * unless both techniques lie on one heritage chain. Without world-sim data nothing is lost.
     */
    public static Result switchCoreTechnique(ServerPlayer player, ResourceLocation techniqueId) {
        Objects.requireNonNull(player, "player");
        CultivationProfile oldProfile = getProfile(player);
        if(com.example.yuanxian.cultivation.fate.PhoenixRuntime.active(player))
            return Result.failure("余烬凝聚期间不能切换主修功法",oldProfile);
        Optional<Registry<TechniqueDefinition>> registry =
                player.registryAccess().registry(ModCultivationRegistries.TECHNIQUES);
        if (registry.isEmpty()) {
            return Result.failure("Cultivation technique registry is unavailable", oldProfile);
        }
        Slot slot = HeartTechniques.slot(registry.get().get(techniqueId));
        if (slot != Slot.SPIRIT) {
            if (com.example.yuanxian.cultivation.fate.FateReworkRules.HEART_ID.equals(techniqueId)
                    && (com.example.yuanxian.cultivation.fate.SacredHeart.stage(oldProfile) == null
                    || !com.example.yuanxian.cultivation.fate.FateService.has(player, com.example.yuanxian.cultivation.fate.SacredHeart.FATE)))
                return Result.failure("厚土圣胎传承的心法须入炼气后装备", oldProfile);
            if (!oldProfile.learnedTechniques().containsKey(techniqueId)) {
                return Result.failure("尚未学会这门心法", oldProfile);
            }
            if (oldProfile.equippedHeart(slot).filter(techniqueId::equals).isPresent()) {
                return Result.success("这门心法已经装备", oldProfile);
            }
            if (com.example.yuanxian.combat.session.CombatSessionManager.hudBusy(player)
                    || com.example.yuanxian.cultivation.meditation.MeditationManager.active(player)) {
                return Result.failure("请结束当前招式或修炼，再更换心法", oldProfile);
            }
            return replaceProfile(player, oldProfile.withCombatHeart(slot, techniqueId));
        }
        int lossBasisPoints = WorldSimRuntime.data()
                .map(data -> CoreTechniqueSwitch.basisPoints(data.rules().techniques().switchProgressLoss()))
                .orElse(0);
        CoreTechniqueSwitch.Plan plan;
        try {
            plan = CoreTechniqueSwitch.plan(oldProfile, techniqueId, registry.get()::get, lossBasisPoints);
        } catch (IllegalArgumentException | NullPointerException exception) {
            return Result.failure(message(exception), oldProfile);
        }
        return switch (plan.status()) {
            case UNKNOWN_TECHNIQUE -> Result.failure("Unknown cultivation technique: " + techniqueId, oldProfile);
            case NOT_LEARNED -> Result.failure("Technique is not learned: " + techniqueId, oldProfile);
            case NOT_CORE -> Result.failure("Technique is not a core technique: " + techniqueId, oldProfile);
            case ALREADY_ACTIVE -> Result.success("core technique " + techniqueId + " is already running", oldProfile);
            case SWITCHED -> {
                Result result = replaceProfile(player, plan.replacement());
                yield result.success()
                        ? Result.success("running core technique " + techniqueId
                                + (plan.sameLineage()
                                        ? " (same heritage, no progress lost)"
                                        : ", progress lost " + plan.progressLost()),
                                result.profile())
                        : result;
            }
        };
    }

    public static Result forgetTechnique(ServerPlayer player, ResourceLocation techniqueId) {
        Objects.requireNonNull(player, "player");
        CultivationProfile oldProfile = getProfile(player);
        Optional<String> registryError = validateTechnique(player.registryAccess(), techniqueId);
        if (registryError.isPresent()) {
            return Result.failure(registryError.get(), oldProfile);
        }
        if (com.example.yuanxian.cultivation.fate.FateReworkRules.HEART_ID.equals(techniqueId))
            return Result.failure("伴生心法随厚土圣胎传承", oldProfile);
        if (!oldProfile.learnedTechniques().containsKey(techniqueId)) {
            return Result.failure("Technique is not learned: " + techniqueId, oldProfile);
        }
        return constructAndCommit(
                player,
                oldProfile,
                profile -> profile.forgetTechnique(techniqueId),
                "forgot technique " + techniqueId);
    }

    public static Result setTechniqueMastery(
            ServerPlayer player,
            ResourceLocation techniqueId,
            long masteryPoints) {
        Objects.requireNonNull(player, "player");
        CultivationProfile oldProfile = getProfile(player);
        Optional<String> registryError = validateTechnique(player.registryAccess(), techniqueId);
        if (registryError.isPresent()) {
            return Result.failure(registryError.get(), oldProfile);
        }
        if (!oldProfile.learnedTechniques().containsKey(techniqueId)) {
            return Result.failure("Technique is not learned: " + techniqueId, oldProfile);
        }
        if (masteryPoints < 0) {
            return Result.failure("Technique mastery must be non-negative, got " + masteryPoints, oldProfile);
        }
        return constructAndCommit(
                player,
                oldProfile,
                profile -> profile.withTechniqueMastery(techniqueId, masteryPoints),
                "set technique mastery " + techniqueId + "=" + masteryPoints);
    }

    public static void syncToClient(ServerPlayer player) {
        syncToClient(player, getProfile(player));
    }

    private static void syncToClient(ServerPlayer player, CultivationProfile profile) {
        initializeCraftingAptitudes(player);
        initializeAptitudes(player);
        CraftingAptitudes crafting = craftingAptitudes(player);
        CraftingRules rules = CraftingRules.get();
        PacketDistributor.sendToPlayer(player, new CultivationSnapshotPayload(profile,
                com.example.yuanxian.cultivation.fate.FateService.state(player),
                com.example.yuanxian.cultivation.fate.FateService.budget(), crafting,
                crafting.qualityCap(CraftingAptitudes.Profession.ALCHEMY, rules),
                crafting.qualityCap(CraftingAptitudes.Profession.FORGING, rules),
                crafting.qualityCap(CraftingAptitudes.Profession.TALISMAN, rules),
                com.example.yuanxian.cultivation.fate.EverlastingRuntime.state(player), aptitudes(player),
                com.example.yuanxian.cultivation.fate.SchoolInsightRuntime.state(player)));
    }

    private static Result updateScalar(
            ServerPlayer player,
            UnaryOperator<CultivationProfile> update,
            String successMessage) {
        Objects.requireNonNull(player, "player");
        CultivationProfile oldProfile = getProfile(player);
        return constructAndCommit(player, oldProfile, update, successMessage);
    }

    private static Result constructAndCommit(
            ServerPlayer player,
            CultivationProfile oldProfile,
            UnaryOperator<CultivationProfile> update,
            String successMessage) {
        try {
            CultivationProfile replacement = Objects.requireNonNull(
                    update.apply(oldProfile), "Cultivation profile update returned null");
            return commit(player, replacement, successMessage);
        } catch (IllegalArgumentException | NullPointerException exception) {
            return Result.failure(message(exception), oldProfile);
        }
    }

    private static Result commit(
            ServerPlayer player,
            CultivationProfile replacement,
            String successMessage) {
        CultivationProfile previous = getProfile(player);
        if (replacement.awakened() && (!previous.realmId().equals(replacement.realmId())
                || !previous.stageId().equals(replacement.stageId()))) {
            replacement = CultivationRecovery.remember(player.registryAccess(), replacement);
        }
        replacement = replacement.withCurrentSpiritualPower(SpiritualPower.clamp(
                replacement.currentSpiritualPower(), spiritualPowerCap(player, replacement)));
        if (!previous.realmId().equals(replacement.realmId()) || !previous.stageId().equals(replacement.stageId()))
            com.example.yuanxian.cultivation.tribulation.TribulationManager.stop(player, "境界已改变，管理终止");
        player.setData(CultivationAttachments.PROFILE.get(), replacement);
        if (!previous.equippedHeart(Slot.DEFENSE).equals(replacement.equippedHeart(Slot.DEFENSE))) {
            HeartTechniques.clearDefenseShield(player);
        }
        if (!previous.realmId().equals(replacement.realmId())
                || !previous.stageId().equals(replacement.stageId())
                || previous.foundationQuality() != replacement.foundationQuality()
                || previous.goldenCoreQuality() != replacement.goldenCoreQuality()
                || !previous.combatHearts().equals(replacement.combatHearts())
                || previous.memory().nascentQuality() != replacement.memory().nascentQuality()
                || previous.memory().spiritQuality() != replacement.memory().spiritQuality()) {
            StatsRuntime.refreshPlayer(player);
        }
        try {
            syncToClient(player, replacement);
        } catch (RuntimeException exception) {
            LOGGER.error(
                    "Cultivation profile committed for {}, but its client snapshot could not be sent",
                    player.getGameProfile().getName(),
                    exception);
        }
        if (!previous.realmId().equals(replacement.realmId())) {
            CultivationTimeRuntime.notifyStatus(player);
        }
        if (!previous.realmId().equals(replacement.realmId()) || !previous.stageId().equals(replacement.stageId())
                || !previous.learnedTechniques().keySet().equals(replacement.learnedTechniques().keySet())) {
            com.example.yuanxian.journey.JourneyTriggers.cultivation(player);
        }
        return Result.success(successMessage, replacement);
    }

    private static Optional<String> validateChangedReferences(
            RegistryAccess registryAccess,
            CultivationProfile oldProfile,
            CultivationProfile replacement) {
        if (!oldProfile.realmId().equals(replacement.realmId())
                || !oldProfile.stageId().equals(replacement.stageId())) {
            Optional<String> realmError = validateRealmAndStage(
                    registryAccess, replacement.realmId(), replacement.stageId());
            if (realmError.isPresent()) {
                return realmError;
            }
        }

        if (!oldProfile.spiritualRoot().equals(replacement.spiritualRoot())
                && replacement.spiritualRoot().isPresent()) {
            Optional<Registry<SpiritualElementDefinition>> elements =
                    registryAccess.registry(ModCultivationRegistries.SPIRITUAL_ELEMENTS);
            if (elements.isEmpty()) {
                return Optional.of("Cultivation spiritual-element registry is unavailable");
            }
            for (ResourceLocation elementId : replacement.spiritualRoot()
                    .orElseThrow().points().keySet()) {
                if (!elements.get().containsKey(elementId)) {
                    return Optional.of("Unknown spiritual element: " + elementId);
                }
            }
        }

        if (!oldProfile.activeCoreTechnique().equals(replacement.activeCoreTechnique())
                && replacement.activeCoreTechnique().isPresent()) {
            ResourceLocation activeId = replacement.activeCoreTechnique().get();
            Optional<String> techniqueError = validateTechnique(registryAccess, activeId);
            if (techniqueError.isPresent()) {
                return techniqueError;
            }
            TechniqueDefinition active = registryAccess
                    .registryOrThrow(ModCultivationRegistries.TECHNIQUES).get(activeId);
            if (active == null || !active.isCore()) {
                return Optional.of("Technique is not a core technique: " + activeId);
            }
        }

        for (Slot slot : java.util.List.of(Slot.ATTACK, Slot.DEFENSE)) {
            var equipped = replacement.equippedHeart(slot);
            if (equipped.isPresent() && !equipped.equals(oldProfile.equippedHeart(slot))) {
                var definition = ModCultivationRegistries.technique(registryAccess, equipped.get()).orElse(null);
                if (HeartTechniques.slot(definition) != slot) return Optional.of("心法与装备栏位不匹配");
            }
        }

        for (Map.Entry<ResourceLocation, TechniqueProgress> entry
                : replacement.learnedTechniques().entrySet()) {
            if (!Objects.equals(oldProfile.learnedTechniques().get(entry.getKey()), entry.getValue())) {
                Optional<String> techniqueError = validateTechnique(registryAccess, entry.getKey());
                if (techniqueError.isPresent()) {
                    return techniqueError;
                }
            }
        }
        return Optional.empty();
    }

    public static Optional<String> validateRealmAndStage(
            RegistryAccess registryAccess,
            ResourceLocation realmId,
            ResourceLocation stageId) {
        Optional<Registry<RealmDefinition>> registry =
                registryAccess.registry(ModCultivationRegistries.REALMS);
        if (registry.isEmpty()) {
            return Optional.of("Cultivation realm registry is unavailable");
        }
        RealmDefinition realm = registry.get().get(realmId);
        if (realm == null) {
            return Optional.of("Unknown cultivation realm: " + realmId);
        }
        if (!realm.containsStage(stageId)) {
            return Optional.of("Stage " + stageId + " does not belong to realm " + realmId);
        }
        return Optional.empty();
    }

    private static Optional<String> validateTechnique(
            RegistryAccess registryAccess,
            ResourceLocation techniqueId) {
        if (techniqueId == null) {
            return Optional.of("Technique id must not be null");
        }
        Optional<Registry<TechniqueDefinition>> registry =
                registryAccess.registry(ModCultivationRegistries.TECHNIQUES);
        if (registry.isEmpty()) {
            return Optional.of("Cultivation technique registry is unavailable");
        }
        if (!registry.get().containsKey(techniqueId)) {
            return Optional.of("Unknown cultivation technique: " + techniqueId);
        }
        return Optional.empty();
    }

    private static String message(RuntimeException exception) {
        return exception.getMessage() != null ? exception.getMessage() : exception.getClass().getSimpleName();
    }

    public record Result(boolean success, String message, CultivationProfile profile) {
        public Result {
            Objects.requireNonNull(message, "message");
            Objects.requireNonNull(profile, "profile");
        }

        private static Result success(String message, CultivationProfile profile) {
            return new Result(true, message, profile);
        }

        private static Result failure(String message, CultivationProfile profile) {
            return new Result(false, message, profile);
        }
    }
}
