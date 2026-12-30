package com.example.yuanxian.client.hmenu;

import com.example.yuanxian.YuanxianMod;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.lwjgl.opengl.GL30;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 底稿在后台线程画，画好后换上贴图。打光在离屏画布上做，光或画面没变就不重算。只在渲染线程使用。 */
final class Stage {
    private static final Logger LOGGER = LoggerFactory.getLogger(Stage.class);
    private static final ExecutorService PAINTER = Executors.newSingleThreadExecutor(task -> {
        var thread = new Thread(task, "Yuanxian menu painter");
        thread.setDaemon(true);
        thread.setPriority(Thread.NORM_PRIORITY - 1);
        return thread;
    });
    private static final ByteBufferBuilder BUFFER = new ByteBufferBuilder(1 << 10);
    private static final int WIDEST = 2560;
    private static ShaderInstance lacquer, bronze;

    @EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    static final class Shaders {
        @SubscribeEvent
        static void register(RegisterShadersEvent event) {
            lacquer = bronze = null;
            load(event, "hmenu_lacquer", shader -> lacquer = shader);
            load(event, "hmenu_bronze", shader -> bronze = shader);
            MapLines.load(event);
        }

        private static void load(RegisterShadersEvent event, String name, java.util.function.Consumer<ShaderInstance> use) {
            try {
                event.registerShader(new ShaderInstance(event.getResourceProvider(), ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, name), DefaultVertexFormat.POSITION_TEX), use);
            } catch (java.io.IOException failure) {
                LOGGER.error("菜单着色器 {} 没有装上，改用平涂底图", name, failure);
            }
        }
    }

    /** 着色器要用的地图状态。k 是每格多少设计稿像素。 */
    record View(double x, double z, double k, boolean city, boolean roads, double townX, double townY, double townW, double townH) {
        static final View NONE = new View(0, 0, 0, false, false, 0, 0, 0, 0);
    }

    private static final class Buffers {
        final Layers layers;
        final int[] material, colour;
        Buffers(double scale) {
            layers = new Layers(scale);
            material = new int[layers.width * layers.height];
            colour = new int[material.length];
        }
    }

    private int width, height;
    private double scale;
    private Buffers buffers;
    private DynamicTexture material, colour;
    private int[] sentMaterial, sentColour;
    private RenderTarget lit;
    private final RenderTarget[] shrink = new RenderTarget[4];
    private Board shown, painting, waiting;
    private CompletableFuture<Buffers> job;
    private boolean dirty = true;
    private double lightX = 960, lightY = 60, litX = -1, litY = -1;
    private View view = View.NONE, litView;
    private long litAt;
    private boolean closed;

    Board shown() { return shown; }

    void size(int screenWidth, int screenHeight) {
        if (screenWidth == width && screenHeight == height) return;
        width = screenWidth;
        height = screenHeight;
        scale = Math.min(WIDEST / (double) Layers.WIDTH, Math.max(.5, Ui.scale(screenWidth, screenHeight)));
        dirty = true;
        if (shown != null) waiting = waiting == null ? shown : waiting;
        shown = null;
    }

    /** 递交新的一页。底稿没变就立即换上文字和热区。 */
    void submit(Board board) {
        if (board.samePaint(shown)) {
            shown = board;
            if (painting == null) waiting = null;
            else if (!board.samePaint(painting)) waiting = board;
            return;
        }
        if (board.samePaint(painting)) {
            painting = board;
            waiting = null;
            return;
        }
        waiting = board;
    }

    void light(double x, double y) {
        lightX = x;
        lightY = y;
    }

    void view(View next) { view = next; }
    void dirty() { dirty = true; }

    /** 推进画稿，返回能不能显示。 */
    boolean ready() {
        if (job != null && job.isDone()) {
            boolean failed = job.isCompletedExceptionally();
            if (failed) job.exceptionally(cause -> {
                LOGGER.error("菜单底稿没有画成", cause);
                return null;
            });
            if (!failed) buffers = job.join();
            job = null;
            if (!failed && painting != null && buffers.layers.scale == scale) {
                upload();
                shown = painting;
                dirty = true;
            }
            painting = null;
            if (waiting != null && waiting.samePaint(shown)) {
                shown = waiting;
                waiting = null;
            }
        }
        if (job == null && waiting != null && scale > 0) {
            painting = waiting;
            waiting = null;
            var board = painting;
            double wanted = scale;
            if (buffers != null && buffers.layers.scale != wanted) {
                buffers.layers.close();
                buffers = null;
            }
            var reuse = buffers;
            job = CompletableFuture.supplyAsync(() -> {
                var out = reuse == null ? new Buffers(wanted) : reuse;
                var g = out.layers;
                g.clear();
                board.skin.backdrop(g, board.page);
                for (var paint : board.paints) paint.on(g, board.skin);
                g.pack(out.material, out.colour);
                return out;
            }, PAINTER);
        }
        return shown != null;
    }

    private void upload() {
        int w = buffers.layers.width, h = buffers.layers.height;
        if (material == null || material.getPixels().getWidth() != w || material.getPixels().getHeight() != h) {
            free();
            material = new DynamicTexture(w, h, true);
            colour = new DynamicTexture(w, h, true);
            sentMaterial = new int[w * h];
            sentColour = new int[w * h];
        }
        send(buffers.material, sentMaterial, material, w, h);
        send(buffers.colour, sentColour, colour, w, h);
    }

    /** 只送改动过的那一块。 */
    private static void send(int[] next, int[] sent, DynamicTexture texture, int w, int h) {
        int top = 0, bottom = h - 1;
        while (top < h && Arrays.equals(next, top * w, top * w + w, sent, top * w, top * w + w)) top++;
        if (top == h) return;
        while (Arrays.equals(next, bottom * w, bottom * w + w, sent, bottom * w, bottom * w + w)) bottom--;
        int left = w, right = 0;
        for (int y = top; y <= bottom; y++) {
            int at = y * w, a = Arrays.mismatch(next, at, at + w, sent, at, at + w);
            if (a < 0) continue;
            left = Math.min(left, a);
            int b = w - 1;
            while (b > right && next[at + b] == sent[at + b]) b--;
            right = Math.max(right, b);
        }
        NativeImage image = texture.getPixels();
        for (int y = top; y <= bottom; y++) {
            int at = y * w;
            for (int x = left; x <= right; x++) image.setPixelRGBA(x, y, next[at + x]);
            System.arraycopy(next, at + left, sent, at + left, right - left + 1);
        }
        texture.bind();
        image.upload(0, left, top, left, top, right - left + 1, bottom - top + 1, true, true, false, false);
    }

    private double wide() { return width / Ui.scale(width, height); }
    private double tall() { return height / Ui.scale(width, height); }

    /** 把打好光的底图铺满窗口。 */
    void draw(Ui ui, int terrain, int ridges) {
        if (shown == null || material == null) return;
        var shader = shown.skin.lacquer() ? lacquer : bronze;
        if (shader == null) {
            flat(ui);
            return;
        }
        if (lit == null || lit.width != width || lit.height != height) {
            if (lit != null) lit.destroyBuffers();
            lit = new TextureTarget(width, height, false, Minecraft.ON_OSX);
            dirty = true;
        }
        long now = System.nanoTime();
        boolean moving = Math.abs(lightX - litX) + Math.abs(lightY - litY) > .4 || !view.equals(litView);
        // 铜镜要映出身后的景，光不动时也按每秒三十次重算。
        if (dirty || moving && now - litAt > 14_000_000 || !shown.skin.lacquer() && now - litAt > 32_000_000) {
            light(shader, terrain, ridges);
            litAt = now;
            dirty = false;
        }
        ui.flush();
        RenderSystem.disableBlend();
        ui.quad(lit.getColorTextureId(), 0, 0, width, height, 0, 1, 1, 0, -1);
        ui.flush();
        RenderSystem.enableBlend();
    }

    private void light(ShaderInstance shader, int terrain, int ridges) {
        litX = lightX;
        litY = lightY;
        litView = view;
        int page = shown.page;
        lit.bindWrite(true);
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        shader.safeGetUniform("Page").set(page);
        shader.safeGetUniform("Light").set((float) lightX, (float) lightY);
        shader.safeGetUniform("Centre").set((float) shown.skin.mapX, (float) shown.skin.mapY);
        shader.safeGetUniform("Reached").set((float) shown.reached);
        shader.safeGetUniform("Orb").set(shown.orb ? 1f : 0f);
        shader.safeGetUniform("View").set((float) view.x, (float) view.z, (float) view.k, view.city ? 1f : 0f);
        shader.safeGetUniform("Town").set((float) view.townX, (float) view.townY, (float) view.townW, (float) view.townH);
        RenderSystem.setShaderTexture(0, material.getId());
        RenderSystem.setShaderTexture(1, colour.getId());
        int blank = Sprites.white().texture();
        RenderSystem.setShaderTexture(2, shrink[3] == null ? blank : shrink[3].getColorTextureId());
        RenderSystem.setShaderTexture(3, page == 3 ? terrain : page == 4 ? ridges
                : shrink[1] == null ? blank : shrink[1].getColorTextureId());
        RenderSystem.setShader(() -> shader);
        double w = wide(), h = tall(), x0 = (Layers.WIDTH - w) / 2, y0 = (Layers.HEIGHT - h) / 2;
        var quad = new BufferBuilder(BUFFER, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        quad.addVertex(-1, 1, 0).setUv((float) x0, (float) y0);
        quad.addVertex(-1, -1, 0).setUv((float) x0, (float) (y0 + h));
        quad.addVertex(1, -1, 0).setUv((float) (x0 + w), (float) (y0 + h));
        quad.addVertex(1, 1, 0).setUv((float) (x0 + w), (float) y0);
        BufferUploader.drawWithShader(quad.buildOrThrow());
        if (page == 3 && !view.city && view.k > 0) MapLines.draw(shown.skin, view, x0, y0, w, h, material.getId(), lightX, lightY);
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableBlend();
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
    }

    /** 没有着色器时的平涂底图。 */
    private void flat(Ui ui) {
        ui.fill(-400, -400, Layers.WIDTH + 800, Layers.HEIGHT + 800, shown.skin.lacquer() ? 0xff0d090b : 0xff1b1916);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        ui.quad(colour.getId(), ui.px(0), ui.py(0), ui.px(Layers.WIDTH), ui.py(Layers.HEIGHT), 0, 0, 1, 1, 0x60ffffff);
        ui.flush();
        RenderSystem.defaultBlendFunc();
    }

    /** 在画界面之前取一份缩小的游戏画面，铜镜里照见的就是它。 */
    void capture(RenderTarget game) {
        int[][] sizes = {{960, 540}, {480, 270}, {240, 135}, {120, 68}};
        RenderTarget from = game;
        for (int i = 0; i < 4; i++) {
            if (shrink[i] == null) {
                shrink[i] = new TextureTarget(sizes[i][0], sizes[i][1], false, Minecraft.ON_OSX);
                shrink[i].setFilterMode(9729);
            }
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, from.frameBufferId);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, shrink[i].frameBufferId);
            GlStateManager._glBlitFrameBuffer(0, 0, from.width, from.height, 0, 0, shrink[i].width, shrink[i].height,
                    GL30.GL_COLOR_BUFFER_BIT, GL30.GL_LINEAR);
            from = shrink[i];
        }
        game.bindWrite(true);
    }

    private void free() {
        if (material != null) material.close();
        if (colour != null) colour.close();
        material = colour = null;
    }

    void close() {
        if (closed) return;
        closed = true;
        free();
        if (lit != null) lit.destroyBuffers();
        for (var target : shrink) if (target != null) target.destroyBuffers();
        // 画稿可能还在画，等它收笔再放掉。
        if (job != null) job.thenAccept(out -> out.layers.close());
        else if (buffers != null) buffers.layers.close();
        buffers = null;
    }
}
