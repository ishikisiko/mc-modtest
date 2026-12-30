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

    private static Site siteAt(ServerPlayer player, BlockPos pos) {
        var layout = DungeonRuntime.layout(player.serverLevel());
        return layout == null ? null : layout.at(pos);
    }

    public static boolean isSharedReward(ServerPlayer player, BlockPos pos, ResourceLocation table) {
        var site = siteAt(player,pos);
        return site != null && table.equals(site.sharedTable(pos));
    }

    public static DungeonChest at(ServerPlayer player, BlockPos pos) {
        var site = siteAt(player,pos);
        if (site == null) return null;
        int number = site.form().number(site.local(pos));
        return number == 0 ? null : new DungeonChest(site,number,player);
    }

    public boolean allowed(ServerPlayer player, Tier tier) {
        var form = site.form();
        if (site.sharedChests().containsKey(number)) {
            DungeonRuntime.hint(player,"这是共用箱位，无法领取个人奖励。");
            return false;
        }
        if (!form.chest(number).tier().equals(tier.getSerializedName()) || visitor.opened.contains(number)) {
            DungeonRuntime.hint(player,"这只箱子已经结算，不能重新生成奖励。");
            return false;
        }
        String message = requirement(site,visitor.victories,number);
        if (message.isEmpty()) return true;
        DungeonRuntime.hint(player,message+"。已清过的房间可右击印石补战。");
        return false;
    }

    static String requirement(Site site, Set<String> victories, int number) {
        var form = site.form();
        var missing = DungeonProgress.missing(site,victories,number);
        if (missing.isEmpty()) return "";
        String rooms = missing.stream().map(id -> form.room(id).name()).collect(Collectors.joining("、"));
        if (number == form.red().getFirst() && form.routeCount() < site.objectives().size()) {
            int need = form.routeCount() - (site.objectives().size()-missing.size());
            return "还需占领 "+need+" 处哨楼，可选："+rooms;
        }
        return "还需清理："+rooms;
    }

    public boolean study() { return site.form().study().contains(number); }
    public boolean setPiece() { return site.form().red().contains(number); }
    public String progressionKey() {
        var form = site.form();
        String tier = form.chest(number).tier();
        if (!form.id().equals("tomb")) return "martial/" + tier;
        if (form.room("alchemy").boxes().contains(number)) return "tomb/alchemy";
        if (form.room("library").boxes().contains(number)) return "tomb/library";
        return "tomb/" + tier;
    }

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
            player.sendSystemMessage(Component.literal(site.title()+" · ")
                    .append(Component.translatable(result.toLanguageKey("cultivation.technique")))
                    .append(rest.isEmpty() ? " 的三张残卷已发放，同名叠放后右击合卷。"
                            : " 的其余残卷在"+String.join("、",rest)+"。"));
        }
        data.setDirty();
        if (setPiece()) AtlasJournal.sync(player,"");
    }
}
