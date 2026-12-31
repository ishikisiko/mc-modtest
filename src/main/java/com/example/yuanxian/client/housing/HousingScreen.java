package com.example.yuanxian.client.housing;

import com.example.yuanxian.housing.*;
import com.example.yuanxian.housing.HousingIntent.Action;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

/** 洞天管家的选房、离岛运转与回程共用服务端的一次报价；平面取自实际施工单。 */
public final class HousingScreen extends Screen {
    private final List<HousingTemplates.Info> houses = HousingTemplates.players();
    private HousingOffer offer;
    private int selected, turn, x, z, left, top, panelWidth, panelHeight, listWidth;
    private int cut = 3;
    private boolean waiting;
    private Map<Long, Integer> plan = Map.of();

    HousingScreen(HousingOffer offer) {
        super(Component.literal("洞天住宅"));
        this.offer = offer;
        center();
        restorePlacement();
    }

    public void update(HousingOffer value) {
        offer = value;
        waiting = false;
        restorePlacement();
        rebuildWidgets();
    }

    private void restorePlacement() {
        if (offer.currentHouse().isEmpty()) return;
        for (int i = 0; i < houses.size(); i++) {
            if (!houses.get(i).id().equals(offer.currentHouse())) continue;
            selected = i;
            turn = offer.currentTurn();
            x = offer.currentX();
            z = offer.currentZ();
            clamp();
            return;
        }
    }

    private HousingTemplates.Info selected() { return houses.get(selected); }
    private int houseWidth() { return turn % 2 == 0 ? selected().width() : selected().depth(); }
    private int houseDepth() { return turn % 2 == 0 ? selected().depth() : selected().width(); }
    private void center() {
        x = (offer.width() - houseWidth()) / 2;
        z = offer.defaultZ();
        clamp();
    }
    private void clamp() {
        x = Math.max(0, Math.min(offer.width() - houseWidth(), x));
        z = Math.max(offer.padEndZ(), Math.min(offer.depth() - houseDepth(), z));
    }

    private Button button(String label, int px, int py, int w, boolean enabled, Runnable action) {
        var button = Button.builder(Component.literal(label), b -> action.run()).bounds(px, py, w, 20).build();
        button.active = enabled && !waiting;
        return addRenderableWidget(button);
    }

    @Override protected void init() {
        panelWidth = Math.min(width - 12, 548);
        panelHeight = Math.min(height - 12, 336);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        listWidth = Math.clamp(panelWidth * 3 / 10, 112, 148);
        var operation = offer.operation();
        String label = switch (operation) {
            case OFF -> "离岛后继续运转：关";
            case ON -> "离岛后继续运转：开";
            case QUEUED -> "离岛运转：排队中";
            case DISABLED -> "离岛运转：已禁用";
            case SUSPENDED -> "离岛运转：已暂停";
        };
        String hint = switch (operation) {
            case QUEUED -> "服主设置的名额已满，有空位时会自动开启。点击取消排队。";
            case DISABLED -> "服主已停用离岛运转。";
            case SUSPENDED -> "服主已暂停离岛运转。点击可关闭自己的开关。";
            default -> "开启后，岛中央 " + offer.width() + "×" + offer.depth()
                    + " 格平地上的药材和炉子在你下线后也会继续运转，直到你关闭开关或世界停止运行。";
        };
        button(label, left + panelWidth - 116, top + 5, 108, operation != HousingOffer.Operation.DISABLED,
                () -> submit(operation.requested() ? Action.DISABLE_TICKING : Action.ENABLE_TICKING))
                .setTooltip(Tooltip.create(Component.literal(hint)));
        boolean editable = offer.status().equals("empty");
        for (int i = 0; i < houses.size(); i++) {
            final int index = i;
            var info = houses.get(i);
            button(info.name() + " " + info.width() + "×" + info.depth(), left + 8, top + 29 + i * 22,
                    listWidth, editable, () -> {
                        selected = index;
                        turn = 0;
                        center();
                        refreshPlan();
                    });
        }
        int rx = left + listWidth + 20, controls = top + panelHeight - 70;
        button("旋转 90°", rx, controls, 66, editable, () -> {
            turn = (turn + 1) % 4;
            clamp();
        });
        button("居中", rx + 70, controls, 42, editable, this::center);
        button("楼层", rx + 116, controls, 42, true, () -> {
            cut = cut == 3 ? 9 : 3;
            refreshPlan();
        });
        int row = controls + 22;
        String[] arrows = {"←", "→", "↑", "↓"};
        for (int i = 0; i < arrows.length; i++) {
            final int direction = i;
            button(arrows[i], rx + i * 24, row, 22, editable, () -> {
                switch (direction) {
                    case 0 -> x--;
                    case 1 -> x++;
                    case 2 -> z--;
                    case 3 -> z++;
                }
                clamp();
            });
        }
        boolean resume = offer.status().equals("blocked");
        button(resume ? "继续施工" : "确认建造", rx + 100, row, panelWidth - listWidth - 128,
                editable || resume, () -> submit(Action.BUILD));
        button(offer.hasReturn() ? "返回来处" : "回主世界", left + 8, top + panelHeight - 27, listWidth - 44,
                true, () -> submit(Action.LEAVE));
        button("关闭", left + listWidth - 32, top + panelHeight - 27, 40, true, this::onClose);
        refreshPlan();
    }

    private void submit(Action action) {
        if (waiting) return;
        waiting = true;
        PacketDistributor.sendToServer(action == Action.BUILD
                ? new HousingIntent(offer.nonce(), action, selected().id(), turn, x, z)
                : new HousingIntent(offer.nonce(), action));
        if (action == Action.LEAVE) onClose();
        else rebuildWidgets();
    }

    private void refreshPlan() {
        var template = HousingTemplates.get(selected().id());
        Map<Long, Integer> colors = new HashMap<>(), levels = new HashMap<>();
        for (var entry : template.blocks().entrySet()) {
            var p = entry.getKey();
            if (p.getY() > cut || p.getY() < -1) continue;
            long key = ((long) p.getX() << 32) | (p.getZ() & 0xffffffffL);
            if (levels.getOrDefault(key, -3) > p.getY()) continue;
            String id = BuiltInRegistries.BLOCK.getKey(entry.getValue().getBlock()).getPath();
            int color = id.contains("water") ? 0xff568d99
                    : id.contains("leaves") || id.contains("grass") || id.contains("bamboo") ? 0xff66865d
                    : id.contains("bed") ? 0xffa85649
                    : id.contains("plank") || id.contains("log") || id.contains("door") ? 0xff92704d
                    : id.contains("calcite") || id.contains("wall") || id.contains("sandstone") ? 0xffdbd1b5 : 0xffa39d88;
            colors.put(key, color);
            levels.put(key, p.getY());
        }
        plan = colors;
    }

    private void map(GuiGraphics g, int ox, int oz, int size) {
        double scale = Math.min((double) size / offer.width(), (double) size / offer.depth());
        int pw = (int) Math.ceil(offer.width() * scale), pd = (int) Math.ceil(offer.depth() * scale);
        g.fill(ox - 1, oz - 1, ox + pw + 1, oz + pd + 1, 0xff776c57);
        g.fill(ox, oz, ox + pw, oz + pd, 0xff94a17b);
        g.fill(ox + (int) (offer.padX() * scale), oz + (int) (offer.padZ() * scale),
                ox + (int) (offer.padEndX() * scale), oz + (int) (offer.padEndZ() * scale), 0xffeae6d9);
        for (var tile : plan.entrySet()) {
            int bx = (int) (tile.getKey() >> 32), bz = (int) (long) tile.getKey();
            var p = HousingTemplates.rotate(new BlockPos(bx, 0, bz), selected().width(), selected().depth(), turn);
            int a = (int) Math.floor((p.getX() + x) * scale), b = (int) Math.floor((p.getZ() + z) * scale);
            int c = (int) Math.ceil((p.getX() + x + 1) * scale), d = (int) Math.ceil((p.getZ() + z + 1) * scale);
            g.fill(ox + a, oz + b, ox + c, oz + d, tile.getValue());
        }
        var entry = HousingTemplates.rotate(selected().entry(), selected().width(), selected().depth(), turn);
        int ex = ox + (int) ((entry.getX() + x + .5) * scale), ez = oz + (int) ((entry.getZ() + z + .5) * scale);
        g.fill(ex - 2, ez - 2, ex + 3, ez + 3, 0xffd67a25);
    }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        super.renderBackground(g, mx, my, delta);
        int right = left + panelWidth, bottom = top + panelHeight;
        g.fill(left, top, right, bottom, 0xf224292b);
        g.fill(left + 2, top + 2, right - 2, bottom - 2, 0xffe8dfc8);
        g.drawString(font, title, left + 10, top + 10, 0xff302d28, false);
        int rx = left + listWidth + 20, oz = top + 44;
        int column = (panelWidth - listWidth - 42) / 2;
        int previewX = rx + column + 12;
        int size = Math.min(column, panelHeight - 136);
        g.drawString(font, selected().name(), rx, top + 10, 0xff302d28, false);
        g.drawString(font, cut == 3 ? "一层平面" : "上层平面", rx, top + 29, 0xff302d28, false);
        g.drawString(font, "立体预览", previewX, top + 29, 0xff302d28, false);
        g.fill(previewX - 1, oz - 1, previewX + size + 1, oz + size + 1, 0xff776c57);
        var preview = ResourceLocation.fromNamespaceAndPath("yuanxian", "textures/gui/housing/" + selected().id() + ".png");
        g.blit(preview, previewX, oz, size, size, 0, 0, 256, 256, 256, 256);
        map(g, rx, oz, size);
        g.drawString(font, "白色为石坪，橙色为入口", rx, oz + size + 5, 0xff554c3c, false);
        g.fill(left + 5, top + 29 + selected * 22, left + 8, top + 49 + selected * 22, 0xff9b542c);
        String status = switch (offer.status()) {
            case "empty" -> offer.buildCost() == 0 ? "建房免费" : "建房需 " + offer.buildCost() + " 枚" + Component.translatable(offer.currency()).getString();
            case "preparing" -> "正在检查施工范围";
            case "building" -> "正在施工";
            case "built" -> "住宅已建好，可自由改建";
            case "blocked" -> "施工暂停，续建不收费";
            default -> "";
        };
        g.drawWordWrap(font, Component.literal(status), left + 10, top + 166, listWidth - 4, 0xff433c32);
        if (panelHeight >= 280)
            g.drawWordWrap(font, Component.literal(selected().description()), left + 10, top + 194, listWidth - 4, 0xff635b4b);
        if (!offer.message().isEmpty()) {
            var lines = font.split(Component.literal(offer.message()), panelWidth - listWidth - 32);
            for (int i = 0; i < Math.min(2, lines.size()); i++)
                g.drawString(font, lines.get(i), rx, bottom - 23 + i * 10, 0xff6c3d28, false);
        }
    }

    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        if (!offer.message().isEmpty() && mx >= left + listWidth + 20 && my >= top + panelHeight - 23)
            g.renderTooltip(font, Component.literal(offer.message()), mx, my);
    }
    @Override public boolean isPauseScreen() { return false; }
}
