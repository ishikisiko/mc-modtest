package com.example.yuanxian.client.hmenu;

import com.example.yuanxian.worldplan.atlas.AtlasRelief;
import com.example.yuanxian.worldplan.atlas.WorldAtlas;
import com.mojang.blaze3d.platform.NativeImage;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.slf4j.LoggerFactory;

/** 舆图的立体底图。每个世界在后台算一次，之后留在显存里。 */
final class Terrain {
    private static String fingerprint = "";
    private static CompletableFuture<AtlasRelief> job;
    private static AtlasRelief relief;
    private static DynamicTexture texture;
    private static boolean failed;

    private Terrain() { }

    static AtlasRelief relief() { return relief; }
    static boolean failed() { return failed; }
    static int texture() { return relief == null ? 0 : texture.getId(); }

    static void prepare(WorldAtlas atlas) {
        if (!atlas.fingerprint().equals(fingerprint)) {
            fingerprint = atlas.fingerprint();
            relief = null;
            failed = false;
            job = CompletableFuture.supplyAsync(() -> new AtlasRelief(atlas), Util.backgroundExecutor());
        }
        if (job == null || !job.isDone()) return;
        var done = job;
        job = null;
        try {
            show(done.join());
        } catch (RuntimeException failure) {
            failed = true;
            LoggerFactory.getLogger(Terrain.class).error("舆图底图没有算出来", failure);
        }
    }

    private static void show(AtlasRelief next) {
        if (texture == null) texture = new DynamicTexture(AtlasRelief.SIZE, AtlasRelief.SIZE, false);
        NativeImage image = texture.getPixels();
        for (int y = 0; y < AtlasRelief.SIZE; y++) for (int x = 0; x < AtlasRelief.SIZE; x++) image.setPixelRGBA(x, y, next.pixels[y * AtlasRelief.SIZE + x]);
        texture.bind();
        image.upload(0, 0, 0, 0, 0, image.getWidth(), image.getHeight(), true, true, false, false);
        MapLines.use(next);
        relief = next;
    }
}
