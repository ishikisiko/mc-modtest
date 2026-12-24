package com.example.yuanxian.storagebag;

import net.minecraft.world.inventory.DataSlot;

/** 两端按同一页长解释服务端同步的页码。负按钮编号仅请求调整页长，不执行存取。 */
public final class BagPage extends DataSlot {
    private final int maxSize;
    private int size;
    private int page;

    public BagPage(int initialSize, int maxSize) {
        this.maxSize = maxSize;
        this.size = initialSize;
    }

    @Override public int get() { return page; }
    @Override public void set(int page) { this.page = page; }
    public int size() { return size; }
    public int pages(int total) { return Math.max(1, Math.ceilDiv(total, size)); }
    public int first() { return page * size; }

    public boolean resize(int requested) {
        if (requested < 1 || requested > maxSize || requested == size) return false;
        page = first() / requested;
        size = requested;
        return true;
    }

    public int resizeButton() { return -size; }
}
