package com.example.yuanxian.client.talisman;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.client.cultivation.panel.CultivationInkTheme;
import com.example.yuanxian.talisman.*;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import org.lwjgl.glfw.GLFW;

/** 按住仅发送短租期心跳；纸面朱线完全按服务器脉冲绘制。 */
public final class TalismanScreen extends AbstractContainerScreen<TalismanMenu> {
    public static final int HOLD_X = 110, HOLD_Y = 111, HOLD_W = 178, HOLD_H = 22;
    private static final int PAGE_SIZE = 5;
    private final List<InkButton> recipes = new ArrayList<>();
    private InkButton hold;
    private boolean holding;
    private int heartbeat;
    private int realm = 1, page, lastSelected = -1;
    private List<Integer> visibleRecipes = List.of();
    private InkButton previousPage, nextPage;
    public TalismanScreen(TalismanMenu m, Inventory i, Component t) {
        super(m, i, t); imageWidth = TalismanMenu.WIDTH; imageHeight = TalismanMenu.HEIGHT;
        inventoryLabelX = 110; inventoryLabelY = 144;
    }
    private void send(int id) {
        if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }
    @Override protected void init() {
        super.init(); recipes.clear(); holding = false;
        for (int i = 0; i < PAGE_SIZE; i++) {
            final int index = i;
            recipes.add(addRenderableWidget(new InkButton(leftPos + 8, topPos + 30 + i * 24, 88, 20, "", () -> {
                int row = page * PAGE_SIZE + index;
                if (row < visibleRecipes.size()) send(TalismanMenu.SELECT_RECIPE + visibleRecipes.get(row));
            })));
        }
        previousPage = addRenderableWidget(new InkButton(leftPos + 8, topPos + 151, 20, 18, "‹", () -> page--));
        nextPage = addRenderableWidget(new InkButton(leftPos + 76, topPos + 151, 20, 18, "›", () -> page++));
        addRenderableWidget(new InkButton(leftPos + 8, topPos + 175, 20, 18, "‹", () -> changeRealm(-1)));
        addRenderableWidget(new InkButton(leftPos + 76, topPos + 175, 20, 18, "›", () -> changeRealm(1)));
        syncSelection();
        hold = addRenderableWidget(new InkButton(leftPos + HOLD_X, topPos + HOLD_Y, HOLD_W, HOLD_H, "按住 · 注灵绘制", () -> {
            holding = true; heartbeat = 0; send(10);
        }));
    }
    private void changeRealm(int step) {
        realm = Math.floorMod(realm + step, TalismanRules.get().realms().size() + 1);
        page = 0;
        updateRecipes();
    }

    private void updateRecipes() {
        visibleRecipes = java.util.stream.IntStream.range(0, TalismanContent.FORMULA_COUNT)
                .filter(index -> TalismanContent.VARIANTS.get(index).realm() == realm).boxed().toList();
    }

    private int pageCount() { return (visibleRecipes.size() + PAGE_SIZE - 1) / PAGE_SIZE; }

    private void syncSelection() {
        if (lastSelected == menu.selected()) return;
        lastSelected = menu.selected();
        realm = TalismanContent.VARIANTS.get(lastSelected).realm();
        updateRecipes();
        page = visibleRecipes.indexOf(lastSelected) / PAGE_SIZE;
    }

    private void stop() { if (holding) send(11); holding = false; }
    @Override protected void containerTick() {
        super.containerTick();
        if (!holding) return;
        if (minecraft == null || !minecraft.isWindowActive()
                || GLFW.glfwGetMouseButton(minecraft.getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_LEFT) != GLFW.GLFW_PRESS) {
            stop(); return;
        }
        if (++heartbeat >= TalismanRules.get().draw("heartbeat_ticks")) { heartbeat = 0; send(10); }
    }
    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (holding && !hold.isMouseOver(x, y)) stop();
        return super.mouseDragged(x, y, button, dx, dy);
    }
    @Override public void mouseMoved(double x, double y) { if (holding && !hold.isMouseOver(x, y)) stop(); super.mouseMoved(x, y); }
    @Override public boolean mouseReleased(double x, double y, int button) { if (button == 0) stop(); return super.mouseReleased(x, y, button); }
    @Override public void onClose() { stop(); super.onClose(); }
    @Override public void removed() { stop(); super.removed(); }
    /** 完成展示读取同步的真实产物，不把已经清零的批次误显示为未完成。 */
    private ItemStack completedOutput() {
        ItemStack output = menu.getSlot(2).getItem();
        return !menu.active() && !output.isEmpty() && output.getItem() instanceof TalismanItem ? output : ItemStack.EMPTY;
    }
    @Override protected void renderBg(GuiGraphics g, float delta, int mx, int my) {
        int x = leftPos, y = topPos;
        g.fill(x - 3, y - 3, x + imageWidth + 3, y + imageHeight + 3, 0xFF433A30);
        CultivationInkTheme.paper(g, x, y, imageWidth, imageHeight);
        g.fill(x + 103, y + 24, x + 292, y + 105, 0x189C793C);
        for (var slot : menu.slots) {
            g.fill(x + slot.x - 1, y + slot.y - 1, x + slot.x + 17, y + slot.y + 17, 0xFF9C793C);
            g.fill(x + slot.x, y + slot.y, x + slot.x + 16, y + slot.y + 16, 0xFFDBD2B6);
        }
        int paperX = x + 194, paperY = y + 29;
        g.fill(paperX, paperY, paperX + 45, paperY + 39, 0xFFF6E5B7);
        ItemStack completed = completedOutput();
        ResourceLocation icon;
        if (!completed.isEmpty()) {
            ResourceLocation item = BuiltInRegistries.ITEM.getKey(completed.getItem());
            icon = ResourceLocation.fromNamespaceAndPath(item.getNamespace(), "textures/item/" + item.getPath() + ".png");
        } else icon = ResourceLocation.parse("yuanxian:textures/item/talisman_" + TalismanContent.VARIANTS.get(menu.selected()).form().id() + ".png");
        double fraction = !completed.isEmpty() ? 1 : menu.required() <= 0 ? 0 : (double) menu.progress() / menu.required();
        int height = (int) (32 * fraction);
        if (height > 0) g.blit(icon, paperX + 7, paperY + 3, 0, 0, 32, height, 32, 32);
        else g.renderOutline(paperX + 10, paperY + 4, 25, 30, 0x35A94635);
        CultivationInkTheme.bar(g, x + 110, y + 100, 178, fraction, CultivationInkTheme.RED);
    }
    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {
        CultivationInkTheme.title(g, font, "朱纹制符案", 9, 9, 282);
        CultivationInkTheme.text(g, font, "符式", 9, 20, 88, CultivationInkTheme.MUTED);
        CultivationInkTheme.text(g, font, "符纸", 114, 22, 34, CultivationInkTheme.MUTED);
        CultivationInkTheme.text(g, font, "灵墨", 150, 22, 34, CultivationInkTheme.MUTED);
        CultivationInkTheme.text(g, font, "成符", 258, 22, 34, CultivationInkTheme.MUTED);
        String[] statuses = {"已暂停 · 按住继续", "朱纹渐成 · 持续注灵", "缺少符纸或朱砂灵墨", "输出满或品质不符 · 请取出", "灵力不足 · 已暂停", "尚未觉醒 · 无法注灵", "符稿属于另一位制符者", "符稿异常 · 保留待诊断", "成符 · 松开后可再绘", "修为不足，无法绘制此符"};
        int status = Math.max(0, Math.min(statuses.length - 1, menu.status()));
        ItemStack completed = completedOutput();
        String statusText = completed.isEmpty() ? statuses[status] : "成符已入槽 · " + switch (status) {
            case 2 -> "缺少符纸或灵墨";
            case 3 -> "输出满或不兼容";
            case 4 -> "灵力不足";
            case 5 -> "尚未觉醒";
            case 9 -> "修为不足";
            default -> "请取用";
        };
        CultivationInkTheme.text(g, font, TalismanContent.VARIANTS.get(menu.selected()).name().getString(),
                110, 54, 80, CultivationInkTheme.INK);
        CultivationInkTheme.text(g, font, statusText, 110, 72, 178,
                status >= 2 && status != 8 ? CultivationInkTheme.RED : CultivationInkTheme.INK);
        g.drawCenteredString(font, (page + 1) + "/" + pageCount(), 52, 156, CultivationInkTheme.INK);
        String realmLabel = realm == 0 ? "通用" : TalismanRules.get().realms().get(realm - 1).label();
        g.drawCenteredString(font, CultivationInkTheme.book(realmLabel), 52, 180, CultivationInkTheme.INK);
        String quality = menu.active() && menu.quality() >= 1 && menu.quality() <= 4 ? "冻结资质 " + menu.aptitude() + " · " + TalismanQuality.name(menu.quality()).getString() : "一纸一墨 · 灵力逐次支付";
        String readout = completed.isEmpty() ? quality + "  " + menu.progress() + "/" + menu.required()
                : "成品 " + TalismanQuality.name(TalismanQuality.get(completed)).getString() + " ×" + completed.getCount()
                        + " · " + menu.required() + "/" + menu.required();
        CultivationInkTheme.text(g, font, readout, 110, 86, 178, CultivationInkTheme.MUTED);
        CultivationInkTheme.text(g, font, "物品栏", inventoryLabelX, inventoryLabelY, 160, CultivationInkTheme.MUTED);
        CultivationInkTheme.text(g, font, "松开暂停，关闭后可继续绘制", 110, 135, 178, CultivationInkTheme.MUTED);
    }
    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        syncSelection();
        previousPage.active = page > 0;
        nextPage.active = page + 1 < pageCount();
        for (int i = 0; i < recipes.size(); i++) {
            var button = recipes.get(i);
            int row = page * PAGE_SIZE + i;
            button.visible = row < visibleRecipes.size();
            button.active = button.visible && !menu.active();
            if (button.visible) {
                int selected = visibleRecipes.get(row);
                var variant = TalismanContent.VARIANTS.get(selected);
                String name = Component.translatable("item.yuanxian.talisman_" + variant.form().id()).getString();
                if (variant.form().battle()) name = name.substring(name.indexOf('·') + 1);
                button.setMessage(CultivationInkTheme.book((menu.selected() == selected ? "◆ " : "") + name));
                button.setTooltip(net.minecraft.client.gui.components.Tooltip.create(
                        Component.literal("下品：" + TalismanItem.effectText(variant, 1))));
            }
        }
        if (hold != null) hold.setMessage(CultivationInkTheme.book(!completedOutput().isEmpty()
                ? holding ? "已成符 · 松开后可再绘" : "按住 · 再绘一张"
                : holding ? "持续注灵中 · 松开暂停" : "按住 · 注灵绘制"));
        super.render(g, mx, my, delta); renderTooltip(g, mx, my);
    }
    private final class InkButton extends Button {
        InkButton(int x, int y, int w, int h, String label, Runnable action) {
            super(x, y, w, h, CultivationInkTheme.book(label), ignored -> action.run(), DEFAULT_NARRATION);
        }
        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
            g.fill(getX(), getY(), getX() + width, getY() + height, isHoveredOrFocused() ? 0xFFE1D2AA : 0xFFE8DFC5);
            g.renderOutline(getX(), getY(), width, height, active ? CultivationInkTheme.GOLD : CultivationInkTheme.RULE);
            g.drawCenteredString(font, getMessage(), getX() + width / 2, getY() + (height - 8) / 2,
                    active ? CultivationInkTheme.INK : CultivationInkTheme.FAINT);
        }
    }
    @EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
    public static final class Events {
        @SubscribeEvent public static void screens(RegisterMenuScreensEvent e) {
            e.register(TalismanContent.MENU.get(), TalismanScreen::new);
            e.register(TalismanContent.TRAVEL_MENU.get(), TalismanTravelScreen::new);
        }
    }
}
