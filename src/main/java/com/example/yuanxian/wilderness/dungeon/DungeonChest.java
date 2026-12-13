package com.example.yuanxian.wilderness.dungeon;

import com.example.yuanxian.block.TreasureChestBlock.Tier;
import com.example.yuanxian.wilderness.WildernessRules;
import com.example.yuanxian.wilderness.dungeon.DungeonLayout.Site;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.Set;
import java.util.stream.Collectors;

/** An access ticket for one player, one planned position and one first opening, used only on the server thread. */
public final class DungeonChest {
    private final Site site;
    private final int number;
    private final DungeonData data;
    private final DungeonProgress.Visitor visitor;

    private DungeonChest(Site site, int number, ServerPlayer player) {
        this.site = site;
        this.number = number;
        data = DungeonData.get(player.serverLevel());
        visitor = data.visit(site.id()).visitor(player.getUUID());
    }

    public static DungeonChest at(ServerPlayer player, BlockPos pos) {
        var layout = DungeonRuntime.layout(player.serverLevel());
        if (layout == null) return null;
        var site = layout.at(pos);
        if (site == null) return null;
        int number = site.form().number(site.local(pos));
        return number == 0 ? null : new DungeonChest(site,number,player);
    }

    public boolean allowed(ServerPlayer player, Tier tier) {
        var form = site.form();
        if (!form.chest(number).tier().equals(tier.getSerializedName()) || visitor.opened.contains(number)) {
            DungeonRuntime.hint(player,"这只箱子已经结算，不能重新生成奖励。");
            return false;
        }
        var missing = DungeonProgress.missing(site,visitor.victories,number);
        if (missing.isEmpty()) return true;
        String rooms = missing.stream().map(id -> form.room(id).name()).collect(Collectors.joining("、"));
        String message = "还需清理："+rooms+"。";
        if (number == form.red().getFirst() && form.routeCount() < site.objectives().size()) {
            int need = form.routeCount() - (site.objectives().size()-missing.size());
            message = "还需占领 "+need+" 处哨楼，可选："+rooms+"。";
        }
        DungeonRuntime.hint(player,message+"如果守卫已被击败，可在原处右击印石补战。");
        return false;
    }

    public boolean study() { return site.form().study().contains(number); }
    public boolean setPiece() { return site.form().red().contains(number); }
    public ResourceLocation supply() {
        return number < 9 || number > 14 ? null :
                ResourceLocation.fromNamespaceAndPath("yuanxian",site.form().supplies().get(number-9));
    }
    public ResourceLocation realm() {
        return ResourceLocation.parse(WildernessRules.bundled().region(site.region()).orElseThrow().encounterMax().realmId());
    }
    public ResourceLocation technique() {
        return visitor.technique == null ? null : ResourceLocation.parse(visitor.technique);
    }

    public void opened(ServerPlayer player, ResourceLocation result) {
        visitor.opened.add(number);
        if (setPiece()) {
            if (result == null) throw new IllegalStateException("赤匣缺少同名卷");
            visitor.technique = result.toString();
            var rest = site.form().red().stream().filter(n -> !visitor.opened.contains(n))
                    .map(n -> site.form().chest(n).name()).toList();
            player.sendSystemMessage(Component.literal(site.form().title()+" · ")
                    .append(Component.translatable(result.toLanguageKey("cultivation.technique")))
                    .append(rest.isEmpty() ? " 的三张残卷已发放，同名叠放后右击合卷。"
                            : " 的其余残卷在"+String.join("、",rest)+"。"));
        }
        data.setDirty();
    }
}
