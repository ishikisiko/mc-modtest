package com.example.yuanxian.client.cultivation.panel;

import com.example.yuanxian.cultivation.fate.FateDefinition;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Confirmed fates as compact paper cards; full effects remain in the hover layer. */
public final class FatesPage extends PanelPage {
    private PanelButton resume;
    @Override public int init(int x, int y, int width, int height,
            java.util.function.Consumer<net.minecraft.client.gui.components.AbstractWidget> widgets) {
        resume = new PanelButton(PanelButton.Style.ACTION, PanelTheme.JADE, x, y + height - 18, width, 18,
                Component.literal("选择先天气运"), b -> com.example.yuanxian.client.cultivation.ClientCultivationIntentSender
                        .send(com.example.yuanxian.cultivation.network.MeditationIntentAction.RESUME_FATES));
        resume.setInk(true);
        widgets.accept(resume);
        return 22;
    }
    @Override public int dockHeight(int height) { return resume.visible ? height : 0; }
    @Override public void refresh(PanelContext c, boolean visible) {
        resume.visible = visible && c.profile() != null && c.profile().awakened() && !c.fates().confirmed();
    }
    private int px=-1,py=-1;
    private List<Component> hovered=List.of();
    private static String half(double value) { return value == Math.rint(value) ? String.format(java.util.Locale.ROOT,"%.0f",value) : String.format(java.util.Locale.ROOT,"%.1f",value); }
    @Override public void pointer(int x,int y){px=x;py=y;}
    @Override public int render(GuiGraphics g,PanelContext c,int x,int y,int width,int viewport){
        hovered=List.of();
        if(!c.fates().confirmed()){
            PanelAssets.draw(g,PanelAssets.navigation("fates"),x+(width-48)/2,y+10,48);
            if (!resume.visible) CultivationInkTheme.centered(g,c.font(),c.text("awakening.yuanxian.visit_stele"),x,y+68,width,false,InkPanelTheme.MUTED);
            return 90;
        }
        if (c.fates().selected().isEmpty()) {
            CultivationInkTheme.centered(g,c.font(),"未选择先天气运",x,y+14,width,false,InkPanelTheme.MUTED);
            return 34;
        }
        List<String> selected=new ArrayList<>(c.fates().selected());
        int columns=width>=330?3:1,gap=7,cardWidth=(width-(columns-1)*gap)/columns,cardHeight=126;
        for(int i=0;i<selected.size();i++){
            String id=selected.get(i);FateDefinition def=c.fateDefinitions().get(id);
            int left=x+(i%columns)*(cardWidth+gap),top=y+(i/columns)*(cardHeight+gap);
            int color=def==null?InkPanelTheme.RED:FatePresentation.color(def.tier());
            g.fill(left,top,left+cardWidth,top+cardHeight,InkPanelTheme.CARD);
            g.renderOutline(left,top,cardWidth,cardHeight,InkPanelTheme.CARD_BORDER);
            g.fill(left+1,top,left+cardWidth-1,top+3,color);
            PanelAssets.draw(g,PanelAssets.navigation("fates"),left+(cardWidth-38)/2,top+12,38);
            if(def==null||c.profile()==null||!def.active(c.profile().spiritualRoot())){
                CultivationInkTheme.text(g,c.font(),c.unavailable(ResourceLocation.parse(id)).getString(),left+6,top+60,cardWidth-12,InkPanelTheme.MUTED);
                continue;
            }
            CultivationInkTheme.centered(g,c.font(),c.text(def.translationKey()),left+4,top+57,cardWidth-8,false,InkPanelTheme.TEXT);
            var lines=c.font().split(Component.translatable(def.descriptionKey()),cardWidth-16);
            for(int row=0;row<Math.min(3,lines.size());row++)g.drawString(c.font(),lines.get(row),left+8,top+76+row*11,InkPanelTheme.MUTED,false);
            if(px>=left&&px<left+cardWidth&&py>=top&&py<top+cardHeight)hovered=FatePresentation.description(def);
        }
        int end=((selected.size()+columns-1)/columns)*(cardHeight+gap);
        String school=com.example.yuanxian.client.cultivation.ClientCultivationState.snapshot()
                .map(p -> p.schoolInsight().school()).orElse("");
        if(!school.isEmpty()) {
            var def=com.example.yuanxian.cultivation.data.ModCultivationRegistries.school(c.registries(),ResourceLocation.parse(school));
            Component name=def.map(d -> Component.translatable(d.translationKey())).orElse(Component.literal(school));
            for(var row:c.font().split(Component.translatable("fate.yuanxian.school_selected",name),width-6)) {
                g.drawString(c.font(),row,x+3,y+end,InkPanelTheme.TEXT,false);end+=11;
            }
            end+=3;
        }
        if (c.fates().confirmed() && c.fates().selected().contains("yuanxian:everlasting_embryo")) {
            var value = com.example.yuanxian.client.cultivation.ClientCultivationState.snapshot().orElseThrow().everlasting();
            var rules = com.example.yuanxian.cultivation.fate.EverlastingRules.get();
            var annual = c.profile() == null ? com.example.yuanxian.cultivation.fate.EverlastingRules.Annual.ZERO
                    : rules.at(c.profile().realmId().toString());
            for (String line : List.of(
                    "长生累计：生命上限 +" + half(value.health().points(rules.creditStep()))
                            + "，肉身防御 +" + half(value.defense().points(rules.creditStep()))
                            + "，自身攻击 +" + half(value.attack().points(rules.creditStep())),
                    annual.empty() ? "凡人阶段只延长寿元，进入炼气后开始成长。"
                            : "当前每年：生命 +" + half(annual.health() * rules.creditStep())
                            + "，肉身防御 +" + half(annual.defense() * rules.creditStep())
                            + "，自身攻击 +" + half(annual.attack() * rules.creditStep()),
                    "各项攒满 " + half(rules.creditStep()) + " 点入账，未满进度在死亡与退出后保留。")) {
                for (var row : c.font().split(Component.literal(line),width-6)) {
                    g.drawString(c.font(),row,x+3,y+end,InkPanelTheme.TEXT,false); end += 11;
                }
                end += 3;
            }
        }
        var phoenix=com.example.yuanxian.client.cultivation.ClientSpiritBodies.phoenix();
        if(phoenix!=null) {
            int pad=InkPanelTheme.CARD_PADDING,top=y+end;
            int height=InkPanelTheme.CARD_TITLE_HEIGHT+1+InkPanelTheme.METER_HEIGHT+phoenix.notes().size()*11+4;
            InkPanelTheme.card(g,c.font(),x,top,width,height,Component.translatable("fate.yuanxian.phoenix_body"));
            int row=top+InkPanelTheme.CARD_TITLE_HEIGHT+1;
            InkPanelTheme.meter(g,c.font(),phoenix.label(),phoenix.value(),x+pad,row,width-pad*2,phoenix.fraction(),0xFFE39A4E,0xFFB4532B);
            row+=InkPanelTheme.METER_HEIGHT;
            for(String note:phoenix.notes()) {
                g.drawString(c.font(),InkPanelTheme.fit(c.font(),note,width-pad*2),x+pad,row,InkPanelTheme.MUTED,false);row+=11;
            }
            end+=height+4;
        }
        for(var line:com.example.yuanxian.client.cultivation.ClientSpiritBodies.details()) {
            for(var row:c.font().split(line,width-6)) { g.drawString(c.font(),row,x+3,y+end,InkPanelTheme.TEXT,false);end+=11; }
            end+=3;
        }
        return end;
    }
    @Override public void renderOverlay(GuiGraphics g,PanelContext c,int x,int y){
        if(!hovered.isEmpty())g.renderComponentTooltip(c.font(),hovered,x,y);
    }
}
