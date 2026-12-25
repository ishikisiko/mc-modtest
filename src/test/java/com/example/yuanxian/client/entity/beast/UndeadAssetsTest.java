package com.example.yuanxian.client.entity.beast;

import static org.junit.jupiter.api.Assertions.*;

import com.example.yuanxian.entity.beast.BeastDefinitions;
import com.example.yuanxian.entity.undead.UndeadRules;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

final class UndeadAssetsTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/yuanxian");

    @Test void tombKingBakesOutsideTheRegionalSpawnPool() throws Exception {
        var id = ResourceLocation.parse("yuanxian:tomb_corpse_king");
        assertTrue(UndeadRules.get().variants().stream().noneMatch(v -> v.id().equals(id.getPath())));
        String prefix = "beast/" + id.getPath();
        try (var mr = Files.newBufferedReader(ASSETS.resolve(prefix + "_model.json"));
             var ar = Files.newBufferedReader(ASSETS.resolve(prefix + "_animations.json"))) {
            var model = BeastModelFile.parse(prefix, id, mr);
            var clips = BeastAnimationFile.parse(prefix, id, ar);
            var definition = BeastDefinitions.bundled().require(id);
            clips.check(prefix, model, definition);
            for (String name : new String[]{"brace", "rush", "crash", "hurt", "death"})
                assertEquals(name.equals("rush"), clips.clip(name).orElseThrow().loop(), name);
            var gait = BeastGait.rates(model, clips, definition, "walk", "run");
            assertTrue(gait.walkFootSpeed() > 0 && gait.runFootSpeed() > 0);
            try (var reader = Files.newBufferedReader(ASSETS.resolve(model.surfaceMesh().getPath()))) {
                var surface = BeastSurfaceMesh.parse(prefix, model, reader);
                var rendered = new BeastModel<>(model.toLayerDefinition().bakeRoot(), model,
                        clips.toAnimationDefinitions(), gait, surface);
                int close = countDraw(rendered, surface.near(), 0);
                int far = countDraw(rendered, surface.far(), surface.farDistanceSquared());
                assertTrue(far < close);
            }
        }
    }

    @Test void everyRegionalModelBakesAndMatchesItsServerMoves() throws Exception {
        for (var variant : UndeadRules.get().variants()) {
            var id = ResourceLocation.fromNamespaceAndPath("yuanxian", variant.id());
            String prefix = "beast/" + variant.id();
            try (var mr = Files.newBufferedReader(ASSETS.resolve(prefix + "_model.json"));
                 var ar = Files.newBufferedReader(ASSETS.resolve(prefix + "_animations.json"))) {
                var model = BeastModelFile.parse(prefix + "_model.json", id, mr);
                var animations = BeastAnimationFile.parse(prefix + "_animations.json", id, ar);
                var definition = BeastDefinitions.bundled().require(id);
                animations.check(prefix, model, definition);
                var root = model.toLayerDefinition().bakeRoot();
                assertEquals(model.bones().size(), model.bonesOf(root).size(), variant.id());
                var gait = BeastGait.rates(model, animations, definition, "walk", "run");
                assertTrue(gait.walkFootSpeed() > 0 && gait.runFootSpeed() > 0, variant.id());
                assertEquals(variant.physical("shadow_radius"), model.shadowRadius(), .0001, variant.id());
                assertEquals(variant.data().getAsJsonObject("attributes").get("max_health").getAsDouble(),
                        definition.attributes().maxHealth());
                assertEquals(variant.actions().size(), definition.moves().size());
                for (var action : variant.actions()) {
                    assertEquals(action.totalTicks() / 20f,
                            animations.clip(action.animation()).orElseThrow().length(), .0001f, variant.id());
                }
                assertNotNull(model.surfaceMesh(), prefix);
                String path = model.surfaceMesh().getPath();
                try (var reader = Files.newBufferedReader(ASSETS.resolve(path))) {
                    var surface = BeastSurfaceMesh.parse(path, model, reader);
                    var rendered = new BeastModel<>(root, model, animations.toAnimationDefinitions(), gait, surface);
                    assertTrue(rendered.hasDistanceLevels());
                    int close = countDraw(rendered, surface.near(), Math.nextDown(surface.farDistanceSquared()));
                    int far = countDraw(rendered, surface.far(), surface.farDistanceSquared());
                    assertTrue(far < close, prefix);
                    // A renderer is reused for multiple entities, including back-to-back near and far ones.
                    assertEquals(close, countDraw(rendered, surface.near(), 0), prefix);
                }
            }
        }
    }

    private static int countDraw(BeastModel<?> model, BeastSurfaceMesh.Detail detail, double distanceSquared) {
        int count = detail.parts().stream().mapToInt(p -> p.quads().size()).sum();
        int lit = detail.glow().stream().mapToInt(p -> p.quads().size()).sum();
        assertTrue(lit > 0 && lit < count);
        VertexCount out = new VertexCount();
        PoseStack stack = new PoseStack();
        model.selectDetail(distanceSquared);
        model.renderToBuffer(stack, out, 0, 0, -1);
        assertEquals(count * 4, out.vertices, "one submission per quad, no hidden skeleton pass");
        model.renderGlow(stack, out, 0, 0);
        assertEquals((count + lit) * 4, out.vertices, "only the marked faces use the eyes pass");
        return count;
    }

    private static final class VertexCount implements VertexConsumer {
        int vertices;

        public VertexConsumer addVertex(float x, float y, float z) {
            assertTrue(Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z));
            vertices++;
            return this;
        }

        public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        public VertexConsumer setUv(float u, float v) { return this; }
        public VertexConsumer setUv1(int u, int v) { return this; }
        public VertexConsumer setUv2(int u, int v) { return this; }
        public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }
}
