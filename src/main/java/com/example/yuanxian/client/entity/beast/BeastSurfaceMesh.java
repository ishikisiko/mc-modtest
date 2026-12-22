package com.example.yuanxian.client.entity.beast;

import com.example.yuanxian.entity.beast.BeastDataException;
import com.example.yuanxian.entity.beast.BeastJson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** A bone-local surface. Both detail levels share the same skeleton, animation and texture. */
public record BeastSurfaceMesh(Detail near, Detail far, double farDistanceSquared) {
    private static final int MAX_TRIANGLES = 8192;
    private static final Set<String> ROOT_FIELDS = Set.of("schema", "id", "parts", "far_distance", "far_parts");
    private static final Set<String> TRIANGLE_FIELDS = Set.of("bone", "triangles");
    private static final Set<String> QUAD_FIELDS = Set.of("bone", "quads", "glow");

    public record Vertex(float x, float y, float z, float u, float v) { }
    public record Triangle(Vertex a, Vertex b, Vertex c, float nx, float ny, float nz) { }
    public record Quad(Triangle abc, Vertex d) { }

    public record Detail(List<Part> parts, List<Part> glow) {
        public Detail {
            parts = List.copyOf(parts);
            glow = List.copyOf(glow);
        }
    }

    public record Part(String bone, List<Triangle> triangles, List<Quad> quads) {
        public Part {
            triangles = List.copyOf(triangles);
            quads = List.copyOf(quads);
        }

        public void render(PoseStack poses, VertexConsumer out, int light, int overlay, int color) {
            // The entity buffer takes four vertices. Only the legacy triangle format repeats C.
            PoseStack.Pose pose = poses.last();
            for (var t : triangles) face(pose, out, t, t.c(), light, overlay, color);
            for (var q : quads) face(pose, out, q.abc(), q.d(), light, overlay, color);
        }

        private static void face(PoseStack.Pose pose, VertexConsumer out, Triangle t, Vertex d,
                int light, int overlay, int color) {
            surfaceVertex(pose, out, t.a(), t, light, overlay, color);
            surfaceVertex(pose, out, t.b(), t, light, overlay, color);
            surfaceVertex(pose, out, t.c(), t, light, overlay, color);
            surfaceVertex(pose, out, d, t, light, overlay, color);
        }
    }

    public List<Part> parts() {
        return near.parts();
    }

    public Detail atDistanceSquared(double distanceSquared) {
        return distanceSquared >= farDistanceSquared ? far : near;
    }

    private static void surfaceVertex(PoseStack.Pose pose, VertexConsumer out, Vertex vertex,
            Triangle triangle, int light, int overlay, int color) {
        out.addVertex(pose, vertex.x() / 16, vertex.y() / 16, vertex.z() / 16)
                .setColor((color >> 16) & 255, (color >> 8) & 255, color & 255, (color >>> 24) & 255)
                .setUv(vertex.u(), vertex.v()).setOverlay(overlay).setLight(light)
                .setNormal(pose, triangle.nx(), triangle.ny(), triangle.nz());
    }

    public static BeastSurfaceMesh parse(String file, BeastModelFile model, Reader source) {
        JsonObject json = BeastJson.parseStrict(file, source);
        var root = new BeastJson.Fields(file, "", json, ROOT_FIELDS);
        root.schema();
        if (!root.id("id").equals(model.id())) throw root.error("id", "does not match its skeleton");
        boolean lod = json.has("far_parts") || json.has("far_distance");
        Detail near = readDetail(file, model, root, "parts", lod, MAX_TRIANGLES);
        if (!lod) return new BeastSurfaceMesh(near, near, Double.POSITIVE_INFINITY);
        double distance = root.positiveNumber("far_distance");
        if (distance > 256) throw root.error("far_distance", "must not exceed 256 blocks");
        int used = near.parts().stream().mapToInt(part -> 2 * part.quads().size()).sum();
        Detail far = readDetail(file, model, root, "far_parts", true, MAX_TRIANGLES - used);
        return new BeastSurfaceMesh(near, far, distance * distance);
    }

    private static Detail readDetail(String file, BeastModelFile model, BeastJson.Fields root,
            String key, boolean quads, int budget) {
        JsonArray rows = root.array(key);
        if (rows.isEmpty() || rows.size() > model.bones().size())
            throw root.error(key, "needs one or more unique skeleton bones");
        List<Part> parts = new ArrayList<>();
        List<Part> glow = new ArrayList<>();
        Set<String> used = new HashSet<>();
        String kind = quads ? "quads" : "triangles";
        for (int i = 0; i < rows.size(); i++) {
            var row = new BeastJson.Fields(file, key + "[" + i + "]", rows.get(i),
                    quads ? QUAD_FIELDS : TRIANGLE_FIELDS);
            String bone = row.string("bone");
            if (!model.hasBone(bone) || !used.add(bone)) throw row.error("bone", "must name an unused skeleton bone");
            JsonArray faces = row.array(kind);
            budget -= faces.size() * (quads ? 2 : 1);
            if (faces.isEmpty() || budget < 0)
                throw row.error(kind, "must be nonempty and the mesh must not exceed " + MAX_TRIANGLES + " triangles");
            List<Triangle> tris = new ArrayList<>();
            List<Quad> panels = new ArrayList<>();
            for (int j = 0; j < faces.size(); j++) {
                String field = row.field(kind + "[" + j + "]");
                float[] values = coordinates(file, field, faces.get(j), quads ? 20 : 15);
                Vertex a = vertex(values, 0), b = vertex(values, 5), c = vertex(values, 10);
                Triangle first = triangle(file, field, a, b, c);
                if (!quads) {
                    tris.add(first);
                    continue;
                }
                Vertex d = vertex(values, 15);
                Triangle second = triangle(file, field, a, c, d);
                if (first.nx * second.nx + first.ny * second.ny + first.nz * second.nz < .9999F)
                    throw new BeastDataException(file, field, "quad must be planar with consistent winding");
                panels.add(new Quad(first, d));
            }
            parts.add(new Part(bone, tris, panels));
            if (quads) addGlow(row, bone, panels, glow);
        }
        return new Detail(parts, quads ? glow : parts);
    }

    private static void addGlow(BeastJson.Fields row, String bone, List<Quad> panels, List<Part> glow) {
        JsonArray indices = row.array("glow");
        if (indices.isEmpty()) return;
        List<Quad> lit = new ArrayList<>();
        int previous = -1;
        for (JsonElement index : indices) {
            if (!index.isJsonPrimitive() || !index.getAsJsonPrimitive().isNumber())
                throw row.error("glow", "expected quad indices");
            double n = index.getAsDouble();
            if (n != (int) n || n <= previous || n >= panels.size())
                throw row.error("glow", "expected increasing in-range quad indices");
            lit.add(panels.get((int) n));
            previous = (int) n;
        }
        glow.add(new Part(bone, List.of(), lit));
    }

    private static float[] coordinates(String file, String field, JsonElement element, int size) {
        if (!element.isJsonArray() || element.getAsJsonArray().size() != size)
            throw new BeastDataException(file, field, "needs " + size / 5 + " [x,y,z,u,v] vertices, flattened");
        JsonArray values = element.getAsJsonArray();
        float[] v = new float[size];
        for (int k = 0; k < size; k++) {
            JsonElement number = values.get(k);
            if (!number.isJsonPrimitive() || !number.getAsJsonPrimitive().isNumber())
                throw new BeastDataException(file, field + "[" + k + "]", "must be a number");
            double value = number.getAsDouble();
            boolean uv = k % 5 >= 3;
            if (!Double.isFinite(value) || (uv ? value < 0 || value > 1 : Math.abs(value) > 256))
                throw new BeastDataException(file, field + "[" + k + "]", uv ? "UV must be in [0,1]" : "position must be finite and within 256 model units");
            v[k] = (float) value;
        }
        return v;
    }

    private static Triangle triangle(String file, String field, Vertex a, Vertex b, Vertex c) {
        double bx = b.x - a.x, by = b.y - a.y, bz = b.z - a.z;
        double cx = c.x - a.x, cy = c.y - a.y, cz = c.z - a.z;
        double nx = by * cz - bz * cy, ny = bz * cx - bx * cz, nz = bx * cy - by * cx;
        double length = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (length < 1.0e-7) throw new BeastDataException(file, field, "degenerate triangle");
        return new Triangle(a, b, c, (float) (nx / length), (float) (ny / length), (float) (nz / length));
    }

    private static Vertex vertex(float[] values, int offset) {
        return new Vertex(values[offset], values[offset + 1], values[offset + 2], values[offset + 3], values[offset + 4]);
    }
}
