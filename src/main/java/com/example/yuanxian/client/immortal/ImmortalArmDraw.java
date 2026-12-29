package com.example.yuanxian.client.immortal;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Map;

/** 一次绘制里的一条或两条弯折袖臂，共用同一组绘制顺序。 */
final class ImmortalArmDraw implements ImmortalMeshRenderer.Rig {
    private final Map<String, ImmortalArmDeformation> arms;
    private ImmortalArmDeformation current;
    ImmortalArmDraw(Map<String, ImmortalArmDeformation> arms) { this.arms = Map.copyOf(arms); }
    @Override public boolean includes(String bone) { return arms.containsKey(bone); }
    /** 只选定袖臂；位置由变形给出，姿势栈不动。 */
    @Override public void bind(PoseStack poses, String bone) {
        current = arms.get(bone);
        if (current == null) throw new IllegalArgumentException("未选中的袖臂 " + bone);
    }
    ImmortalArmDeformation current() {
        if (current == null) throw new IllegalStateException("袖臂尚未绑定");
        return current;
    }
}
