package com.example.yuanxian.client.commerce;

import com.example.yuanxian.sim.runtime.commerce.*;
import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.client.workstation.WorkstationScreen;
import com.example.yuanxian.sim.commerce.ProductionOrders;
import com.example.yuanxian.sim.commerce.SupplyRules;
import com.example.yuanxian.sim.runtime.economy.EconomyMenu;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Shared buy/sell view. Only bounded quantity intentions leave the client. */
public final class CommerceScreen extends WorkstationScreen<CommerceMenu> {
    private static final String KEY="screen.yuanxian.commerce.";
    private static final int ROW_Y=60,ROWS=3;
    private final List<Button> actions=new ArrayList<>();
    private List<Integer> visibleOffers=List.of();
    private int page,pending=-1;
    private boolean selling, ordering, special;
    private Button orderTab, supplyTab;
    private final int[] choices = new int[ProductionOrders.MAX_ORDERS];
    private final List<Button> chooseGoods = new ArrayList<>();
    private Button previous,next,buyTab,sellTab,minus,plus;
    private EditBox quantity;
    private String materialFamily="",materialRealm="",materialElement="";
    private final List<Button> filters=new ArrayList<>();
    private Button realmFilter,elementFilter;
    public CommerceScreen(CommerceMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title);imageWidth=CommerceMenu.WIDTH;imageHeight=menu.height();
    }
    @Override protected void init() {
        String value=quantity==null?"1":quantity.getValue();
        super.init();actions.clear();chooseGoods.clear();
        if (menu.workshopAvailable()) {
            control(MachineArt.Part.BOOK, 228, 17, 64, 17, Component.literal(menu.smith() ? "工坊委托" : "药铺货单"), b -> {
                if (minecraft != null && minecraft.gameMode != null)
                    minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0);
            });
        }
        for(int i=0;i<ROWS;i++) {
            final int row=i;
            actions.add(control(MachineArt.Part.SEAL, 244, ROW_Y+menu.filterOffset()+i*20, 48, 18,
                    Component.empty(), b -> send(row)));
            chooseGoods.add(control(MachineArt.Part.SLIP, 182, ROW_Y+menu.filterOffset()+i*20, 58, 18,
                    Component.literal("换款"), b -> chooseNext(row)));
        }
        buyTab=addRenderableWidget(Button.builder(Component.translatable(KEY+"buy"),b->tab(false)).bounds(leftPos+8,topPos+36,44,18).build());
        sellTab=addRenderableWidget(Button.builder(Component.translatable(KEY+"sell"),b->tab(true)).bounds(leftPos+53,topPos+36,44,18).build());
        orderTab = control(MachineArt.Part.SLIP, 98, 36, 44, 18, Component.literal("订单"), b -> {
            special = false;
            ordering = true;
            selling = false;
            page = 0;
            update();
        });
        supplyTab = control(MachineArt.Part.SLIP, 143, 36, 44, 18, Component.literal("特供"), b -> {
            special = true;
            selling = ordering = false;
            page = 0;
            update();
        });
        minus=addRenderableWidget(Button.builder(Component.literal("−"),b->adjust(-1)).bounds(leftPos+190,topPos+36,18,18).build());
        quantity=new EditBox(font,leftPos+211,topPos+36,60,18,Component.translatable(KEY+"quantity"));
        quantity.setMaxLength(5);
        quantity.setFilter(s->s.isEmpty()||s.matches("[0-9]{1,5}")&&Integer.parseInt(s)<=menu.maxQuantity());
        quantity.setValue(value);addRenderableWidget(quantity);
        quantity.setTooltip(Tooltip.create(Component.translatable(KEY+"quantity_hint",menu.maxQuantity())));
        plus=addRenderableWidget(Button.builder(Component.literal("+"),b->adjust(1)).bounds(leftPos+274,topPos+36,18,18).build());
        minus.setTooltip(Tooltip.create(Component.translatable(KEY+"decrease")));
        plus.setTooltip(Tooltip.create(Component.translatable(KEY+"increase")));
        filters.clear();
        if(menu.filterOffset()>0) {
            String[] ids={"","beast_hide","beast_bone","beast_core"},labels={"全部","妖兽皮","妖兽骨","妖丹"};
            for(int i=0;i<ids.length;i++) {
                String id=ids[i];
                filters.add(addRenderableWidget(Button.builder(Component.literal(labels[i]),b->{materialFamily=id;if(!id.equals("beast_core"))materialElement="";page=0;update();})
                        .bounds(leftPos+8+i*45,topPos+59,43,18).build()));
            }
            realmFilter=addRenderableWidget(Button.builder(Component.empty(),b->{
                var realms=new ArrayList<String>();realms.add("");
                com.example.yuanxian.drops.BeastMaterialRules.bundled().variants().stream().map(v->v.realm()).distinct().forEach(realms::add);
                materialRealm=realms.get((realms.indexOf(materialRealm)+1)%realms.size());page=0;update();
            }).bounds(leftPos+190,topPos+59,102,18).build());
            realmFilter.setTooltip(Tooltip.create(Component.literal("点击切换材料境界")));
            elementFilter=addRenderableWidget(Button.builder(Component.empty(),b->{
                var elements=new ArrayList<String>();elements.add("");
                elements.addAll(com.example.yuanxian.drops.BeastMaterialRules.bundled().elements());
                materialElement=elements.get((elements.indexOf(materialElement)+1)%elements.size());page=0;update();
            }).bounds(leftPos+242,topPos+59,50,18).build());
            elementFilter.setTooltip(Tooltip.create(Component.literal("点击切换妖丹五行")));
        }
        previous=addRenderableWidget(Button.builder(Component.literal("<"),b->{page--;update();}).bounds(leftPos+202,topPos+123+menu.filterOffset(),28,16).build());
        next=addRenderableWidget(Button.builder(Component.literal(">"),b->{page++;update();}).bounds(leftPos+264,topPos+123+menu.filterOffset(),28,16).build());
        update();
    }
    private void tab(boolean sell) {
        special=ordering=false;selling=sell;page=0;quantity.setValue("1");update();
    }
    private int amount() {
        if(quantity==null||quantity.getValue().isEmpty())return 0;
        return Integer.parseInt(quantity.getValue());
    }
    private void adjust(int delta) {
        quantity.setValue(Integer.toString(Math.clamp(amount()+delta,1,menu.maxQuantity())));update();
    }
    private int index(int row) {
        int at=page*ROWS+row;return at<visibleOffers.size()?visibleOffers.get(at):-1;
    }
    private void send(int row) {
        int index=index(row);
        if(index<0||pending==menu.sequence())return;
        int count=ordering ? choices[index]+1 : special ? amount() : menu.offers().get(index).kind().equals("rest")?1:amount();
        if(count<1||count>menu.maxQuantity())return;
        pending=menu.sequence();
        PacketDistributor.sendToServer(new CommerceIntentPayload(menu.containerId,menu.token(),pending,ordering ? menu.offers().size()+index : special ? menu.offers().size()+menu.orders().size()+index : index,count));
        update();
    }
    private void update() {
        visibleOffers = ordering ? java.util.stream.IntStream.range(0, menu.orders().size()).boxed().toList()
                : special ? java.util.stream.IntStream.range(0, menu.supply().size()).boxed().toList()
                : java.util.stream.IntStream.range(0,menu.offers().size())
                .filter(i->menu.offers().get(i).kind().equals("sell")==selling)
                .filter(i->!selling||com.example.yuanxian.drops.BeastMaterialRules.bundled().find(menu.offers().get(i).item())
                        .map(v->(materialFamily.isEmpty()||v.family().equals(materialFamily))&&(materialRealm.isEmpty()||v.realm().equals(materialRealm))
                                &&(materialElement.isEmpty()||v.element().equals(materialElement)))
                        .orElse(materialFamily.isEmpty()&&materialRealm.isEmpty())).boxed().toList();
        String[] familyIds={"","beast_hide","beast_bone","beast_core"};
        for(int i=0;i<filters.size();i++){filters.get(i).visible=selling;filters.get(i).active=!materialFamily.equals(familyIds[i]);}
        if(realmFilter!=null){realmFilter.visible=selling;realmFilter.setMessage(materialRealm.isEmpty()?Component.literal("境界：全部"):
                Component.translatable("world_sim.realm."+materialRealm.substring(materialRealm.indexOf(':')+1)));}
        if(elementFilter!=null) {
            // 只有妖丹分五行，看皮骨时境界按钮占满整行。
            elementFilter.visible=selling&&materialFamily.equals("beast_core");
            realmFilter.setWidth(elementFilter.visible?50:102);
            elementFilter.setMessage(materialElement.isEmpty()?Component.literal("五行：全部")
                    :Component.translatable("cultivation.element.yuanxian."+materialElement).append("行"));
        }
        page=Math.clamp(page,0,Math.max(0,(visibleOffers.size()-1)/ROWS));
        orderTab.visible = !menu.orders().isEmpty();
        orderTab.active = !ordering;
        supplyTab.visible = !menu.supply().isEmpty();
        supplyTab.active = !special;
        for(int i=0;i<actions.size();i++) {
            int index=index(i);var b=actions.get(i);b.visible=index>=0;
            var chooser = chooseGoods.get(i);
            chooser.visible = ordering && index >= 0 && menu.orders().get(index).choices().size() > 1;
            if(!b.visible)continue;
            if (ordering) {
                int remaining = menu.orderDays(index);
                b.active = remaining > 0 && pending != menu.sequence();
                b.setMessage(Component.literal(remaining < 0 ? "已交付" : remaining == 0 ? "已截止" : "交货"));
                b.setTooltip(Tooltip.create(orderGoods(index)));
                if (chooser.visible) chooser.setMessage(Component.literal((choices[index] + 1) + "/" + menu.orders().get(index).choices().size()));
                continue;
            }
            if (special) {
                var offer = menu.supply().get(index);
                boolean locked = menu.supplyTier() < offer.tier();
                b.active = !locked && amount() > 0 && amount() <= menu.supplyRemaining(index) && pending != menu.sequence();
                b.setMessage(Component.literal(locked ? "未解锁" : menu.supplyRemaining(index) == 0 ? "已限购" : "购买"));
                b.setTooltip(Tooltip.create(Component.literal(locked ? "需 " + SupplyRules.townLabel(offer.tier())
                        : "可购 " + menu.supplyRemaining(index) + " 份")));
                continue;
            }
            var offer=menu.offers().get(index);int count=offer.kind().equals("rest")?1:amount();
            // Show a precise server refusal for insufficient stock instead of a silent disabled button.
            boolean locked=menu.reputation()<menu.reputationRequired(index);
            b.active=count>0&&pending!=menu.sequence()&&!locked;
            b.setMessage(locked?Component.literal("未解锁"):Component.translatable(KEY+offer.kind()));
            b.setTooltip(Tooltip.create(locked?Component.literal("需要江湖声望 "+menu.reputationRequired(index)+"，当前 "+menu.reputation())
                    :recycling(index)&&count>0?recyclingDetail(offer.price()*count):Component.translatable(KEY+"total_price",(long)offer.price()*count)));
        }
        if(previous!=null) {
            previous.active=page>0;next.active=(page+1)*ROWS<visibleOffers.size();
            buyTab.active=selling||ordering||special;sellTab.active=!selling;
            quantity.visible = minus.visible = plus.visible = !ordering;
            boolean goods=special||!ordering&&visibleOffers.stream().anyMatch(i->!menu.offers().get(i).kind().equals("rest"));
            quantity.setEditable(goods);quantity.active=goods;
            minus.active=goods&&amount()>1;plus.active=goods&&amount()<menu.maxQuantity();
        }
    }
    private boolean recycling(int index) {
        return selling&&menu.stock(index)==-1;
    }
    private Component recyclingDetail(int price) {
        var amounts=new StringJoiner(" + ");
        for(var payout:CommerceInventory.recyclingPayout(menu.currency(),price)) {
            amounts.add(payout.count()+" 枚"+CommerceInventory.item(payout.item()).getDescription().getString());
        }
        return Component.translatable(KEY+"recycling_payout",amounts.toString());
    }
    private void chooseNext(int row) {
        int index = index(row);
        if (index < 0 || !ordering) return;
        choices[index] = (choices[index] + 1) % menu.orders().get(index).choices().size();
        update();
    }
    private Component orderGoods(int index) {
        var order = menu.orders().get(index);
        var selected = order.choices().get(choices[index]);
        var goods = new StringJoiner("、");
        for (var good : selected) goods.add(CommerceInventory.item(good.item()).getDescription().getString());
        return Component.literal(goods + " ×" + order.quantity());
    }
    private String orderAmount(int index) {
        var order = menu.orders().get(index);
        var chosen = order.choices().get(choices[index]);
        long min = chosen.stream().mapToLong(good -> good.prices().getFirst()).sum() * order.quantity() / ProductionOrders.PRICE_SCALE;
        long max = chosen.stream().mapToLong(good -> good.prices().getLast()).sum() * order.quantity() / ProductionOrders.PRICE_SCALE;
        return min == max ? Long.toString(min) : min + "–" + max;
    }
    @Override protected void renderStation(GuiGraphics g,float delta,int mx,int my) {
        int x=leftPos,y=topPos;
        casing(g, MachineArt.Face.WOOD);
        MachineArt.face(g, MachineArt.Face.PAPER, x+6, y+57+menu.filterOffset(), imageWidth-12, 64);
        if(visibleOffers.isEmpty())g.drawString(font,Component.translatable(KEY+"empty_tab"),x+12,y+70+menu.filterOffset(),MachineArt.MUTED,false);
        for(int row=0;row<ROWS;row++) {
            int index=index(row);if(index<0)break;
            int yy=y+ROW_Y+menu.filterOffset()+row*20;
            if (ordering) {
                var order = menu.orders().get(index);
                var good = order.choices().get(choices[index]).getFirst();
                g.renderItem(new ItemStack(CommerceInventory.item(good.item())), x+10, yy);
                String orderName = order.kind().equals("set") ? "同套护甲四件" : orderGoods(index).getString();
                g.drawString(font, font.plainSubstrByWidth(orderName, 147), x+30, yy+1, MachineArt.INK, false);
                int days = menu.orderDays(index);
                g.drawString(font, orderAmount(index) + " 灵石" + (days > 0 ? "   余 " + days + " 日" : ""),
                        x+30, yy+10, MachineArt.MUTED, false);
                continue;
            }
            if (special) {
                var offer = menu.supply().get(index);
                var icon = CommerceMenu.supplyStack(offer.goods());
                g.renderItem(icon, x+10, yy);
                boolean locked = menu.supplyTier() < offer.tier();
                g.drawString(font, font.plainSubstrByWidth(icon.getHoverName().getString(), 205),
                        x+30, yy+1, locked ? MachineArt.MUTED : MachineArt.INK, false);
                String detail = locked ? "需 " + SupplyRules.townLabel(offer.tier())
                        : offer.goods().price() + " 灵石/份   可购 " + menu.supplyRemaining(index);
                g.drawString(font, detail, x+30, yy+10, MachineArt.MUTED, false);
                continue;
            }
            var o=menu.offers().get(index);boolean rest=o.kind().equals("rest");
            int count=rest?1:amount();String name;
            if(rest)name=Component.translatable(KEY+"rest_name").getString();
            else {
                ItemStack icon=CommerceInventory.stack(o);g.renderItem(icon,x+10,yy);
                name=icon.getHoverName().getString()+" ×"+((long)o.quantity()*count);
            }
            var material=com.example.yuanxian.drops.BeastMaterialRules.bundled().find(o.item());
            g.drawString(font,font.plainSubstrByWidth(name,205),x+30,yy+1,material.map(v->0xFF000000|v.color()).orElse(MachineArt.INK),false);
            String detail=recycling(index)&&count>0?recyclingDetail(o.price()*count).getString():menu.stock(index)==-1
                    ?Component.translatable(KEY+(material.isPresent()?"batch_detail_recycling":"batch_detail_unlimited"),(long)o.price()*count).getString()
                    :Component.translatable(KEY+"batch_detail",(long)o.price()*count,menu.stock(index)).getString();
            if(menu.reputationRequired(index)>0)detail="声望 "+menu.reputationRequired(index)+(menu.reputation()<menu.reputationRequired(index)?"（未解锁）":"（已解锁）")+"；"+detail;
            g.drawString(font,font.plainSubstrByWidth(detail,205),x+30,yy+10,MachineArt.MUTED,false);
        }
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my) {
        int titleWidth = menu.supply().isEmpty() ? 284
                : 276 - font.width("商行 " + SupplyRules.townLabel(menu.supplyTier()));
        g.drawString(font,font.plainSubstrByWidth(title.getString(),titleWidth),8,7,MachineArt.INK,false);
        if (!menu.supply().isEmpty()) {
            int tier = menu.supplyTier();
            var tiers = SupplyRules.get().townTiers();
            String label = "商行 " + SupplyRules.townLabel(tier);
            g.drawString(font, label, 292-font.width(label), 7, MachineArt.INK, false);
            int from = tiers.get(tier).points();
            int to = tiers.get(Math.min(tier+1, tiers.size()-1)).points();
            int width = to == from ? 82 : Math.clamp(82 * (menu.supplyPoints()-from)/(to-from), 0, 82);
            g.fill(210, 31, 292, 34, 0xFFBBA37D);
            g.fill(210, 31, 210+width, 34, 0xFF547654);
        }
        var coins=CommerceInventory.balance(com.example.yuanxian.spiritstone.SpiritStoneSources.open(minecraft.player).copies(),menu.currency());
        g.drawString(font,font.plainSubstrByWidth(Component.translatable(KEY+"coins",coins.toString()).getString()+"   江湖声望："+menu.reputation(),menu.workshopAvailable() ? 216 : 284),8,23,MachineArt.MUTED,false);

        g.drawString(font,(page+1)+"/"+Math.max(1,(visibleOffers.size()+ROWS-1)/ROWS),235,127+menu.filterOffset(),MachineArt.INK,false);
        String state = amount()==0&&quantity.active ? "invalid_quantity" : menu.status();
        String status = switch (state) {
            case "supply_locked" -> "商行信誉未达要求";
            case "purchase_limit" -> "已达个人限购数量";
            case "order_filled" -> "这张订单已交付";
            case "order_expired" -> "这张订单已截止";
            case "order_delivered" -> "交货成功，灵石已到账";
            case "ok" -> "";
            default -> Component.translatable(KEY+"status."+state).getString();
        };
        g.drawString(font,font.plainSubstrByWidth(status,284),8,142+menu.filterOffset(),MachineArt.MUTED,false);
    }
    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        // Inventory hotkeys must not close the shop while editing or pasting a quantity.
        if(quantity!=null&&quantity.isFocused()&&key!=256&&key!=258)return quantity.keyPressed(key,scan,modifiers);
        return super.keyPressed(key,scan,modifiers);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float delta) {
        update();super.render(g,mx,my,delta);renderTooltip(g,mx,my);
        for(int row=0;row<ROWS;row++) {
            int index=index(row);if(index<0)break;
            if (ordering) {
                int y = topPos + ROW_Y + menu.filterOffset() + row * 20;
                if (mx >= leftPos+10 && mx < leftPos+177 && my >= y && my < y+18)
                    g.renderTooltip(font, orderGoods(index), mx, my);
                continue;
            }
            if (special) {
                int y = topPos + ROW_Y + menu.filterOffset() + row * 20;
                if (mx >= leftPos+10 && mx < leftPos+26 && my >= y && my < y+16)
                    g.renderTooltip(font, CommerceMenu.supplyStack(menu.supply().get(index).goods()), mx, my);
                continue;
            }
            var o=menu.offers().get(index);
            if(!o.kind().equals("rest")&&mx>=leftPos+10&&mx<leftPos+26&&my>=topPos+ROW_Y+menu.filterOffset()+row*20&&my<topPos+ROW_Y+menu.filterOffset()+16+row*20)
                g.renderTooltip(font,CommerceInventory.stack(o),mx,my);
        }
    }
    @EventBusSubscriber(modid="yuanxian",bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
    public static final class Registration {
        private Registration() { }
        @SubscribeEvent
        public static void screens(RegisterMenuScreensEvent event) {
            event.register(CommerceMenus.SHOP.get(), CommerceScreen::new);
            event.register(CommerceMenus.MARKET.get(), MarketScreen::new);
            event.register(CommerceMenus.BAG.get(), SpiritStoneBagScreen::new);
            event.<EconomyMenu, AbstractContainerScreen<EconomyMenu>>register(CommerceMenus.ECONOMY.get(),
                    (menu, inventory, title) -> menu.auction()
                            ? new TianhengAuctionScreen(menu, inventory, title)
                            : new EconomyScreen(menu, inventory, title));
        }
    }
}
