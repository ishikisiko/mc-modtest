package com.example.yuanxian.talisman.array;

import com.example.yuanxian.command.ModCommands;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

final class TalismanArrayCommands {
    private TalismanArrayCommands() {}

    static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(ModCommands.root().then(Commands.literal("talisman_array")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("inspect").then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(context -> {
                            var source = context.getSource();
                            var entity = source.getLevel().getBlockEntity(BlockPosArgument.getLoadedBlockPos(context, "pos"));
                            if (entity instanceof TalismanArrayEntity core) {
                                int tier = core.currentTier();
                                source.sendSuccess(() -> Component.literal("TALISMAN_ARRAY tier=" + tier + " "
                                        + core.saveWithoutMetadata(source.registryAccess())), false);
                                return tier;
                            }
                            if (entity instanceof TalismanArrayPort port) {
                                var owner = port.owner();
                                source.sendSuccess(() -> Component.literal("TALISMAN_ARRAY_PORT bound=" + (owner != null)
                                        + " output=" + port.output() + " route=" + port.route()), false);
                                return owner == null ? 0 : 1;
                            }
                            source.sendFailure(Component.literal("该位置没有拓符阵枢或物料口"));
                            return 0;
                        })))));
    }
}
