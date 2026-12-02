package com.example.yuanxian.logistics;

import java.util.function.IntSupplier;
import net.minecraft.world.item.Item;

final class LogisticsSpeedItem extends Item {
    private final IntSupplier batch;

    LogisticsSpeedItem(IntSupplier batch) {
        super(new Properties().stacksTo(1));
        this.batch = batch;
    }

    int batch() { return batch.getAsInt(); }
}
