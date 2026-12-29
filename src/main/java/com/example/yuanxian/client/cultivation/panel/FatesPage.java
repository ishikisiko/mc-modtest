package com.example.yuanxian.client.cultivation.panel;

import com.example.yuanxian.aptitude.AptitudeRules;
import com.example.yuanxian.aptitude.FateAptitudes;
import com.example.yuanxian.client.combat.ClientMartialFates;
import com.example.yuanxian.client.cultivation.ClientCultivationState;
import com.example.yuanxian.cultivation.fate.FatePointGrant;
import com.example.yuanxian.cultivation.fate.FateReworkRules;
import com.example.yuanxian.cultivation.fate.MartialFate;
import com.example.yuanxian.cultivation.fate.MartialLegacy.Form;
import com.example.yuanxian.cultivation.fate.MartialNetwork;
import com.example.yuanxian.cultivation.fate.MartialRuntime;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

/** Confirmed fates as compact paper cards; full effects remain in the hover layer. */
public final class FatesPage extends PanelPage {
    private PanelButton resume;
    private final java.util.EnumMap<Form, PanelButton> forms = new java.util.EnumMap<>(Form.class);
    @Override public int init(int x, int y, int width, int height,
            java.util.function.Consumer<net.minecraft.client.gui.components.AbstractWidget> widgets) {
        resume = new PanelButton(PanelButton.Style.ACTION, PanelTheme.JADE, x, y + height - 18, width, 18,
                Component.literal("选择天命"), b -> com.example.yuanxian.client.cultivation.ClientCultivationIntentSender
                        .send(com.example.yuanxian.cultivation.network.MeditationIntentAction.RESUME_FATES));
        resume.setInk(true);
        widgets.accept(resume);
        int slot = (width + 4) / Form.values().length;
        for (var form : Form.values()) {
            var button = new PanelButton(PanelButton.Style.NAV, PanelTheme.JADE,
                    x + form.ordinal() * slot, y + height - 18, slot - 4, 18, Component.literal(form.title),
                    b -> PacketDistributor.sendToServer(new MartialNetwork.Select(form)));
            button.setInk(true);
            button.setIcon(ClientMartialFates.formIcon(form));
            forms.put(form, button);
            widgets.accept(button);
        }
        return 22;
    }
    @Override public int dockHeight(int height) { return resume.visible || forms.get(Form.WOLF).visible ? height : 0; }
    @Override public void refresh(PanelContext c, boolean visible) {
        resume.visible = visible && c.profile() != null && c.profile().awakened() && !c.fates().confirmed();
        var state = ClientMartialFates.local();
        for (var entry : forms.entrySet()) {
            var form = entry.getKey();
            var button = entry.getValue();
            button.visible = visible && c.fates().confirmed() && state != null && state.forms() != 0;
            if (!button.visible) continue;
            boolean known = form.known(state.forms());
            if (button.getTooltip() == null || button.active != known) {
                button.setTooltip(Tooltip.create(Component.literal(known ? form.effect : form.requirement)));
            }
            button.active = known;
            button.setSelected(form == state.selected());
        }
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
            CultivationInkTheme.centered(g,c.font(),"未选择天命",x,y+14,width,false,InkPanelTheme.MUTED);
            return 34;
        }
        int end = 0;
        var definitions = c.fateDefinitions();
        for (String id : c.fates().selected()) {
            var def = definitions.get(id);
            boolean active = def != null && c.profile() != null && def.active(c.profile().spiritualRoot());
            int top = y + end, textWidth = Math.max(1, width - 62);
            var description = active ? Component.translatable(def.descriptionKey()) : c.unavailable(ResourceLocation.parse(id));
            var lines = c.font().split(description, textWidth);
            int cardHeight = Math.max(54, 31 + lines.size() * 11);
            int color = active ? FatePresentation.color(def.tier()) : InkPanelTheme.RED;
            g.fill(x, top, x + width, top + cardHeight, InkPanelTheme.CARD);
            g.renderOutline(x, top, width, cardHeight, InkPanelTheme.CARD_BORDER);
            g.fill(x + 1, top + 1, x + 4, top + cardHeight - 1, color);
            var icon = PanelAssets.navigation("fates");
            if (MartialFate.GENERAL.id.toString().equals(id)) icon = ClientMartialFates.skillIcon(MartialRuntime.MUSTER, icon);
            if (MartialFate.BEAST.id.toString().equals(id)) icon = ClientMartialFates.skillIcon(MartialRuntime.TRUE_FORM, icon);
            PanelAssets.draw(g, icon, x + 9, top + (cardHeight - 38) / 2, 38);
            CultivationInkTheme.text(g, c.font(), def == null ? id : c.text(def.translationKey()),
                    x + 54, top + 8, textWidth, InkPanelTheme.TEXT);
            for (int row = 0; row < lines.size(); row++)
                g.drawString(c.font(), lines.get(row), x + 54, top + 24 + row * 11, InkPanelTheme.MUTED, false);
            if (active && px >= x && px < x + width && py >= top && py < top + cardHeight)
                hovered = FatePresentation.description(def);
            end += cardHeight + 6;
        }
        var snapshot = ClientCultivationState.snapshot();
        if (snapshot.isPresent()) {
            var bonuses = new ArrayList<String>();
            for (var key : AptitudeRules.get().ids()) {
                long points = FatePointGrant.credited(snapshot.get().aptitudes(), key);
                if (points > 0) bonuses.add(c.text("fate.yuanxian.effect." + key + FateAptitudes.SUFFIX) + " +" + points);
            }
            if (!bonuses.isEmpty()) {
                for (var row : c.font().split(Component.literal(String.join("、", bonuses)), width - 6)) {
                    g.drawString(c.font(), row, x + 3, y + end, InkPanelTheme.JADE, false);
                    end += 11;
                }
                end += 4;
            }
        }
        var state = ClientMartialFates.local();
        if (state != null && state.banner()) {
            var names = new ArrayList<String>();
            var stages = FateReworkRules.get().stages();
            for (int i = 0; i < stages.size(); i++) {
                if ((state.stages() & (1 << i)) != 0)
                    names.add(c.text("cultivation.realm.yuanxian." + stages.get(i).realm().getPath()));
            }
            var line = names.isEmpty() ? "点将幡尚未留下战影。" : "点将幡中的战影：" + String.join("、", names);
            for (var row : c.font().split(Component.literal(line), width - 6)) {
                g.drawString(c.font(), row, x + 3, y + end, InkPanelTheme.TEXT, false);
                end += 11;
            }
            end += 3;
        }
        if (state != null && state.forms() != 0) {
            for (var form : Form.values()) {
                boolean known = form.known(state.forms());
                String line = (form == state.selected() ? "已装备" : "") + form.title + "：" + (known ? form.effect : form.requirement);
                for (var row : c.font().split(Component.literal(line), width - 6)) {
                    g.drawString(c.font(), row, x + 3, y + end, known ? InkPanelTheme.TEXT : InkPanelTheme.MUTED, false);
                    end += 11;
                }
                end += 3;
            }
        }
        String school = snapshot.map(p -> p.schoolInsight().school()).orElse("");
        if(!school.isEmpty()) {
            var def=com.example.yuanxian.cultivation.data.ModCultivationRegistries.school(c.registries(),ResourceLocation.parse(school));
            Component name=def.map(d -> Component.translatable(d.translationKey())).orElse(Component.literal(school));
            for(var row:c.font().split(Component.translatable("fate.yuanxian.school_selected",name),width-6)) {
                g.drawString(c.font(),row,x+3,y+end,InkPanelTheme.TEXT,false);end+=11;
            }
            end+=3;
        }
        if (c.fates().confirmed() && c.fates().selected().contains("yuanxian:everlasting_embryo")) {
            var value = snapshot.orElseThrow().everlasting();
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
        var window = c.minecraft().getWindow();
        FatePresentation.tooltip(g, c.font(), hovered, x, y, window.getGuiScaledWidth(), window.getGuiScaledHeight());
    }
}
