package com.example.yuanxian.manor;

import java.util.function.Predicate;

/** 按灵岳府楼实有的窗扇选样。其他房间增减造型时，分组和槽号会一起变化。 */
public record LingyueWindow(ManorCatalog.Bank bank, int shape) {
    public static final String GLASS = "manor_lingyue_window";

    public static LingyueWindow find(Predicate<LingyueWindow> match) {
        for (var bank : ManorCatalog.get().banks) {
            for (int slot = 0; slot < bank.profiles().size(); slot++) {
                if (!bank.profile(slot).translucentMaterials().contains(GLASS)) continue;
                var window = new LingyueWindow(bank, slot);
                if (match.test(window)) return window;
            }
        }
        throw new AssertionError("找不到对应的灵岳窗扇");
    }

    public static LingyueWindow framed() {
        return find(w -> w.info().materials().size() == 3);
    }

    public ManorPresentation.Info info() {
        return ManorPresentation.get().component(bank.id(), shape);
    }

    public ManorCatalog.Profile profile() {
        return bank.profile(shape);
    }
}
