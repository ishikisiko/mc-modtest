package com.example.yuanxian.cultivation.fate;

import com.example.yuanxian.cultivation.CultivationService;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import java.util.Arrays;
import java.util.List;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class FateCommands {
    private FateCommands() { }
    public static LiteralArgumentBuilder<CommandSourceStack> tree(String name) {
        var root = Commands.literal(name).executes(c -> info(c.getSource(), c.getSource().getPlayerOrException()));
        for (String alias : new String[]{"status", "chakan"}) root.then(Commands.literal(alias)
                .executes(c -> info(c.getSource(), c.getSource().getPlayerOrException()))
                .then(Commands.argument("player", EntityArgument.player()).requires(s -> s.hasPermission(2))
                        .executes(c -> info(c.getSource(), EntityArgument.getPlayer(c, "player")))));
        for (String alias : new String[]{"confirm", "queren"}) root.then(Commands.literal(alias)
                .then(confirmIds(false))
                .then(Commands.argument("player", EntityArgument.player()).requires(source -> source.hasPermission(2))
                        .then(confirmIds(true))));
        for (String alias : new String[]{"reset", "qingchu"}) root.then(Commands.literal(alias).requires(s -> s.hasPermission(2))
                .then(Commands.argument("player", EntityArgument.player()).executes(c -> {
                    ServerPlayer p = EntityArgument.getPlayer(c, "player");
                    FateService.forget(p);
                    // Advance revision, so previously queued confirmations cannot apply after the reset.
                    FateState old = FateService.state(p);
                    FateState fresh = old.resetChoices();
                    CultivationService.replaceFates(p, fresh, true);
                    return info(c.getSource(), p);
                })));
        return root;
    }
    private static RequiredArgumentBuilder<CommandSourceStack, String> confirmIds(boolean diagnostic) {
        return Commands.argument("ids", StringArgumentType.string())
                .executes(c -> confirm(c, diagnostic, false, false))
                .then(Commands.literal("weapon").then(Commands.argument("item", ResourceLocationArgument.id())
                        .executes(c -> confirm(c, diagnostic, false, true))))
                .then(Commands.literal("school").then(Commands.argument("school", ResourceLocationArgument.id())
                        .executes(c -> confirm(c, diagnostic, true, false))
                        .then(Commands.literal("weapon").then(Commands.argument("item", ResourceLocationArgument.id())
                                .executes(c -> confirm(c, diagnostic, true, true))))));
    }

    private static int confirm(CommandContext<CommandSourceStack> context, boolean diagnostic, boolean schoolChoice,
            boolean weaponChoice) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var source = context.getSource();
        var player = diagnostic ? EntityArgument.getPlayer(context, "player") : source.getPlayerOrException();
        String school = schoolChoice ? ResourceLocationArgument.getId(context, "school").toString() : "";
        int weapon = weaponChoice ? FateReworkRules.get().weapons().indexOf(ResourceLocationArgument.getId(context, "item")) : -1;
        if (weaponChoice && weapon < 0) {
            source.sendFailure(Component.translatable("fate.yuanxian.error.weapon"));
            return 0;
        }
        long revision = FateService.state(player).revision();
        String input = StringArgumentType.getString(context, "ids");
        List<String> ids = input.equals("none") ? List.of() : Arrays.stream(input.split(",", -1))
                .map(String::strip).map(id -> id.contains(":") ? id : "yuanxian:" + id).toList();
        boolean result = diagnostic ? FateService.diagnosticIntent(source, player, revision, ids, school, weapon)
                : FateService.intent(player, revision, ids, SteleAwakeningSessions.currentToken(player), school, weapon);
        return result ? 1 : 0;
    }
    private static int info(CommandSourceStack source, ServerPlayer p) {
        FateState s = FateService.state(p);
        var json = FateState.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, s).getOrThrow().getAsJsonObject();
        json.addProperty("player", p.getGameProfile().getName());
        json.addProperty("budget", FateService.budget());
        json.addProperty("sword_stacks", SwordObsessionRuntime.stacks(p));
        json.add("spirit_body",new com.google.gson.Gson().toJsonTree(SpiritBodyRuntime.status(p)));
        json.addProperty("now", p.getServer().overworld().getGameTime());
        json.addProperty("school",SchoolInsightRuntime.state(p).school());
        long token = SteleAwakeningSessions.currentToken(p);
        json.addProperty("awakening_session", SteleAwakeningSessions.valid(p, token) ? token : 0);
        String text = "FATES " + json;
        source.sendSuccess(() -> Component.literal(text), false); return 1;
    }
}
