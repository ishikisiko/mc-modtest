package com.example.yuanxian.client.talisman;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.client.cultivation.ClientCultivationState;
import com.example.yuanxian.client.cultivation.panel.CultivationInkTheme;
import com.example.yuanxian.client.story.ClientFirstCrafts;
import com.example.yuanxian.client.story.CraftCues;
import com.example.yuanxian.cultivation.qi.SpiritualPower;
import com.example.yuanxian.item.ModItems;
import com.example.yuanxian.story.craft.CraftHint;
import com.example.yuanxian.story.craft.FirstCraft;
import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.client.workstation.MachineArt.Part;
import com.example.yuanxian.client.workstation.MachineControl;
import com.example.yuanxian.client.workstation.WorkstationScreen;
import com.example.yuanxian.talisman.*;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** 按住案上的符纸发送原有的短租期心跳，朱纹只随服务器确认的笔画显现。 */
public final class TalismanScreen extends WorkstationScreen<TalismanMenu> {
    public static final int HOLD_X = 180, HOLD_Y = 33, HOLD_W = 58, HOLD_H = 69;
    private final List<MachineControl> recipes = new ArrayList<>();
    private final List<ItemStack> icons =
            java.util.stream.IntStream.range(0, TalismanContent.FORMULA_COUNT)
                    .mapToObj(i -> TalismanContent.result(i, 1))
                    .toList();
    private final Tooltip holdHint = Tooltip.create(Component.literal("按住符纸注灵，松开暂停"));
    private Button hold;
    private MachineControl previousRealm, nextRealm;
    private boolean holding;
    private int heartbeat, realm = 1, lastSelected = -1;

    public TalismanScreen(TalismanMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = TalismanMenu.WIDTH;
        imageHeight = TalismanMenu.HEIGHT;
    }

    private void send(int action) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    @Override
    protected void init() {
        super.init();
        recipes.clear();
        holding = false;
        previousRealm = control(Part.LEFT, 9, 26, 17, 16, Component.literal("上一境界"), b -> changeRealm(-1));
        nextRealm = control(Part.RIGHT, 78, 26, 17, 16, Component.literal("下一境界"), b -> changeRealm(1));
        for (int i = 0; i < icons.size(); i++) {
            int id = i;
            var part =
                    new MachineControl(
                                    0,
                                    0,
                                    19,
                                    19,
                                    Part.SLIP,
                                    TalismanContent.VARIANTS.get(i).name(),
                                    b -> send(TalismanMenu.SELECT_RECIPE + id),
                                    () -> menu.selected() == id)
                            .item(() -> icons.get(id));
            part.setTooltip(
                    Tooltip.create(
                            TalismanContent.VARIANTS
                                    .get(i)
                                    .name()
                                    .copy()
                                    .append(
                                            "\n"
                                                    + TalismanItem.effectText(
                                                            TalismanContent.VARIANTS.get(id), 1))));
            recipes.add(addRenderableWidget(part));
        }
        hold =
                addRenderableWidget(
                        new Button(
                                leftPos + HOLD_X,
                                topPos + HOLD_Y,
                                HOLD_W,
                                HOLD_H,
                                Component.literal("按住符纸注灵"),
                                b -> {
                                    holding = true;
                                    b.setTooltip(null);
                                    heartbeat = 0;
                                    send(10);
                                },
                                java.util.function.Supplier::get) {
                            @Override
                            protected void renderWidget(GuiGraphics g, int mx, int my, float dt) {
                                if (isHoveredOrFocused())
                                    MachineArt.mark(
                                            g,
                                            getX(),
                                            getY(),
                                            getWidth(),
                                            getHeight(),
                                            MachineArt.COPPER);
                                MachineArt.part(
                                        g,
                                        Part.BRUSH,
                                        getX() + 37,
                                        getY() + (holding ? 28 : 42),
                                        24,
                                        holding);
                            }
                        });
        hold.setTooltip(holdHint);
    }

    private void changeRealm(int step) {
        realm = Math.floorMod(realm + step, TalismanRules.get().realms().size() + 1);
    }

    private void stop() {
        if (holding) {
            send(11);
            hold.setTooltip(holdHint);
        }
        holding = false;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (!holding) return;
        if (minecraft == null
                || !minecraft.isWindowActive()
                || GLFW.glfwGetMouseButton(
                                minecraft.getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_LEFT)
                        != GLFW.GLFW_PRESS) {
            stop();
            return;
        }
        if (++heartbeat >= TalismanRules.get().draw("heartbeat_ticks")) {
            heartbeat = 0;
            send(10);
        }
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (holding && !hold.isMouseOver(x, y)) stop();
        return super.mouseDragged(x, y, button, dx, dy);
    }

    @Override
    public void mouseMoved(double x, double y) {
        if (holding && !hold.isMouseOver(x, y)) stop();
        super.mouseMoved(x, y);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (button == 0) stop();
        return super.mouseReleased(x, y, button);
    }

    @Override
    public void onClose() {
        stop();
        super.onClose();
    }

    @Override
    public void removed() {
        stop();
        super.removed();
    }

    /** 完成展示读取同步的真实产物，不把已经清零的批次误显示为未完成。 */
    private ItemStack completedOutput() {
        ItemStack output = menu.getSlot(2).getItem();
        return !menu.active() && !output.isEmpty() && output.getItem() instanceof TalismanItem
                ? output
                : ItemStack.EMPTY;
    }

    @Override
    protected void renderStation(GuiGraphics g, float dt, int mx, int my) {
        int x = leftPos, y = topPos;
        casing(g, MachineArt.Face.WOOD);
        MachineArt.face(g, MachineArt.Face.PAPER, x + 6, y + 24, 91, 111);
        MachineArt.drawingSheet(g, x + HOLD_X, y + HOLD_Y, HOLD_W, HOLD_H);
        sockets(g);
        var completed = completedOutput();
        int required = menu.required(), strokes = completed.isEmpty() ? menu.progress() : required;
        int height = required <= 0 ? 0 : Math.clamp(46 * strokes / required, 0, 46);
        g.renderOutline(x + 190, y + 40, 35, 48, 0x558B6752);
        if (height > 0) {
            var result = completed.isEmpty() ? icons.get(menu.selected()) : completed;
            g.enableScissor(x + 185, y + 40, x + 231, y + 40 + height);
            MachineArt.item(g, result, x + 185, y + 40, 46);
            g.disableScissor();
        }
        MachineArt.trough(g, x + 177, y + 106, 64, 5, strokes, required, 0xFFAA5841);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, 10, 8, MachineArt.INK, false);
        String label = realm == 0 ? "通用" : TalismanRules.get().realms().get(realm - 1).label();
        CultivationInkTheme.centered(g, font, label, 24, 30, 55, false, MachineArt.INK);
        g.drawString(font, "符纸", 112, 25, MachineArt.MUTED, false);
        g.drawString(font, "灵墨", 147, 25, MachineArt.MUTED, false);
        g.drawString(font, "成符", 258, 25, MachineArt.MUTED, false);
        String full = TalismanContent.VARIANTS.get(menu.selected()).name().getString();
        CultivationInkTheme.text(
                g, font, full.substring(full.indexOf('·') + 1), 107, 65, 68, MachineArt.INK);
        if (menu.active())
            g.drawString(
                    font,
                    TalismanQuality.name(Math.clamp(menu.quality(), 1, 4)).getString(),
                    107,
                    82,
                    MachineArt.MUTED,
                    false);
        String[] status = {
            "", "绘制中", "缺少符纸或灵墨", "出符槽已满或不兼容", "灵力不足", "尚未觉醒", "此符稿由他人起笔", "符稿异常", "成符待取", "修为不足"
        };
        boolean tracking = ClientFirstCrafts.tracking(FirstCraft.TALISMAN);
        if (tracking && menu.selected() == TalismanForm.SNARE.ordinal() && menu.getSlot(2).getItem().isEmpty())
            drawPower(g);
        if (!tracking && menu.status() > 1 && menu.status() < status.length)
            CultivationInkTheme.text(
                    g, font, status[menu.status()], 108, 121, 177, MachineArt.MUTED);
        if (menu.active())
            g.drawString(
                    font,
                    menu.progress() + "/" + menu.required(),
                    190,
                    114,
                    MachineArt.MUTED,
                    false);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float dt) {
        if (lastSelected != menu.selected()) {
            lastSelected = menu.selected();
            realm = TalismanContent.VARIANTS.get(lastSelected).realm();
        }
        int slot = 0;
        for (int i = 0; i < recipes.size(); i++) {
            var b = recipes.get(i);
            b.visible = TalismanContent.VARIANTS.get(i).realm() == realm;
            b.active = !menu.active();
            if (b.visible) {
                b.setPosition(leftPos + 12 + 20 * (slot % 4), topPos + 45 + 20 * (slot / 4));
                slot++;
            }
        }
        super.render(g, mx, my, dt);
        if (ClientFirstCrafts.tracking(FirstCraft.TALISMAN)) guideSheet(g);
        renderTooltip(g, mx, my);
    }

    private void drawPower(GuiGraphics g) {
        var snapshot = ClientCultivationState.snapshot().orElse(null);
        if (snapshot == null) return;
        var profile = snapshot.profile();
        long max = SpiritualPower.equippedCap(minecraft.level.registryAccess(), profile, snapshot.fates(), minecraft.player);
        if (max <= 0) return;
        long power = profile.currentSpiritualPower();
        CultivationInkTheme.text(g, font, "灵力 " + power + "/" + max, 107, 100, 67, MachineArt.INK);
        CultivationInkTheme.bar(g, 107, 113, 60, (double) power / max, CultivationInkTheme.JADE);
    }

    private void guideSheet(GuiGraphics g) {
        var result = menu.getSlot(2).getItem();
        int target = TalismanForm.SNARE.ordinal();
        var cue = ClientFirstCrafts.hint().step();
        if (!result.isEmpty()) {
            guideSlot(g, 2);
            guide(g, menu.myResult() && FirstCraft.TALISMAN.matches(result) ? "取走镇步符" : "先把原来的符取走", result);
        } else if (menu.status() == 7) {
            guide(g, "符稿异常，换一张制符案", ItemStack.EMPTY);
        } else if (menu.active() && !menu.myDraft()) {
            guide(g, "这张符要由起笔的人续画", ItemStack.EMPTY);
        } else if (menu.active() && menu.selected() != target) {
            guide(g, "先画完案上的符", icons.get(menu.selected()));
        } else if (cue.needsStele() || menu.status() == 5) {
            guide(g, cue.needsStele() ? cue.text : CraftHint.Step.AWAKEN.text, ModItems.SPIRIT_TESTING_STELE_ITEM.get().getDefaultInstance());
        } else if (menu.selected() != target && realm != 0) {
            int count = TalismanRules.get().realms().size() + 1;
            CraftCues.mark(g, realm <= count / 2 ? previousRealm : nextRealm);
            guide(g, "把符册翻到「通用」", icons.get(target));
        } else if (menu.selected() != target) {
            CraftCues.mark(g, recipes.get(target));
            guide(g, "选镇步符", icons.get(target));
        } else {
            guideDrawing(g, icons.get(target));
        }
    }

    private void guideDrawing(GuiGraphics g, ItemStack icon) {
        var rules = TalismanRules.get();
        if (!menu.active()) {
            int paper = rules.draw("paper_count") - menu.getSlot(0).getItem().getCount();
            int ink = rules.draw("ink_count") - menu.getSlot(1).getItem().getCount();
            if (paper > 0) {
                guideIngredient(g, 0, TalismanContent.PAPER.get().getDefaultInstance(),
                        s -> s.is(TalismanContent.PAPER.get()), paper, "素符纸");
                return;
            }
            if (ink > 0) {
                guideIngredient(g, 1, TalismanContent.INK.get().getDefaultInstance(),
                        s -> s.is(TalismanContent.INK.get()), ink, "朱砂灵墨");
                return;
            }
        }
        boolean low = ClientCultivationState.latest()
                .map(p -> p.currentSpiritualPower() < rules.draw("power_per_pulse")).orElse(false);
        if (low || menu.status() == 4) {
            guide(g, holding ? "灵力不足，先松开鼠标" : "等灵力恢复后再画", ItemStack.EMPTY);
        } else if (!holding) {
            CraftCues.mark(g, hold);
            guide(g, menu.active() ? "按住符纸继续画" : "在符纸上按住左键", icon);
        }
    }

    @EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
    public static final class Events {
        @SubscribeEvent
        public static void screens(RegisterMenuScreensEvent e) {
            e.register(TalismanContent.MENU.get(), TalismanScreen::new);
            e.register(TalismanContent.TRAVEL_MENU.get(), TalismanTravelScreen::new);
        }
    }
}
