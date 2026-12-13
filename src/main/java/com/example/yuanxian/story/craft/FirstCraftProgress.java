package com.example.yuanxian.story.craft;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** Tracking is a display preference. It never gates completion or grants an item. */
public record FirstCraftProgress(FirstCraft tracked, int completed, int claimed) {
    public static final FirstCraftProgress EMPTY = new FirstCraftProgress(null, 0, 0);
    private static final int MASK = (1 << FirstCraft.values().length) - 1;
    public static final Codec<FirstCraftProgress> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(-1, FirstCraft.values().length - 1).fieldOf("tracked").forGetter(FirstCraftProgress::index),
            Codec.intRange(0, MASK).fieldOf("completed").forGetter(FirstCraftProgress::completed),
            Codec.intRange(0, MASK).fieldOf("claimed").forGetter(FirstCraftProgress::claimed)
    ).apply(i, FirstCraftProgress::of));

    public FirstCraftProgress {
        if ((completed & ~MASK) != 0 || (claimed & ~completed) != 0 || tracked != null && (completed & tracked.bit()) != 0)
            throw new IllegalArgumentException("Invalid first craft progress");
    }

    public static FirstCraftProgress of(int index, int completed, int claimed) {
        if (index < -1 || index >= FirstCraft.values().length) throw new IllegalArgumentException("Invalid task index");
        return new FirstCraftProgress(index == -1 ? null : FirstCraft.values()[index], completed, claimed);
    }

    public int index() { return tracked == null ? -1 : tracked.ordinal(); }
    public boolean done(FirstCraft task) { return (completed & task.bit()) != 0; }
    public boolean paid(FirstCraft task) { return (claimed & task.bit()) != 0; }

    public FirstCraftProgress track(FirstCraft task) {
        if (tracked == task || done(task)) return this;
        return new FirstCraftProgress(task, completed, claimed);
    }

    public FirstCraftProgress stop(FirstCraft task) {
        return tracked == task ? new FirstCraftProgress(null, completed, claimed) : this;
    }

    public FirstCraftProgress finish(FirstCraft task) {
        if (done(task)) return this;
        return new FirstCraftProgress(tracked == task ? null : tracked, completed | task.bit(), claimed);
    }

    public FirstCraftProgress claim(FirstCraft task) {
        if (!done(task) || paid(task)) return this;
        return new FirstCraftProgress(tracked, completed, claimed | task.bit());
    }
}
