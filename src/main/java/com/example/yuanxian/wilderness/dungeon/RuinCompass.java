package com.example.yuanxian.wilderness.dungeon;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.wilderness.dungeon.DungeonLayout.Site;
import com.example.yuanxian.worldplan.atlas.AtlasNotes;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 用一只罗盘，在玩家自己的舆图上标出本州最近一座还没上图的古迹。 */
public final class RuinCompass extends Item {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(YuanxianMod.MOD_ID);
    public static final Supplier<RuinCompass> ITEM =
            ITEMS.registerItem("ruin_compass", p -> new RuinCompass(p.stacksTo(16)));

    private RuinCompass(Properties properties) { super(properties); }

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
        AtlasJournal.register(bus);
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> out, TooltipFlag flag) {
        out.add(Component.literal("右键使用，在舆图标出本州最近一座未上图的古迹并追踪"));
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        var stack = user.getItemInHand(hand);
        if (!(user instanceof ServerPlayer player)) return InteractionResultHolder.success(stack);
        if (player.isSpectator()) return InteractionResultHolder.fail(stack);
        var nearby = DungeonRuntime.nearby(player);
        if (nearby.isEmpty()) {
            DungeonRuntime.hint(player, "罗盘没有反应。请到修仙大陆的州域内使用。");
            return InteractionResultHolder.fail(stack);
        }
        var known = AtlasJournal.get(player).ruins();
        var found = nearby.stream().filter(site -> !known.containsKey(site.id())).findFirst().orElse(null);
        if (found == null) {
            DungeonRuntime.hint(player, "本州的古迹都已在舆图上，罗盘没有消耗。");
            return InteractionResultHolder.fail(stack);
        }
        AtlasJournal.lead(player, found.id());
        stack.consume(1, player);
        player.getCooldowns().addCooldown(this, 20);
        level.playSound(null, player.blockPosition(), SoundEvents.LODESTONE_COMPASS_LOCK, SoundSource.PLAYERS, 1, 1);
        DungeonRuntime.hint(player, "舆图已标出" + name(found) + "，" + DungeonRuntime.bearing(player, found, 10) + "。");
        return InteractionResultHolder.consume(stack);
    }

    private static String name(Site site) { return site.form().title() + (site.group() == 1 ? "（甲）" : "（乙）"); }

    static List<AtlasNotes.Ruin> known(ServerPlayer player) {
        var level = player.server.overworld();
        var layout = DungeonRuntime.layout(level);
        if (layout == null) return List.of();
        var journal = AtlasJournal.get(player).ruins();
        var data = DungeonData.get(level);
        return layout.sites().stream().filter(site -> journal.containsKey(site.id())).map(site -> {
            var progress = data.find(site.id());
            var visitor = progress == null ? null : progress.visitors.get(player.getUUID());
            boolean seen = journal.get(site.id());
            var state = visitor != null && visitor.opened.containsAll(site.form().red()) ? AtlasNotes.State.DONE
                    : seen ? AtlasNotes.State.SEEN : AtlasNotes.State.LEAD;
            var at = site.entrance();
            return new AtlasNotes.Ruin(site.id(), site.form().id(), name(site),
                    seen && site.form().lampGuard() != null ? site.form().layoutName() : "", site.region(),
                    at.getX(), at.getY(), at.getZ(), site.origin().getX(), site.origin().getZ(), state);
        }).toList();
    }
}
