package com.example.yuanxian.client.forging;

import com.example.yuanxian.client.story.ClientFirstCrafts;
import com.example.yuanxian.client.story.CraftCues;
import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.client.workstation.MachineArt.Face;
import com.example.yuanxian.client.workstation.MachineArt.Part;
import com.example.yuanxian.client.workstation.MachineControl;
import com.example.yuanxian.client.workstation.WorkstationScreen;
import com.example.yuanxian.forging.*;
import com.example.yuanxian.item.ModItems;
import com.example.yuanxian.story.craft.CraftGuidance;
import com.example.yuanxian.story.craft.FirstCraft;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.*;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;

import java.util.*;
import java.util.function.BooleanSupplier;

/**
 * Physical anvil finishing and existing equipment training. Preparation, heating and assembly have
 * dedicated stations.
 */
public final class WorkshopScreen extends WorkstationScreen<WorkshopMenu> {
    private static final Style BOOK = Style.EMPTY;
    private static final int INK = 0xFF273B35, MUTED = 0xFF605B4B, CINNABAR = 0xFF8C4031;
    private final List<MachineControl> directions = new ArrayList<>();
    private MachineControl quench, repair;

    public WorkshopScreen(WorkshopMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = WorkshopMenu.WIDTH;
        imageHeight = WorkshopMenu.HEIGHT;
    }

    private void send(int action) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    @Override
    protected void init() {
        super.init();
        directions.clear();
        quench =
                control(
                        Part.CRUCIBLE,
                        15,
                        118,
                        72,
                        19,
                        Component.literal("淬火"),
                        b -> send(WorkshopMenu.QUENCH));
        repair =
                control(
                        Part.HAMMER,
                        212,
                        115,
                        75,
                        22,
                        Component.literal("修补"),
                        b -> send(WorkshopMenu.REPAIR));
        for (int i = 1; i <= 3; i++) {
            int d = i;
            directions.add(
                    addRenderableWidget(
                            new MachineControl(
                                    leftPos + 12 + (i - 1) * 67,
                                    topPos + 84,
                                    62,
                                    16,
                                    Part.WHEEL,
                                    Component.translatable("workshop.yuanxian.path." + i),
                                    b -> send(WorkshopMenu.PATH_BASE + d),
                                    () -> menu.direction() == d)));
        }
        update();
    }

    static Tooltip repairTooltip(Map<String, Integer> costs) {
        if (costs.isEmpty()) return Tooltip.create(Component.literal("请放入受损器物。"));
        var hint = Component.literal("每次修补消耗：");
        costs.forEach((id, count) ->
                hint.append("\n").append(ForgingIngredients.description(id)).append(" ×" + count));
        return Tooltip.create(hint);
    }

    private void update() {
        quench.visible = menu.piece() != null && !menu.piece().quenched();
        repair.visible = menu.piece() == null;
        quench.active = !menu.busy() && menu.reason(WorkshopMenu.QUENCH) == 0;
        repair.active = !menu.busy() && menu.reason(WorkshopMenu.REPAIR) == 0;
        repair.setTooltip(repairTooltip(menu.costs(WorkshopMenu.REPAIR)));
        for (int i = 0; i < directions.size(); i++) {
            var b = directions.get(i);
            b.visible = menu.piece() == null && !menu.input().isEmpty();
            b.active = !menu.busy() && menu.trainingDirection(i + 1);
        }
        quench.setTooltip(Tooltip.create(Component.literal("成形完成且器坯有热度时，在相邻有水的淬火槽中淬火。")));
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        update();
    }

    @Override
    protected void renderStation(GuiGraphics g, float partial, int mx, int my) {
        int x = leftPos, y = topPos;
        casing(g, Face.IRON);
        var state =
                com.example.yuanxian.block.ModBlocks.FORGING_ANVIL
                        .get()
                        .defaultBlockState()
                        .setValue(
                                net.minecraft.world.level.block.state.properties
                                        .BlockStateProperties.LIT,
                                menu.heat() > 0);
        StationPanel.station(g, x + 16, y + 28, 63, 48, state, partial);
        MachineArt.part(g, Part.HAMMER, x + 131, y + 76, 33, false);
        MachineArt.bevel(
                g, x + 106, y + 110, 83, 4, MachineArt.WELL, MachineArt.LIGHT, MachineArt.EDGE);
        MachineArt.trough(
                g,
                x + 91,
                y + 66,
                201,
                6,
                menu.heat(),
                FoundryRules.get().heat().capacity(),
                MachineArt.HEAT);
        sockets(g);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, 12, 9, INK, false);
        var piece = menu.piece();
        boolean guiding = ClientFirstCrafts.tracking(FirstCraft.PICKAXE) && CraftGuidance.pickaxe(menu.input()) != null;
        String detail;
        if (guiding)
            detail = "成形进度 " + piece.points() + " / " + WorkshopRules.get().formingPoints(piece.recipe());
        else if (!menu.output().isEmpty())
            detail = "从右槽取走器物。";
        else if (piece == null)
            detail = menu.input().isEmpty() ? "把器坯或成品放入左槽。" : "选好方向后，关掉面板，持锤潜行右键再锻。";
        else
            detail = (CraftGuidance.needsStrikes(piece)
                            ? "成形进度 " + piece.points() + " / " + WorkshopRules.get().formingPoints(piece.recipe()) + "。"
                            : "")
                    + WorkpieceSteps.action(piece, menu.heat(), false);
        if (piece != null && !guiding) StationPanel.steps(g, font, piece, menu.heat(), 62, 9);
        var lines = font.split(Component.literal(detail), 196);
        for (int i = 0; i < Math.min(2, lines.size()); i++)
            g.drawString(font, lines.get(i), 92, 32 + i * 11, INK);
        g.drawString(font, "火候 " + menu.heat(), 236, 85, CINNABAR, false);
        if (menu.status() != 0 && menu.output().isEmpty())
            g.drawString(font, Component.translatable("workshop.yuanxian.status." + menu.status()), 12, 138, MUTED, false);
        if (!menu.input().isEmpty()) {
            var craft =
                    piece != null
                            ? WorkshopRules.get().craft(piece.recipe())
                            : WorkshopEquipment.craft(menu.input()).orElse(null);
            // 飞剑没有可以加成的攻防和耐久，不显示这一项。
            if (craft != null && !craft.flyingSword())
                g.drawString(font, "工艺 " + craftsmanship(craft) + "%", guiding ? 92 : 236, guiding ? 46 : 9, MUTED, false);
        }
    }

    private long craftsmanship(WorkshopRules.Craft craft) {
        return Math.round(FoundryEquipment.record(menu.input()).manualStrength(craft.forming_points()) * 100);
    }

    private void craftTooltip(GuiGraphics g, int mx, int my) {
        var piece = menu.piece();
        var craft = piece != null ? WorkshopRules.get().craft(piece.recipe()) : WorkshopEquipment.craft(menu.input()).orElse(null);
        if (craft == null || craft.flyingSword()) return;
        boolean guiding = ClientFirstCrafts.tracking(FirstCraft.PICKAXE) && CraftGuidance.pickaxe(menu.input()) != null;
        if (!isHovering(guiding ? 92 : 236, guiding ? 45 : 8, 60, 11, mx, my)) return;
        double strength = FoundryEquipment.record(menu.input()).manualStrength(craft.forming_points());
        var manual = FoundryRules.get().manual();
        var lines = new ArrayList<Component>();
        lines.add(Component.literal("锤子和熟练度越高、火候越足，工艺越好。"));
        if (craft.armor()) lines.add(bonus("防护", strength * manual.armor()));
        else {
            lines.add(bonus(craft.tool() ? "采掘和攻击速度" : "攻击速度", strength * manual.speed()));
            lines.add(bonus("攻击", strength * manual.attack()));
        }
        lines.add(bonus("耐久", strength * manual.durability()));
        if (!craft.armor() && !craft.tool()) lines.add(Component.literal("耗灵 -" + Math.round(strength * manual.qi_discount() * 100) + "%"));
        g.renderComponentTooltip(font, lines, mx, my);
    }

    private static Component bonus(String name, double value) {
        return Component.literal(name + " +" + Math.round(value * 100) + "%");
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        if (ClientFirstCrafts.tracking(FirstCraft.PICKAXE) && !menu.busy()) {
            var piece = CraftGuidance.pickaxe(menu.input());
            if (piece != null) guideWork(g, piece);
        }
        renderTooltip(g, mx, my);
        if (!menu.input().isEmpty()) craftTooltip(g, mx, my);
    }

    private void guideWork(GuiGraphics g, Workpiece piece) {
        if (piece.quenched()) {
            guideSlot(g, 0);
            guide(g, "取出镐坯，送到组装台", ModItems.ASSEMBLY_TABLE.get().getDefaultInstance());
        } else if (menu.heat() < CraftGuidance.requiredHeat(piece)) {
            guideSlot(g, 0);
            guide(g, "镐坯冷了，送回加热窑", ModItems.HEATING_KILN.get().getDefaultInstance());
        } else if (CraftGuidance.needsStrikes(piece)) {
            guide(g, "关掉面板，持锤潜行右键敲打镐坯", ModItems.FORGING_HAMMER.get().getDefaultInstance());
        } else if (quench.active) {
            CraftCues.mark(g, quench);
            guide(g, "点「淬火」", Items.WATER_BUCKET.getDefaultInstance());
        } else {
            guide(g, "锻器台旁要有装满水的淬火水槽", ModItems.QUENCHING_TROUGH.get().getDefaultInstance());
        }
    }

    static final class InkButton extends Button {
        private final BooleanSupplier selected;

        InkButton(
                int x,
                int y,
                int width,
                int height,
                Component text,
                OnPress press,
                BooleanSupplier selected) {
            super(x, y, width, height, text, press, DEFAULT_NARRATION);
            this.selected = selected;
        }

        @Override
        public void playDownSound(
                SoundManager manager) {} // The committed tool contact supplies the sound.

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
            int x = getX(), y = getY();
            boolean current = selected.getAsBoolean();
            int background =
                    !active
                            ? 0xFFD9D2BC
                            : current || isHoveredOrFocused() ? 0xFFCEDDC3 : 0xFFD0C4A5;
            g.fill(x, y, x + width, y + height, background);
            g.fill(x, y, x + width, y + 1, current ? 0xFF68917E : 0xFF9E8B63);
            g.fill(x, y + height - 1, x + width, y + height, 0xFF938161);
            if (current) g.fill(x, y + 2, x + 2, y + height - 2, CINNABAR);
            var font = Minecraft.getInstance().font;
            var message = getMessage();
            if (font.width(message) > width - 7)
                message =
                        Component.literal(
                                        font.getSplitter()
                                                        .plainHeadByWidth(
                                                                message.getString(),
                                                                width - 13,
                                                                BOOK)
                                                + "…")
                                .withStyle(BOOK);
            g.drawString(
                    font,
                    message,
                    x + (width - font.width(message)) / 2,
                    y + (height - 10) / 2,
                    active ? INK : 0xFF827458,
                    false);
        }
    }
}
