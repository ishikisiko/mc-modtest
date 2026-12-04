package com.example.yuanxian.client.talisman.array;

import com.example.yuanxian.client.cultivation.panel.CultivationInkTheme;
import com.example.yuanxian.client.cultivation.panel.PanelFonts;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

enum TalismanArrayLook {
    PAPER(new Box(65,5,60,15), new Box(54,77,71,16), new Box(244,58,59,32),
            new Box(132,56,57,16), new Box(192,56,47,16), new Box(132,77,57,16), new Box(192,77,47,16),
            new Box(9,55,40,40), new Box(54,59,76,9), 9, TalismanArrayPaper.INK, TalismanArrayPaper.MUTED),
    WORKBENCH(new Box(7,6,71,16), new Box(132,49,77,17), new Box(215,32,86,31),
            new Box(90,77,58,17), new Box(150,77,43,17), new Box(195,77,57,17), new Box(254,77,48,17),
            new Box(90,31,39,39), new Box(135,33,75,9), 92, 0xFF303030, 0xFF454545),
    PRESS(new Box(65,5,60,15), new Box(65,64,61,18), new Box(247,58,55,34),
            new Box(138,56,54,16), new Box(195,56,47,16), new Box(138,78,54,16), new Box(195,78,47,16),
            new Box(21,40,40,40), new Box(66,44,59,9), 10, 0xFFFFEAC9, 0xFFDFCAA8);

    record Box(int x, int y, int w, int h) {}
    final Box realm, quality, start, mode, amount, route, priority, hero, name;
    final int titleX, ink, muted;
    private static final ResourceLocation TABLE = ResourceLocation.withDefaultNamespace("textures/gui/container/crafting_table.png");
    private static final ResourceLocation NORMAL = ResourceLocation.withDefaultNamespace("widget/button");
    private static final ResourceLocation HOVER = ResourceLocation.withDefaultNamespace("widget/button_highlighted");
    private static final ResourceLocation DISABLED = ResourceLocation.withDefaultNamespace("widget/button_disabled");
    private static final ResourceLocation PRESS_FRAME = ResourceLocation.fromNamespaceAndPath("yuanxian", "talisman/print_press");

    TalismanArrayLook(Box realm, Box quality, Box start, Box mode, Box amount, Box route, Box priority,
                      Box hero, Box name, int titleX, int ink, int muted) {
        this.realm=realm; this.quality=quality; this.start=start; this.mode=mode; this.amount=amount;
        this.route=route; this.priority=priority; this.hero=hero; this.name=name; this.titleX=titleX;
        this.ink=ink; this.muted=muted;
    }

    Box formula(int i) {
        return switch (this) {
            case PAPER -> new Box(7+i*51,26,50,23);
            case WORKBENCH -> new Box(10+(i%3)*23,28+(i/3)*23,21,21);
            case PRESS -> new Box(138+i*24,27,22,24);
        };
    }
    Box page(boolean next) {
        return switch (this) {
            case PAPER -> new Box(next ? 295 : 264,27,12,20);
            case WORKBENCH -> new Box(next ? 56 : 10,79,20,17);
            case PRESS -> new Box(next ? 294 : 260,30,13,18);
        };
    }

    private static void texture(GuiGraphics g, int x, int y, int w, int h, int u, int v, int sw, int sh) {
        g.blit(TABLE,x,y,w,h,(float)u,(float)v,sw,sh,256,256);
    }

    static void vanillaSlot(GuiGraphics g, int x, int y, int w, int h) {
        texture(g,x,y,w,h,29,16,18,18);
    }

    static void nativeSurface(GuiGraphics g, int x, int y, int w, int h) {
        texture(g,x+4,y+4,w-8,h-8,7,7,1,1);
        texture(g,x,y,4,4,0,0,4,4);
        texture(g,x+w-4,y,4,4,172,0,4,4);
        texture(g,x,y+h-4,4,4,0,162,4,4);
        texture(g,x+w-4,y+h-4,4,4,172,162,4,4);
        texture(g,x+4,y,w-8,4,8,0,1,4);
        texture(g,x+4,y+h-4,w-8,4,8,162,1,4);
        texture(g,x,y+4,4,h-8,0,8,4,1);
        texture(g,x+w-4,y+4,4,h-8,172,8,4,1);
        g.fill(x+82,y+6,x+83,y+102,0xFF848484);
        g.fill(x+83,y+6,x+84,y+102,0xFFEEEEEE);
        g.fill(x+7,y+107,x+w-7,y+108,0xFF848484);
        g.fill(x+7,y+108,x+w-7,y+109,0xFFEEEEEE);
        vanillaSlot(g,x+90,y+31,39,39);
    }

    static void pressSurface(GuiGraphics g, int x, int y, int w, int h) {
        g.blitSprite(PRESS_FRAME,x,y,w,h);
    }

    void button(GuiGraphics g, TalismanArrayButton.Kind kind, TalismanArrayButton b, boolean hovered) {
        int x=b.getX(), y=b.getY(), w=b.getWidth(), h=b.getHeight();
        if (kind==TalismanArrayButton.Kind.FORMULA) {
            if (this==WORKBENCH) {
                vanillaSlot(g,x,y,w,h);
                if (hovered || b.selected) g.renderOutline(x-1,y-1,w+2,h+2,b.selected ? 0xFF705318 : 0xFFFFFFFF);
                if (b.selected) g.fill(x+1,y+h-3,x+w-1,y+h-1,0xFFFFDB70);
            } else {
                plaque(g,x,y,w,h,b.selected ? 0xFFBD905A : 0xFF674E39,b.selected ? 0xFFF4D096 : 0xFF997B55);
                if (hovered) g.renderOutline(x,y,w,h,0xFFF4D096);
            }
            g.renderFakeItem(b.icon,x+(w-16)/2,y+(h-16)/2);
            return;
        }
        var font=PanelFonts.get();
        if (this==WORKBENCH) {
            boolean down=b.selected && kind==TalismanArrayButton.Kind.ORDER;
            g.blitSprite(!b.active || down ? DISABLED : hovered ? HOVER : NORMAL,x,y,w,h);
            if (down) g.fill(x+3,y+h-3,x+w-3,y+h-2,0xFFFFDC75);
            g.drawCenteredString(font,b.getMessage(),x+w/2,y+(h-8)/2,b.active ? 0xFFFFFFFF : 0xFFB1B1B1);
        } else {
            boolean brass=kind==TalismanArrayButton.Kind.START || kind==TalismanArrayButton.Kind.ORDER && b.selected;
            int face=brass ? (b.selected && kind==TalismanArrayButton.Kind.START ? 0xFFA48B6D : 0xFFCB975E) : 0xFF4F3B2D;
            int highlight=hovered ? 0xFFF9DDA2 : brass ? 0xFFEBBD82 : 0xFF957554;
            plaque(g,x,y,w,h,face,highlight);
            CultivationInkTheme.centered(g,font,b.getMessage().getString(),x+1,y+(h-8)/2,w-2,false,
                    !b.active ? 0xFFB0987D : brass ? 0xFF312519 : 0xFFF4E4C9);
        }
    }

    static void plaque(GuiGraphics g, int x, int y, int w, int h, int face, int highlight) {
        g.fill(x,y,x+w,y+h,0xFF2F241F);
        g.fill(x+1,y+1,x+w-1,y+h-2,face);
        g.fill(x+2,y+1,x+w-2,y+2,highlight);
    }
}
