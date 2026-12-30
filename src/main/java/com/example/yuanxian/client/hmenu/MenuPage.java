package com.example.yuanxian.client.hmenu;

import com.example.yuanxian.client.cultivation.panel.PanelContext;
import net.minecraft.client.Minecraft;

/** 面板的一页。build 每半秒和每次操作后重来一遍，只读客户端已有的快照。坐标都是设计稿的 1920×1080。 */
abstract class MenuPage {
    final HMenuScreen menu;

    MenuPage(HMenuScreen menu) { this.menu = menu; }

    abstract void build(Board b, PanelContext c);

    /** 每次翻到这一页。 */
    void open() { }
    /** 翻走或关掉面板。 */
    void leave() { }
    void tick() { }
    /** 每帧在画底图之前。 */
    void frame(Ui ui) { }
    /** 着色器第四张贴图：舆图和行迹页要用。 */
    int texture() { return 0; }
    Stage.View view() { return Stage.View.NONE; }

    /** 底稿上没有热区时再问一次：会动的东西自己找。同一处要返回同一个对象。 */
    Board.Spot over(double x, double y) { return null; }
    boolean wheel(double x, double y, double amount) { return false; }
    /** 返回真时这一下按在页面自己的东西上，不再找热区。 */
    boolean press(double x, double y, int button) { return false; }
    boolean drag(double x, double y, double dx, double dy) { return false; }
    void release(double x, double y, int button) { }
    boolean key(int key, int scan, int modifiers) { return false; }
    boolean typed(char code, int modifiers) { return false; }

    static Minecraft mc() { return Minecraft.getInstance(); }
}
