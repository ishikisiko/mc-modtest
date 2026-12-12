package com.example.yuanxian.worldplan.landmark;

public enum LandmarkProblem {
    NONE(""), STONES("下品灵石不足。"), SPACE("请在背包中留一个空位。"), BOTTLE("请手持玻璃瓶。"),
    INVENTORY("背包已变化，请重试。"), TYPE("请选择两项不同的同类资质。"), ROOT("请先觉醒灵根。"),
    CHANGED("资质已变化，请核对点数。"), LIMIT("可转移的培养点数不足。"), INVALID("灵根数据无效，无法转移。");

    public final String message;

    LandmarkProblem(String message) {
        this.message = message;
    }
}
