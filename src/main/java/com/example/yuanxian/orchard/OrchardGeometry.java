package com.example.yuanxian.orchard;

import com.google.gson.JsonArray;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Selection bounds exported from the exact fruit and lantern models. */
final class OrchardGeometry {
    private static final VoxelShape[][][] FRUIT = new VoxelShape[3][2][3];
    private static final VoxelShape[] LANTERN = new VoxelShape[2];

    static {
        var geometry = OrchardRules.read("geometry");
        var tiers = geometry.getAsJsonArray("fruit_bounds");
        if (tiers.size() != FRUIT.length) throw new IllegalStateException("Expected three fruit tiers");
        for (int tier = 0; tier < FRUIT.length; tier++) {
            var grades = tiers.get(tier).getAsJsonArray();
            if (grades.size() != FRUIT[tier].length) throw new IllegalStateException("Expected two fruit grades");
            for (int grade = 0; grade < FRUIT[tier].length; grade++) {
                var stages = grades.get(grade).getAsJsonArray();
                var bounds = FRUIT[tier][grade];
                if (stages.size() != bounds.length) throw new IllegalStateException("Expected three growth stages");
                for (int age = 0; age < bounds.length; age++) {
                    bounds[age] = box(stages.get(age).getAsJsonArray());
                }
            }
        }
        var lanterns = geometry.getAsJsonObject("lantern_shapes");
        for (int i = 0; i < LANTERN.length; i++) {
            VoxelShape shape = Shapes.empty();
            for (var raw : lanterns.getAsJsonArray(Boolean.toString(i == 1))) {
                shape = Shapes.or(shape, box(raw.getAsJsonArray()));
            }
            LANTERN[i] = shape.optimize();
        }
    }

    private static VoxelShape box(JsonArray b) {
        return Block.box(b.get(0).getAsDouble(), b.get(1).getAsDouble(), b.get(2).getAsDouble(),
                b.get(3).getAsDouble(), b.get(4).getAsDouble(), b.get(5).getAsDouble());
    }

    static VoxelShape fruit(int tier, boolean enriched, int age) {
        return FRUIT[tier - 1][enriched ? 1 : 0][age];
    }

    static VoxelShape lantern(boolean hanging) { return LANTERN[hanging ? 1 : 0]; }

    private OrchardGeometry() {}
}
