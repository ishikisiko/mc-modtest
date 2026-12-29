package com.example.yuanxian.client.landmark;

import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.client.workstation.MachineArt.Face;
import com.example.yuanxian.client.workstation.MachineArt.Part;
import com.example.yuanxian.client.workstation.MachineControl;
import com.example.yuanxian.client.workstation.WorkstationScreen;
import com.example.yuanxian.entity.flight.SwordTier;
import com.example.yuanxian.worldplan.landmark.LandmarkKind;
import com.example.yuanxian.worldplan.landmark.LandmarkMenu;
import com.example.yuanxian.worldplan.landmark.LandmarkProblem;
import com.example.yuanxian.worldplan.landmark.LandmarkRecipes;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class LandmarkScreen extends WorkstationScreen<LandmarkMenu> {
    private static final int RESULT_X = 202, RESULT_Y = 46;
    private MachineControl confirm;
    private LandmarkRecipes.Quote preview;
    private List<MachineControl> options = List.of();

    static AbstractContainerScreen<LandmarkMenu> create(LandmarkMenu menu, Inventory inventory, Component title) {
        return menu.kind() == LandmarkKind.ZHONGZHOU ? new ArmillaryScreen(menu,inventory,title)
                : new LandmarkScreen(menu,inventory,title);
    }

    private LandmarkScreen(LandmarkMenu menu, Inventory inventory, Component title) {
        super(menu,inventory,title);
        imageWidth = 248;
        imageHeight = 213;
    }

    @Override protected void init() {
        super.init();
        if (menu.kind() == LandmarkKind.MOYU) {
            options = List.of(option(28,false,"洗去专长",Part.RUNE), option(51,true,"洗去辅助火",Part.FIRE));
        }
        String action = menu.waiting() ? "取回" : switch (menu.kind()) {
            case LINGYUE -> "换取残卷";
            case BEIYUAN -> "开始合煨";
            case NANJIANG -> "开始温润";
            case MOYU -> "引地火";
            default -> throw new IllegalStateException();
        };
        Part part = switch (menu.kind()) {
            case LINGYUE -> Part.BOOK;
            case BEIYUAN -> Part.POT;
            case NANJIANG -> Part.RETORT;
            default -> Part.CRUCIBLE;
        };
        confirm = control(part,147,91,85,21,Component.literal(action),button -> click(LandmarkMenu.SUBMIT));
    }

    private MachineControl option(int y, boolean fire, String label, Part icon) {
        return addRenderableWidget(new MachineControl(leftPos+59,topPos+y,91,20,icon,Component.literal(label),
                button -> click(fire ? LandmarkMenu.WASH_FIRE : LandmarkMenu.WASH_TRAIT),() -> menu.washFire() == fire));
    }

    private void click(int button) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId,button);
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        preview = menu.quote();
        confirm.active = preview.valid() && menu.remaining() == 0;
        // 飞剑只有祭炼一样可洗，不必选洗哪种。
        for (var option : options) option.visible = !sword();
        super.render(g,mouseX,mouseY,partial);
        if (!preview.result().isEmpty() && isHovering(RESULT_X,RESULT_Y,16,16,mouseX,mouseY))
            g.renderTooltip(font,preview.result(),mouseX,mouseY);
        else renderTooltip(g,mouseX,mouseY);
    }

    @Override protected void renderStation(GuiGraphics g, float partial, int mouseX, int mouseY) {
        Face face = switch (menu.kind()) {
            case LINGYUE -> Face.BRONZE;
            case BEIYUAN -> Face.CLAY;
            case NANJIANG -> Face.WOOD;
            default -> Face.SLATE;
        };
        casing(g,face);
        MachineArt.face(g,Face.PAPER,leftPos+8,topPos+24,232,64);
        MachineArt.face(g,Face.PAPER,leftPos+143,topPos+89,93,25);
        MachineArt.socket(g,leftPos+RESULT_X,topPos+RESULT_Y);
        if (menu.waiting()) {
            MachineArt.trough(g,leftPos+21,topPos+50,142,7,preview.duration()-menu.remaining(),
                    preview.duration(),menu.kind() == LandmarkKind.BEIYUAN ? MachineArt.HEAT : 0xff478764);
        } else {
            if (menu.kind() == LandmarkKind.MOYU && !sword()) {
                int y = topPos + (menu.washFire() ? 51 : 28);
                g.fill(leftPos+57,y,leftPos+151,y+20,0x254e8867);
                g.renderOutline(leftPos+57,y,94,20,0xff467959);
            }
            sockets(g);
            if (menu.kind() == LandmarkKind.BEIYUAN && !menu.getSlot(2).hasItem())
                ingredientHint(g,menu.getSlot(2),new ItemStack(Items.CHARCOAL),0x8fe9dfc2);
        }
        if (!preview.result().isEmpty()) g.renderFakeItem(preview.result(),leftPos+RESULT_X,topPos+RESULT_Y);
    }

    @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font,title,12,8,MachineArt.INK,false);
        centered(g,menu.waiting() ? "成品" : "结果",RESULT_X+8,30);
        if (menu.waiting()) {
            String action = menu.kind() == LandmarkKind.BEIYUAN ? "合煨" : "温润";
            String state = menu.remaining() == 0 ? "可以取回了" : action+"还需 "+(menu.remaining()+19)/20+" 秒";
            g.drawString(font,state,21,32,MachineArt.INK,false);
        } else {
            switch (menu.kind()) {
                case LINGYUE -> {
                    centered(g,"多余残卷",48,30);
                    centered(g,"引样（保留）",119,30);
                }
                case BEIYUAN -> {
                    centered(g,"灵膳",48,30);
                    centered(g,"木炭或煤炭",119,30);
                }
                case NANJIANG -> centered(g,"同种同品质丹药",64,30);
                case MOYU -> {
                    centered(g,"装备",32,30);
                    if (sword()) centered(g,"洗去全部祭炼",105,50);
                }
                default -> { }
            }
            centered(g,"→",170,49);
        }
        String feedback = menu.problem() == LandmarkProblem.NONE ? preview.problem() : menu.problem().message;
        if (!feedback.isEmpty()) g.drawString(font,feedback,16,74,0xff8a4329,false);
        else if (!preview.result().isEmpty()) {
            var name = preview.result().getHoverName();
            g.drawString(font,font.plainSubstrByWidth(name.getString(),215),16,74,MachineArt.INK,false);
        }
        if (preview.price() > 0) g.drawString(font,"下品灵石 × "+preview.price(),14,97,MachineArt.INK,false);
        else if (preview.duration() > 0 && !menu.waiting())
            g.drawString(font,"用时 "+(preview.duration()+19)/20+" 秒",14,97,MachineArt.INK,false);
    }

    private boolean sword() {
        return menu.kind() == LandmarkKind.MOYU && !menu.waiting() && SwordTier.of(menu.getSlot(0).getItem()) != null;
    }

    private void centered(GuiGraphics g, String text, int x, int y) {
        g.drawString(font,text,x-font.width(text)/2,y,MachineArt.MUTED,false);
    }
}
