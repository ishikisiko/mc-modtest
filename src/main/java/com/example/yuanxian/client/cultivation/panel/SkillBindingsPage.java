package com.example.yuanxian.client.cultivation.panel;

import com.example.yuanxian.client.combat.ClientCombatKeyMappings;
import com.example.yuanxian.client.combat.ClientSkillBindings;
import com.example.yuanxian.combat.SkillBindings;
import com.example.yuanxian.combat.SkillBindingRules;
import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.definition.BasicCombat;
import com.example.yuanxian.combat.elemental.ElementalCombos;
import com.example.yuanxian.combat.network.SkillBindingPayload;
import com.example.yuanxian.cultivation.fate.ability.FateAbilityDefinition;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** 六个主动技能键和两个身法位均以服务端确认的选择为准。 */
public final class SkillBindingsPage extends PanelPage {
    private final List<PanelButton> keys=new ArrayList<>(),controls=new ArrayList<>();
    private final List<TechniqueTiles.Hit> hits=new ArrayList<>();
    private final List<PanelButton> tabs = new ArrayList<>(), defenses = new ArrayList<>();
    private PanelButton assign, hand, basicForm;
    private int page;
    private static final int SKILLS = 0, DODGE = 1, GUARD = 2;

    private static int pageOf(ResourceLocation id) {
        return switch (ClientSkillBindings.kind(id)) {
            case MOVEMENT -> DODGE;
            case GUARD -> GUARD;
            default -> SKILLS;
        };
    }

    private void open(int next) {
        page = next;
        scrollToTop = true;
        hits.clear();
        selectedTechnique = page == SKILLS ? null : ClientSkillBindings.equippedDefense(page == GUARD);
    }

    private int slot() {
        return page == SKILLS ? selectedSlot : page == GUARD ? SkillBindingPayload.GUARD : SkillBindingPayload.DODGE;
    }

    private ResourceLocation selectedTechnique,hovered;
    private int selectedSlot,px=-1,py=-1,dockX,dockY,width,dockHeight;
    private boolean visible,scrollToTop;

    public void selectTechnique(ResourceLocation id) {
        open(pageOf(id));
        selectedTechnique = id;
    }
    @Override public int topInset(){return 18;}
    @Override public boolean takeScrollToTop(){boolean value=scrollToTop;scrollToTop=false;return value;}
    @Override public int init(int x,int y,int width,int height,Consumer<AbstractWidget> widgets){
        this.width=width;dockX=x;
        keys.clear();
        controls.clear();
        tabs.clear();
        defenses.clear();
        int tabWidth = Math.min(64, (width - 158) / 3);
        for (int i = 0; i < 3; i++) {
            final int next = i;
            var tab = new PanelButton(PanelButton.Style.NAV, InkPanelTheme.JADE, x + i * tabWidth, y,
                    tabWidth - 2, 16, Component.literal(List.of("技能", "闪身", "护身").get(i)), ignored -> open(next));
            tab.setInk(true);
            tabs.add(tab);
            widgets.accept(tab);
        }
        hand = button(x + width - 155, y, 78, 16, "", this::cycleHandArt);
        basicForm = button(x + width - 74, y, 71, 16, "", this::cycleBasicForm);
        widgets.accept(hand);
        widgets.accept(basicForm);
        int columns=width>=350?6:3,rows=6/columns;
        dockHeight=15+rows*24+22;dockY=y+height-dockHeight;
        for(int i=0;i<SkillBindings.SIZE;i++){
            final int slot=i;int left=x+(i%columns)*width/columns,right=x+(i%columns+1)*width/columns-3;
            var button=button(left,dockY+14+(i/columns)*24,right-left,22,"",()->selectedSlot=slot);
            keys.add(button);widgets.accept(button);
        }
        for (int i = 0; i < 2; i++) {
            final int next = i + 1;
            int buttonWidth = rows == 1 ? width / 2 : width;
            var button = button(x + (rows == 1 ? i * buttonWidth : 0),
                    dockY + 14 + (rows == 1 ? 0 : i * 24), buttonWidth - 3, 22, "", () -> open(next));
            defenses.add(button);
            widgets.accept(button);
        }
        int controlsY=dockY+15+rows*24;
        int assignWidth=Math.max(66,width/4);
        assign=button(x,controlsY,assignWidth,19,"分配",()->{
            var c=PanelContext.capture(Minecraft.getInstance(),PanelFonts.get());
            if(selectedTechnique!=null && pageOf(selectedTechnique)==page && assignable(c,selectedTechnique))
                ClientSkillBindings.assign(slot(),selectedTechnique);
        });
        assign.setPrimary(true);widgets.accept(assign);
        int rest=width-assignWidth-4,buttonWidth=(rest-9)/4;
        controls.add(button(x+assignWidth+4,controlsY,buttonWidth,19,"清空",()->ClientSkillBindings.assign(slot(),SkillBindings.EMPTY)));
        controls.add(button(x+assignWidth+7+buttonWidth,controlsY,buttonWidth,19,"随武器",()->ClientSkillBindings.assign(slot(),SkillBindings.AUTO)));
        controls.add(button(x+assignWidth+10+buttonWidth*2,controlsY,buttonWidth,19,"默认",()->ClientSkillBindings.assign(SkillBindings.SIZE,SkillBindings.AUTO)));
        controls.add(button(x+assignWidth+13+buttonWidth*3,controlsY,buttonWidth,19,"键位",()->{
            var mc=Minecraft.getInstance();mc.setScreen(new KeyBindsScreen(mc.screen,mc.options));
        }));
        controls.forEach(widgets);return dockHeight;
    }
    private static PanelButton button(int x,int y,int w,int h,String text,Runnable action){
        var b=new PanelButton(PanelButton.Style.ACTION,InkPanelTheme.JADE,x,y,w,h,Component.literal(text),pressed->action.run());
        b.setInk(true);return b;
    }
    private void cycleHandArt() {
        var context = PanelContext.capture(Minecraft.getInstance(), PanelFonts.get());
        if (context.profile() == null) return;
        var books = ElementalCombos.learned(context.profile());
        var current = ElementalCombos.selected(context.profile(), ClientSkillBindings.handArt());
        int next = current.map(books::indexOf).orElse(-1) + 1;
        ClientSkillBindings.assign(SkillBindingPayload.HAND, next < books.size() ? books.get(next) : SkillBindings.EMPTY);
    }

    private void cycleBasicForm() {
        var context = PanelContext.capture(Minecraft.getInstance(), PanelFonts.get());
        var choices = BasicCombat.choices(context.profile());
        int current = choices.indexOf(ClientSkillBindings.basicForm());
        ClientSkillBindings.assign(SkillBindingPayload.BASIC_FORM, choices.get((current + 1) % choices.size()));
    }

    @Override public void setVisible(boolean value){
        visible=value;keys.forEach(b->b.visible=value);controls.forEach(b->b.visible=value);assign.visible=value;
        tabs.forEach(tab -> tab.visible = value);
        defenses.forEach(button -> button.visible = value && page != SKILLS);
        if (!value) {
            hand.visible = false;
            basicForm.visible = false;
        }
    }
    @Override public void refresh(PanelContext c,boolean shown){
        var bindings=ClientSkillBindings.current();boolean ready=bindings!=null&&!ClientSkillBindings.pending();
        for (int i = 0; i < tabs.size(); i++) tabs.get(i).setSelected(page == i);
        for (int i = 0; i < defenses.size(); i++) {
            boolean guard = i == 1;
            var button = defenses.get(i);
            button.visible = shown && page != SKILLS;
            button.active = button.visible && ready;
            button.setSelected(page == i + 1);
            var id = ClientSkillBindings.equippedDefense(guard);
            boolean empty = id.equals(SkillBindings.EMPTY) || id.equals(SkillBindings.AUTO);
            String name = !ready && bindings == null ? "同步中" : id.equals(SkillBindings.AUTO) ? "自动"
                    : empty ? "未装备" : TechniqueTiles.name(c, id);
            var mapping = guard ? ClientCombatKeyMappings.GUARD : ClientCombatKeyMappings.DODGE;
            String label = guard ? "护身" : "闪身";
            button.setMessage(Component.literal(label + " " + mapping.getTranslatedKeyMessage().getString() + " · " + name));
            button.setIcon(empty ? null : TechniqueTiles.icon(c, id));
        }
        basicForm.visible = shown && page == SKILLS && BasicCombat.choices(c.profile()).size() > 1;
        basicForm.active = basicForm.visible && ready;
        if (basicForm.visible) {
            String name = switch (BasicCombat.tier(c.profile(), ClientSkillBindings.basicForm())) {
                case BASIC -> "基础";
                case GOLDEN -> "外放";
                case IMMORTAL -> "通玄";
                case TRANSFORMATION -> "化神";
            };
            basicForm.setMessage(Component.literal("普攻：" + name));
        }
        hand.setX(dockX + width - (basicForm.visible ? 155 : 81));
        hand.visible = shown && page == SKILLS && c.profile() != null && !ElementalCombos.learned(c.profile()).isEmpty();
        hand.active = hand.visible && ready;
        if (hand.visible) {
            String name = ElementalCombos.selected(c.profile(),ClientSkillBindings.handArt())
                    .flatMap(ArtDefinition::find).flatMap(ArtDefinition::elementType)
                    .map(element -> Component.translatable("combat.yuanxian.elemental."+element.id()+".symbol").getString()+"法")
                    .orElse("关闭");
            hand.setMessage(Component.literal("左键：" + name));
        }
        for(int i=0;i<keys.size();i++){
            var button=keys.get(i);var key=ClientCombatKeyMappings.SKILL_KEYS.get(i);
            button.visible = shown && page == SKILLS;
            ResourceLocation id=bindings==null?SkillBindings.EMPTY:bindings.slots().get(i);
            String name=bindings==null?"同步中":id.equals(SkillBindings.EMPTY)?"空":id.equals(SkillBindings.AUTO)?"随武器":"";
            button.setMessage(Component.literal(key.getTranslatedKeyMessage().getString()+(name.isEmpty()?"":" · "+name)));
            button.setIcon(id.equals(SkillBindings.EMPTY)||id.equals(SkillBindings.AUTO)?null:TechniqueTiles.icon(c,id));
            button.setSelected(i==selectedSlot);button.active=shown&&ready;
        }
        boolean available=selectedTechnique!=null && pageOf(selectedTechnique)==page && assignable(c,selectedTechnique);
        assign.active=shown&&ready&&available;
        assign.setMessage(Component.literal(page == SKILLS
                ? "分配到 " + ClientCombatKeyMappings.SKILL_KEYS.get(selectedSlot).getTranslatedKeyMessage().getString()
                : page == GUARD ? "装备护身" : "装备闪身"));
        for(var b:controls)b.active=shown&&ready;
        controls.get(1).setMessage(Component.literal(page == SKILLS ? "随武器" : "自动"));
        controls.get(1).active = shown && ready && (page != SKILLS || selectedSlot < 2);
        controls.get(2).visible = shown && page == SKILLS;
        // Key settings never depend on a synchronized binding snapshot.
        controls.getLast().active=shown;
    }
    @Override public void pointer(int x,int y){px=x;py=y;}
    private static boolean assignable(PanelContext c,ResourceLocation id) {
        var armor = com.example.yuanxian.equipment.immortal.ArmorSetRules.skill(id);
        if (armor.isPresent()) return com.example.yuanxian.equipment.immortal.ArmorSetEquipment.eligible(
                c.minecraft().player, c.profile(), armor.get().kind(), 4);
        return c.profile()!=null&&SkillBindingRules.assignable(id,c.profile().learnedTechniques().keySet(),
                c.technique(id).orElse(null),c.fates(),c.fateDefinitions(),
                com.example.yuanxian.cultivation.observation.ObservationRules.profileRealm(c.profile()).orElse(null));
    }
    @Override public boolean mouseClicked(double x,double y,int button){
        if(button!=0)return false;
        for(var hit:hits)if(hit.contains(x,y)){selectedTechnique=hit.id();return true;}return false;
    }
    @Override public int render(GuiGraphics g,PanelContext c,int x,int y,int width,int viewport){
        hits.clear();hovered=null;
        var candidates=new java.util.HashSet<>(c.profile().learnedTechniques().keySet());
        if(com.example.yuanxian.cultivation.observation.ObservationRules.bundled().unlocked(c.profile()))
            candidates.add(com.example.yuanxian.cultivation.observation.ObservationRules.ID);
        FateAbilityDefinition.all().stream().filter(ability->ability.granted(c.fates(),c.registries()))
                .map(FateAbilityDefinition::id).forEach(candidates::add);
        for (var armor : com.example.yuanxian.equipment.immortal.ArmorSetRules.skills())
            if (assignable(c, armor.kind().source())) candidates.add(armor.kind().source());
        var learned=candidates.stream().filter(id->pageOf(id)==page && assignable(c,id))
                .sorted(Comparator.comparingInt((ResourceLocation id)->c.technique(id).map(d->d.grade()).orElse(0)).reversed()
                        .thenComparing(id->TechniqueTiles.name(c,id))).toList();
        if(selectedTechnique==null||!learned.contains(selectedTechnique))selectedTechnique=learned.isEmpty()?null:learned.getFirst();
        if(learned.isEmpty()){
            CultivationInkTheme.text(g,c.font(),page == SKILLS ? "尚无可分配的主动技能" : page == GUARD ? "尚未学会护身" : "尚未学会闪身",x+5,y+12,width-10,InkPanelTheme.MUTED);return 36;
        }
        var grid=TechniqueGridLayout.of(width,learned.size());
        for(int i=0;i<learned.size();i++){
            var hit=new TechniqueTiles.Hit(learned.get(i),x+grid.x(i),y+grid.y(i),grid.cellWidth(),TechniqueGridLayout.HEIGHT);
            hits.add(hit);boolean over=hit.contains(px,py);if(over)hovered=hit.id();
            TechniqueTiles.draw(g,c,hit,hit.id().equals(selectedTechnique),over);
        }
        return grid.height();
    }
    @Override public void renderOverlay(GuiGraphics g,PanelContext c,int mouseX,int mouseY){
        if(!visible)return;
        g.fill(dockX,dockY,dockX+width,dockY+1,InkPanelTheme.DIVIDER);
        var conflicts = page == SKILLS ? ClientSkillBindings.conflicts(selectedSlot) : List.<String>of();
        var key = page == SKILLS ? ClientCombatKeyMappings.SKILL_KEYS.get(selectedSlot)
                : page == GUARD ? ClientCombatKeyMappings.GUARD : ClientCombatKeyMappings.DODGE;
        String feedback=key.isUnbound()?"此槽尚未设置物理按键":!conflicts.isEmpty()?"按键冲突："+String.join("、",conflicts):ClientSkillBindings.feedback();
        if(!feedback.isEmpty())
            CultivationInkTheme.text(g,c.font(),feedback,dockX+2,dockY+3,width-4,conflicts.isEmpty()?InkPanelTheme.MUTED:InkPanelTheme.RED);
        var bindings=ClientSkillBindings.current();
        if (page != SKILLS) {
            for (int i = 0; i < defenses.size(); i++) {
                if (!defenses.get(i).isMouseOver(mouseX, mouseY)) continue;
                var id = ClientSkillBindings.equippedDefense(i == 1);
                if (!id.equals(SkillBindings.AUTO) && !id.equals(SkillBindings.EMPTY))
                    TechniqueTiles.tooltip(g, c, id, mouseX, mouseY);
                return;
            }
        }
        if(bindings!=null && page == SKILLS)for(int i=0;i<keys.size();i++){
            var button=keys.get(i);var id=bindings.slots().get(i);
            if(!id.equals(SkillBindings.EMPTY)&&!id.equals(SkillBindings.AUTO)){
                var p=TechniqueTiles.palette(c,id);g.fill(button.getX()+1,button.getY()+button.getHeight()-2,button.getX()+button.getWidth()-1,button.getY()+button.getHeight()-1,p.color());
            }
            if(button.isMouseOver(mouseX,mouseY)){
                if (!id.equals(SkillBindings.EMPTY) && !id.equals(SkillBindings.AUTO)
                        && ClientSkillBindings.conflicts(i).isEmpty()
                        && TechniquePreview.show(g, List.of(id), mouseX, mouseY)) return;
                String name=id.equals(SkillBindings.EMPTY)?"空槽":id.equals(SkillBindings.AUTO)?"跟随所持武器":TechniqueTiles.name(c,id);
                var errors=ClientSkillBindings.conflicts(i);
                g.renderTooltip(c.font(),Component.literal(name+(errors.isEmpty()?"":"；冲突："+String.join("、",errors))),mouseX,mouseY);
                return;
            }
        }
        if (hand.visible && hand.isMouseOver(mouseX,mouseY)) {
            g.renderTooltip(c.font(),Component.literal("点击切换或关闭掐诀。空手或持法器时按住左键连招。"),mouseX,mouseY);
        } else if (hovered != null) TechniqueTiles.tooltip(g, c, hovered, mouseX, mouseY);
    }
}
