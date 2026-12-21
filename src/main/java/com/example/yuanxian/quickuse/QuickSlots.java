package com.example.yuanxian.quickuse;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 角色只记勾选位置、轮盘选择和耗尽物品的图标。真实数量始终来自玩家物品栏。 */
public record QuickSlots(int mask, int wheel, List<ResourceLocation> ghosts) {
    public static final int SIZE = 9;
    public static final int WHEEL_SIZE = 8;
    private static final int ALL = (1 << SIZE) - 1;
    public static final ResourceLocation EMPTY = ResourceLocation.withDefaultNamespace("air");
    public static final QuickSlots DEFAULT = new QuickSlots(0, 0, Collections.nCopies(SIZE, EMPTY));
    public static final Codec<QuickSlots> CODEC = RecordCodecBuilder.create(builder -> builder.group(
            Codec.intRange(0, ALL).fieldOf("marked").forGetter(QuickSlots::mask),
            Codec.intRange(0, WHEEL_SIZE - 1).fieldOf("wheel").forGetter(QuickSlots::wheel),
            ResourceLocation.CODEC.listOf().validate(ids -> ids.size() == SIZE
                    ? DataResult.success(ids) : DataResult.error(() -> "速用栏必须有九格"))
                    .fieldOf("ghosts").forGetter(QuickSlots::ghosts)
    ).apply(builder, QuickSlots::new));

    public QuickSlots {
        ghosts = List.copyOf(ghosts);
        if (mask < 0 || mask > ALL || wheel < 0 || wheel >= WHEEL_SIZE || ghosts.size() != SIZE) {
            throw new IllegalArgumentException("速用栏数据越界");
        }
    }

    public boolean marked(int slot) {
        return slot >= 0 && slot < SIZE && (mask & (1 << slot)) != 0;
    }

    public boolean reserved(int slot) {
        return marked(slot) && !ghosts.get(slot).equals(EMPTY);
    }

    public QuickSlots mark(int slot, boolean enabled) {
        if (slot < 0 || slot >= SIZE) throw new IllegalArgumentException("速用槽位越界");
        if (marked(slot) == enabled) return this;
        int next = enabled ? mask | (1 << slot) : mask & ~(1 << slot);
        return new QuickSlots(next, wheel, withGhost(slot, EMPTY).ghosts());
    }

    public QuickSlots select(int index) {
        return index == wheel ? this : new QuickSlots(mask, index, ghosts);
    }

    public QuickSlots withGhost(int slot, ResourceLocation id) {
        if (ghosts.get(slot).equals(id)) return this;
        var updated = new ArrayList<>(ghosts);
        updated.set(slot, id);
        return new QuickSlots(mask, wheel, updated);
    }
}
