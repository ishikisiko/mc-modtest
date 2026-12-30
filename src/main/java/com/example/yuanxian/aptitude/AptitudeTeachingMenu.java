package com.example.yuanxian.aptitude;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import com.example.yuanxian.entity.npc.NpcEntity;
import java.util.List;

/** 原版容器界面只展示授业选项，槽位不持有可领取物品。 */
final class AptitudeTeachingMenu extends ChestMenu {
    private final NpcEntity teacher;
    private final int[] costs = new int[AptitudeRules.get().ids().size()];
    AptitudeTeachingMenu(int id, ServerPlayer player, NpcEntity teacher) {
        super(MenuType.GENERIC_9x3, id, player.getInventory(), new SimpleContainer(27), 3);
        this.teacher = teacher;
        String block = AptitudeCultivation.teachingBlock(player, teacher);
        for (int i = 0; i < costs.length; i++) {
            String topic = AptitudeRules.get().ids().get(i); int score = AptitudeRuntime.score(teacher, topic);
            int current = AptitudeRuntime.score(player, topic);
            costs[i] = AptitudeRules.get().teachingCost(current);
            String hint = block;
            if (hint.isEmpty()) hint = score <= current ? "老师无法继续指导这一项。" :
                    "完成后需等 " + AptitudeRules.get().growth("teaching_cooldown_days") + " 天才能再次请教。";
            ItemStack icon = new ItemStack(Items.BOOK);
            icon.set(DataComponents.CUSTOM_NAME, Component.literal(AptitudeRuntime.name(topic) + "授业"));
            icon.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("老师资质：" + score),
                    Component.literal("你的资质：" + current),
                    Component.literal("学费：" + costs[i] + " 枚下品灵石"),
                    Component.literal(hint))));
            getSlot(i).set(icon);
        }
    }
    @Override public boolean stillValid(Player player) { return teacher.isAlive() && player.distanceToSqr(teacher) <= Math.pow(AptitudeRules.get().growth("teaching_range"), 2) && teacher.getTarget() == null; }
    @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
    @Override public void clicked(int slot, int button, ClickType click, Player player) {
        if (player instanceof ServerPlayer server && stillValid(player) && slot >= 0 && slot < AptitudeRules.get().ids().size()
                && click == ClickType.PICKUP && button == 0) {
            AptitudeCultivation.teaching(server, teacher, AptitudeRules.get().ids().get(slot), costs[slot]); server.closeContainer();
        }
    }
}
