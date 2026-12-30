package com.example.yuanxian.client.hmenu;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import org.joml.Matrix4f;

/** 玩家自己的模型：皮肤、穿戴和手里的东西都照实画。先画到两倍大的离屏画布，再缩回来，边缘才平顺。 */
final class Figure {
    private static final ByteBufferBuilder BUFFER = new ByteBufferBuilder(1 << 12);
    /** 画布比人宽高各留的余量，以及脚在画布里的高度。 */
    private static final double WIDE = 1.5, TALL = 1.3, FEET = .9, BLOCKS = 1.875;
    private RenderTarget target;
    private double height;

    /** 按设计稿高度画一遍人。lookX、lookY 是人看向的位置相对人的偏移。 */
    void render(Ui ui, double height, double lookX, double lookY, float partial) {
        var mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) return;
        this.height = height;
        double grow = Math.min(2, 2300 / (height * TALL * ui.scale));
        int w = (int) Math.ceil(height * WIDE * ui.scale * grow), h = (int) Math.ceil(height * TALL * ui.scale * grow);
        if (target == null || target.width != w || target.height != h) {
            if (target != null) target.destroyBuffers();
            target = new TextureTarget(w, h, true, Minecraft.ON_OSX);
            target.setFilterMode(9729);
            target.setClearColor(0, 0, 0, 0);
        }
        ui.flush();
        target.clear(Minecraft.ON_OSX);
        target.bindWrite(true);
        RenderSystem.enableDepthTest();
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, w, h, 0, -6000, 6000), VertexSorting.ORTHOGRAPHIC_Z);
        var view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.identity();
        RenderSystem.applyModelViewMatrix();
        Lighting.setupForEntityInInventory();

        float body = player.yBodyRot, bodyOld = player.yBodyRotO, yaw = player.getYRot(), yawOld = player.yRotO, pitch = player.getXRot(),
                pitchOld = player.xRotO, head = player.yHeadRot, headOld = player.yHeadRotO;
        float turn = (float) Math.atan(-lookX / 420), nod = (float) Math.atan(lookY / 420);
        player.yBodyRot = player.yBodyRotO = 180 + turn * 18;
        player.setYRot(180 + turn * 34);
        player.yRotO = player.getYRot();
        player.yHeadRot = player.yHeadRotO = player.getYRot();
        player.setXRot(nod * 18);
        player.xRotO = player.getXRot();
        var pose = new PoseStack();
        float s = (float) (height / BLOCKS * ui.scale * grow);
        pose.translate(w / 2.0, h * FEET, 0);
        pose.scale(s, s, -s);
        pose.mulPose(Axis.ZP.rotation((float) Math.PI));
        var dispatcher = mc.getEntityRenderDispatcher();
        dispatcher.setRenderShadow(false);
        try {
            RenderSystem.runAsFancy(() -> dispatcher.render(player, 0, 0, 0, 0, partial, pose, ui.g.bufferSource(), LightTexture.FULL_BRIGHT));
            ui.g.flush();
        } finally {
            dispatcher.setRenderShadow(true);
            player.yBodyRot = body;
            player.yBodyRotO = bodyOld;
            player.setYRot(yaw);
            player.yRotO = yawOld;
            player.setXRot(pitch);
            player.xRotO = pitchOld;
            player.yHeadRot = head;
            player.yHeadRotO = headOld;
            view.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            Lighting.setupFor3DItems();
            mc.getMainRenderTarget().bindWrite(true);
            RenderSystem.disableDepthTest();
        }
    }

    /** 站在 x、feet 处。 */
    void stand(Ui ui, double x, double feet) {
        double left = x - height * WIDE / 2, top = feet - height * TALL * FEET;
        draw(ui, new double[][]{{left, top, 1}, {left, top + height * TALL, 1}, {left + height * WIDE, top + height * TALL, 1}, {left + height * WIDE, top, 1}},
                x, feet, false);
    }

    /** 漆面上的倒影，往下渐隐。 */
    void reflect(Ui ui, double x, double feet, double depth, double alpha) {
        double left = x - height * WIDE / 2, right = x + height * WIDE / 2;
        draw(ui, new double[][]{{left, feet, alpha}, {left, feet + depth, 0}, {right, feet + depth, 0}, {right, feet, alpha}}, x, feet, true);
    }

    /** 只画圆镜里的部分。 */
    void mirror(Ui ui, double cx, double cy, double r, double x, double feet) {
        int n = 72;
        var fan = new double[n * 4][];
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n, c = (i + 1) * Math.PI * 2 / n;
            fan[i * 4] = fan[i * 4 + 3] = new double[]{cx, cy, 1};
            fan[i * 4 + 1] = new double[]{cx + Math.cos(c) * r, cy + Math.sin(c) * r, 1};
            fan[i * 4 + 2] = new double[]{cx + Math.cos(a) * r, cy + Math.sin(a) * r, 1};
        }
        draw(ui, fan, x, feet, false);
    }

    private void draw(Ui ui, double[][] corners, double x, double feet, boolean flip) {
        if (target == null) return;
        ui.flush();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.setShaderTexture(0, target.getColorTextureId());
        var b = new BufferBuilder(BUFFER, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        double left = x - height * WIDE / 2, top = feet - height * TALL * FEET;
        for (double[] p : corners) {
            double y = flip ? 2 * feet - p[1] : p[1], u = (p[0] - left) / (height * WIDE), v = 1 - (y - top) / (height * TALL);
            float a = (float) p[2];
            b.addVertex(ui.matrix, (float) ui.px(p[0]), (float) ui.py(p[1]), 0).setUv((float) u, (float) v).setColor(a, a, a, a);
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
    }

    void close() {
        if (target != null) target.destroyBuffers();
        target = null;
    }
}
