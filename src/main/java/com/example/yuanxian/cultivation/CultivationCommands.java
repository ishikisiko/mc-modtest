package com.example.yuanxian.cultivation;

import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.RealmDefinition;
import com.example.yuanxian.cultivation.data.SpiritualElementDefinition;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.root.SpiritualRootAwakeningService;
import com.example.yuanxian.cultivation.qi.SpiritualPowerRuntime;
import com.example.yuanxian.cultivation.technique.TechniqueInheritanceService;
import com.example.yuanxian.item.TechniqueManualItem;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

public final class CultivationCommands {
    private CultivationCommands() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        return commandTree("cultivation");
    }

    public static LiteralArgumentBuilder<CommandSourceStack> pinyinCommand() {
        return commandTree("xiulian");
    }

    private static LiteralArgumentBuilder<CommandSourceStack> commandTree(String rootLiteral) {
        return Commands.literal(rootLiteral)
                .then(com.example.yuanxian.cultivation.fate.FateCommands.tree("fate"))
                .then(com.example.yuanxian.cultivation.fate.FateCommands.tree("mingge"))
                .then(com.example.yuanxian.cultivation.crafting.CraftingCommands.tree("crafting"))
                .then(com.example.yuanxian.cultivation.crafting.CraftingCommands.tree("jiyi"))
                .then(infoCommand("info"))
                .then(infoCommand("chakan"))
                .then(resetCommand("reset"))
                .then(resetCommand("chongzhi"))
                .then(realmCommand("setrealm"))
                .then(realmCommand("shezhijingjie"))
                .then(progressCommand("setprogress"))
                .then(progressCommand("shezhixiuwei"))
                .then(stabilityCommand("setstability"))
                .then(stabilityCommand("shezhiwendingdu"))
                .then(powerCommand("setpower"))
                .then(powerCommand("shezhilingli"))
                .then(bodyCommand("body"))
                .then(bodyCommand("cuiti"))
                .then(qiCommand("qi"))
                .then(qiCommand("lingli"))
                .then(setRootCommand("setroot"))
                .then(setRootCommand("shezhilinggen"))
                .then(clearRootCommand("clearroot"))
                .then(clearRootCommand("qingchulinggen"))
                .then(techniqueCommand("learn", CultivationCommands::learnTechnique))
                .then(techniqueCommand("xuexi", CultivationCommands::learnTechnique))
                .then(techniqueCommand("forget", CultivationCommands::forgetTechnique))
                .then(techniqueCommand("yiwang", CultivationCommands::forgetTechnique))
                .then(coreTechniqueCommand("core"))
                .then(coreTechniqueCommand("xinfa"))
                .then(manualCommand("manual"))
                .then(manualCommand("miji"))
                .then(masteryCommand("setmastery"))
                .then(masteryCommand("shezhishuliandu"))
                .then(awakenCommand("awaken"))
                .then(awakenCommand("juexing"))
                .then(initiateCommand("initiate"))
                .then(initiateCommand("rumen"));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> infoCommand(String literal) {
        return Commands.literal(literal)
                .executes(context -> info(
                        context.getSource(), context.getSource().getPlayerOrException()))
                .then(Commands.argument("target", EntityArgument.player())
                        .executes(context -> info(
                                context.getSource(), EntityArgument.getPlayer(context, "target"))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> resetCommand(String literal) {
        return Commands.literal(literal)
                .then(Commands.argument("target", EntityArgument.player())
                        .executes(context -> report(
                                context.getSource(),
                                EntityArgument.getPlayer(context, "target"),
                                CultivationService.resetProfile(
                                        EntityArgument.getPlayer(context, "target")))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> awakenCommand(String literal) {
        return Commands.literal(literal)
                .executes(context -> awaken(
                        context.getSource(), context.getSource().getPlayerOrException()))
                .then(Commands.argument("target", EntityArgument.player())
                        .executes(context -> awaken(
                                context.getSource(),
                                EntityArgument.getPlayer(context, "target"))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> initiateCommand(String literal) {
        return Commands.literal(literal)
                .executes(context -> initiate(
                        context.getSource(), context.getSource().getPlayerOrException()))
                .then(Commands.argument("target", EntityArgument.player())
                        .executes(context -> initiate(
                                context.getSource(),
                                EntityArgument.getPlayer(context, "target"))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> realmCommand(String literal) {
        return Commands.literal(literal)
                .then(Commands.argument("target", EntityArgument.player())
                        .then(Commands.argument("realm_id", ResourceLocationArgument.id())
                                .suggests(CultivationCommands::suggestRealms)
                                .then(Commands.argument("stage_id", ResourceLocationArgument.id())
                                        .suggests(CultivationCommands::suggestStages)
                                        .executes(context -> {
                                            ServerPlayer target = EntityArgument.getPlayer(context, "target");
                                            return report(
                                                    context.getSource(),
                                                    target,
                                                    CultivationService.setRealmAndStage(
                                                            target,
                                                            ResourceLocationArgument.getId(context, "realm_id"),
                                                            ResourceLocationArgument.getId(context, "stage_id")));
                                        }))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> progressCommand(String literal) {
        return Commands.literal(literal)
                .then(Commands.argument("target", EntityArgument.player())
                        .then(Commands.argument("amount", LongArgumentType.longArg(0))
                                .executes(context -> {
                                    ServerPlayer target = EntityArgument.getPlayer(context, "target");
                                    return report(
                                            context.getSource(),
                                            target,
                                            CultivationService.setProgress(
                                                    target, LongArgumentType.getLong(context, "amount")));
                                })));
    }

    /** 直接设定淬体层数，方便试高层的效果。 */
    private static LiteralArgumentBuilder<CommandSourceStack> bodyCommand(String literal) {
        var target = Commands.argument("target", EntityArgument.player());
        for (var part : com.example.yuanxian.tempering.BodyTempering.Part.values()) {
            target.then(Commands.literal(part.key())
                    .then(Commands.argument("layer", IntegerArgumentType.integer(0, com.example.yuanxian.tempering.TemperingRules.get().maximum()))
                            .executes(context -> {
                                ServerPlayer player = EntityArgument.getPlayer(context, "target");
                                var body = com.example.yuanxian.tempering.BodyTempering.of(player)
                                        .with(part, IntegerArgumentType.getInteger(context, "layer"));
                                com.example.yuanxian.tempering.BodyTempering.set(player, body);
                                context.getSource().sendSuccess(() -> Component.literal("皮 " + body.skin() + "　骨 " + body.bone()
                                        + "　筋 " + body.sinew() + "　脏 " + body.organ()), true);
                                return 1;
                            })));
        }
        return Commands.literal(literal).then(target);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> stabilityCommand(String literal) {
        return Commands.literal(literal)
                .then(Commands.argument("target", EntityArgument.player())
                        .then(Commands.argument("amount", IntegerArgumentType.integer(0))
                                .executes(context -> {
                                    ServerPlayer target = EntityArgument.getPlayer(context, "target");
                                    return report(
                                            context.getSource(),
                                            target,
                                            CultivationService.setStability(
                                                    target, IntegerArgumentType.getInteger(context, "amount")));
                                })));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> powerCommand(String literal) {
        return Commands.literal(literal)
                .then(Commands.argument("target", EntityArgument.player())
                        .then(Commands.argument("amount", LongArgumentType.longArg(0))
                                .executes(context -> {
                                    ServerPlayer target = EntityArgument.getPlayer(context, "target");
                                    return report(
                                            context.getSource(),
                                            target,
                                            CultivationService.setSpiritualPower(
                                                    target, LongArgumentType.getLong(context, "amount")));
                                })));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> qiCommand(String literal) {
        return Commands.literal(literal)
                .executes(context -> qiInfo(context.getSource(), context.getSource().getPlayerOrException()))
                .then(Commands.argument("target", EntityArgument.player())
                        .executes(context -> qiInfo(context.getSource(), EntityArgument.getPlayer(context, "target"))))
                .then(qiSetCommand("set"))
                .then(qiSetCommand("shezhi"))
                .then(qiFillCommand("fill"))
                .then(qiFillCommand("buman"));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> qiSetCommand(String literal) {
        return powerCommand(literal);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> qiFillCommand(String literal) {
        return Commands.literal(literal)
                .then(Commands.argument("target", EntityArgument.player())
                        .executes(context -> {
                            ServerPlayer player = EntityArgument.getPlayer(context, "target");
                            return report(context.getSource(), player, CultivationService.setSpiritualPower(
                                    player, CultivationService.spiritualPowerCap(player)));
                        }));
    }

    private static int qiInfo(CommandSourceStack source, ServerPlayer player) {
        CultivationProfile profile = CultivationService.getProfile(player);
        source.sendSuccess(() -> Component.literal("Spiritual power " + player.getGameProfile().getName()
                + ": current=" + profile.currentSpiritualPower()
                + ", cap=" + CultivationService.spiritualPowerCap(player)
                + ", recovery_ticks=" + SpiritualPowerRuntime.recoveryTicksRemaining(player)), false);
        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> setRootCommand(String literal) {
        return Commands.literal(literal)
                .then(Commands.argument("target", EntityArgument.player())
                        .then(Commands.argument("metal", IntegerArgumentType.integer(0))
                                .then(Commands.argument("wood", IntegerArgumentType.integer(0))
                                        .then(Commands.argument("water", IntegerArgumentType.integer(0))
                                                .then(Commands.argument("fire", IntegerArgumentType.integer(0))
                                                        .then(Commands.argument(
                                                                        "earth",
                                                                        IntegerArgumentType.integer(0))
                                                                .executes(CultivationCommands::setRoot)))))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> clearRootCommand(String literal) {
        return Commands.literal(literal)
                .then(Commands.argument("target", EntityArgument.player())
                        .executes(context -> {
                            ServerPlayer target = EntityArgument.getPlayer(context, "target");
                            return report(
                                    context.getSource(),
                                    target,
                                    CultivationService.clearSpiritualRoot(target));
                        }));
    }

    private static int setRoot(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        int metal = IntegerArgumentType.getInteger(context, "metal");
        int wood = IntegerArgumentType.getInteger(context, "wood");
        int water = IntegerArgumentType.getInteger(context, "water");
        int fire = IntegerArgumentType.getInteger(context, "fire");
        int earth = IntegerArgumentType.getInteger(context, "earth");
        Map<ResourceLocation, Integer> affinities = new LinkedHashMap<>();
        affinities.put(ModCultivationRegistries.METAL_ELEMENT_ID, metal);
        affinities.put(ModCultivationRegistries.WOOD_ELEMENT_ID, wood);
        affinities.put(ModCultivationRegistries.WATER_ELEMENT_ID, water);
        affinities.put(ModCultivationRegistries.FIRE_ELEMENT_ID, fire);
        affinities.put(ModCultivationRegistries.EARTH_ELEMENT_ID, earth);
        ServerPlayer target = EntityArgument.getPlayer(context, "target");
        return report(
                context.getSource(),
                target,
                CultivationService.setSpiritualRoot(target, new SpiritualRoot(affinities)));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> techniqueCommand(
            String literal,
            TechniqueMutation mutation) {
        return Commands.literal(literal)
                .then(Commands.argument("target", EntityArgument.player())
                        .then(Commands.argument("technique_id", ResourceLocationArgument.id())
                                .suggests(CultivationCommands::suggestTechniques)
                                .executes(context -> {
                                    ServerPlayer target = EntityArgument.getPlayer(context, "target");
                                    return report(
                                            context.getSource(),
                                            target,
                                            mutation.apply(
                                                    target,
                                                    ResourceLocationArgument.getId(
                                                            context, "technique_id")));
                                })));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> coreTechniqueCommand(String literal) {
        return Commands.literal(literal)
                .then(Commands.argument("target", EntityArgument.player())
                        .then(Commands.argument("technique_id", ResourceLocationArgument.id())
                                .suggests(CultivationCommands::suggestCoreTechniques)
                                .executes(context -> {
                                    ServerPlayer target = EntityArgument.getPlayer(context, "target");
                                    return report(
                                            context.getSource(),
                                            target,
                                            CultivationService.switchCoreTechnique(
                                                    target,
                                                    ResourceLocationArgument.getId(
                                                            context, "technique_id")));
                                })));
    }

    /** Gives the target a technique manual (秘籍) of the technique's category and grade. */
    private static LiteralArgumentBuilder<CommandSourceStack> manualCommand(String literal) {
        return Commands.literal(literal)
                .then(Commands.argument("target", EntityArgument.player())
                        .then(Commands.argument("technique_id", ResourceLocationArgument.id())
                                .suggests(CultivationCommands::suggestManualTechniques)
                                .executes(context -> giveManual(
                                        context.getSource(),
                                        EntityArgument.getPlayer(context, "target"),
                                        ResourceLocationArgument.getId(context, "technique_id")))));
    }

    private static int giveManual(CommandSourceStack source, ServerPlayer target, ResourceLocation techniqueId) {
        Optional<TechniqueDefinition> technique = ModCultivationRegistries.technique(source.registryAccess(), techniqueId);
        if (technique.isEmpty()) {
            source.sendFailure(Component.literal("Unknown technique " + techniqueId));
            return 0;
        }
        if (technique.get().grade() < TechniqueManualItem.MIN_GRADE) {
            source.sendFailure(Component.literal(
                    "Technique " + techniqueId + " is grade " + technique.get().grade() + " and has no manual"));
            return 0;
        }
        ItemStack manual = TechniqueManualItem.manualFor(source.registryAccess(), techniqueId);
        if (manual.isEmpty()) {
            source.sendFailure(Component.literal("No manual item for technique " + techniqueId));
            return 0;
        }
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(manual.getItem());
        ItemStack given = manual.copy();
        if (!target.getInventory().add(given) || !given.isEmpty()) {
            ItemEntity dropped = target.drop(given, false);
            if (dropped != null) {
                dropped.setNoPickUpDelay();
                dropped.setTarget(target.getUUID());
            }
        }
        source.sendSuccess(
                () -> Component.literal("Gave " + target.getGameProfile().getName() + " a manual of "
                        + techniqueId + " (" + itemId + ")"),
                true);
        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> masteryCommand(String literal) {
        return Commands.literal(literal)
                .then(Commands.argument("target", EntityArgument.player())
                        .then(Commands.argument("technique_id", ResourceLocationArgument.id())
                                .suggests(CultivationCommands::suggestTechniques)
                                .then(Commands.argument("amount", LongArgumentType.longArg(0))
                                        .executes(context -> {
                                            ServerPlayer target = EntityArgument.getPlayer(context, "target");
                                            return report(
                                                    context.getSource(),
                                                    target,
                                                    CultivationService.setTechniqueMastery(
                                                            target,
                                                            ResourceLocationArgument.getId(
                                                                    context, "technique_id"),
                                                            LongArgumentType.getLong(context, "amount")));
                                        }))));
    }

    private static CultivationService.Result learnTechnique(
            ServerPlayer player,
            ResourceLocation techniqueId) {
        return CultivationService.learnTechnique(player, techniqueId);
    }

    private static CultivationService.Result forgetTechnique(
            ServerPlayer player,
            ResourceLocation techniqueId) {
        return CultivationService.forgetTechnique(player, techniqueId);
    }

    private static int awaken(CommandSourceStack source, ServerPlayer target) {
        SpiritualRootAwakeningService.Outcome outcome =
                SpiritualRootAwakeningService.awaken(target);
        return reportInitiation(
                source,
                target,
                outcome.success(),
                CultivationInitiationMessages.awakening(target, outcome));
    }

    private static int initiate(CommandSourceStack source, ServerPlayer target) {
        TechniqueInheritanceService.Outcome outcome =
                TechniqueInheritanceService.inheritBasicBreathing(target);
        return reportInitiation(
                source,
                target,
                outcome.success(),
                CultivationInitiationMessages.inheritance(target, outcome));
    }

    private static int info(CommandSourceStack source, ServerPlayer target) {
        CultivationProfile profile = CultivationService.getProfile(target);
        Optional<Registry<RealmDefinition>> realms =
                source.registryAccess().registry(ModCultivationRegistries.REALMS);
        Optional<Registry<SpiritualElementDefinition>> elements =
                source.registryAccess().registry(ModCultivationRegistries.SPIRITUAL_ELEMENTS);
        Optional<Registry<TechniqueDefinition>> techniques =
                source.registryAccess().registry(ModCultivationRegistries.TECHNIQUES);

        RealmDefinition realm = realms.map(registry -> registry.get(profile.realmId())).orElse(null);
        String root = profile.spiritualRoot()
                .map(value -> value.points().entrySet().stream()
                        .map(entry -> availability(
                                entry.getKey(),
                                elements.map(registry -> registry.containsKey(entry.getKey())).orElse(false))
                                + "=" + entry.getValue())
                        .collect(Collectors.joining(", ")))
                .orElse("unawakened");
        String learned = profile.learnedTechniques().isEmpty()
                ? "none"
                : profile.learnedTechniques().entrySet().stream()
                        .map(entry -> availability(
                                entry.getKey(),
                                techniques.map(registry -> registry.containsKey(entry.getKey())).orElse(false))
                                + "=" + entry.getValue().masteryPoints())
                        .collect(Collectors.joining(", "));

        String output = "Cultivation profile for " + target.getGameProfile().getName()
                + "\nschema version: " + profile.schemaVersion()
                + "\nrealm: " + availability(profile.realmId(), realm != null)
                + "\nstage: " + availability(
                        profile.stageId(), realm != null && realm.hasStage(profile.stageId()))
                + "\ncultivation progress: " + profile.cultivationProgress()
                + "\nstability: " + profile.stability()
                + "\ncurrent spiritual power: " + profile.currentSpiritualPower()
                + "/" + CultivationService.spiritualPowerCap(target)
                + "\n筑基来源：" + CultivationStats.foundationName(profile.foundationQuality())
                + "\n金丹品质：" + CultivationStats.goldenName(profile.goldenCoreQuality())
                + "\nspiritual affinity: " + profile.spiritualAffinity()
                + "\nlifespan consumed ticks: " + profile.lifespanConsumedTicks()
                + "\nspiritual root: " + root
                + "\nlearned techniques: " + learned
                + "\nrunning core technique: " + profile.activeCoreTechnique()
                        .map(id -> availability(
                                id, techniques.map(registry -> registry.containsKey(id)).orElse(false)))
                        .orElse("none");
        source.sendSuccess(() -> Component.literal(output), false);
        return 1;
    }

    private static String availability(ResourceLocation id, boolean available) {
        return id + (available ? "" : " (unavailable)");
    }

    private static int report(
            CommandSourceStack source,
            ServerPlayer target,
            CultivationService.Result result) {
        if (!result.success()) {
            source.sendFailure(Component.literal(
                    "Cultivation update failed for " + target.getGameProfile().getName()
                            + ": " + result.message()));
            return 0;
        }
        source.sendSuccess(
                () -> Component.literal(
                        "Cultivation update for " + target.getGameProfile().getName()
                                + ": " + result.message()),
                true);
        return 1;
    }

    private static int reportInitiation(
            CommandSourceStack source,
            ServerPlayer target,
            boolean success,
            java.util.List<Component> messages) {
        for (Component message : messages) {
            Component output = Component.translatable(
                    "commands.yuanxian.cultivation.initiation_result",
                    target.getDisplayName(),
                    message);
            if (success) {
                source.sendSuccess(() -> output, true);
            } else {
                source.sendFailure(output);
            }
        }
        return success ? 1 : 0;
    }

    private static CompletableFuture<Suggestions> suggestRealms(
            CommandContext<CommandSourceStack> context,
            SuggestionsBuilder builder) {
        return suggestRegistry(context, builder, ModCultivationRegistries.REALMS);
    }

    private static CompletableFuture<Suggestions> suggestTechniques(
            CommandContext<CommandSourceStack> context,
            SuggestionsBuilder builder) {
        return suggestRegistry(context, builder, ModCultivationRegistries.TECHNIQUES);
    }

    private static CompletableFuture<Suggestions> suggestCoreTechniques(
            CommandContext<CommandSourceStack> context,
            SuggestionsBuilder builder) {
        return context.getSource().registryAccess().registry(ModCultivationRegistries.TECHNIQUES)
                .map(registry -> SharedSuggestionProvider.suggestResource(
                        registry.keySet().stream()
                                .filter(id -> registry.get(id).isCore())
                                .sorted(java.util.Comparator.comparing(ResourceLocation::toString)),
                        builder))
                .orElseGet(builder::buildFuture);
    }

    private static CompletableFuture<Suggestions> suggestManualTechniques(
            CommandContext<CommandSourceStack> context,
            SuggestionsBuilder builder) {
        return context.getSource().registryAccess().registry(ModCultivationRegistries.TECHNIQUES)
                .map(registry -> SharedSuggestionProvider.suggestResource(
                        registry.keySet().stream()
                                .filter(id -> registry.get(id).grade() >= TechniqueManualItem.MIN_GRADE)
                                .sorted(java.util.Comparator.comparing(ResourceLocation::toString)),
                        builder))
                .orElseGet(builder::buildFuture);
    }

    private static CompletableFuture<Suggestions> suggestStages(
            CommandContext<CommandSourceStack> context,
            SuggestionsBuilder builder) {
        ResourceLocation realmId = ResourceLocationArgument.getId(context, "realm_id");
        return context.getSource().registryAccess().registry(ModCultivationRegistries.REALMS)
                .map(registry -> registry.getOptional(realmId)
                        .map(realm -> SharedSuggestionProvider.suggestResource(
                                realm.stages().stream().map(stage -> stage.id()), builder))
                        .orElseGet(builder::buildFuture))
                .orElseGet(builder::buildFuture);
    }

    private static <T> CompletableFuture<Suggestions> suggestRegistry(
            CommandContext<CommandSourceStack> context,
            SuggestionsBuilder builder,
            ResourceKey<Registry<T>> key) {
        return context.getSource().registryAccess().registry(key)
                .map(registry -> SharedSuggestionProvider.suggestResource(registry.keySet(), builder))
                .orElseGet(builder::buildFuture);
    }

    @FunctionalInterface
    private interface TechniqueMutation {
        CultivationService.Result apply(ServerPlayer player, ResourceLocation techniqueId);
    }
}
