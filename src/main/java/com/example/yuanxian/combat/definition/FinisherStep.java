package com.example.yuanxian.combat.definition;

/** 左键只提交纵向按键意图，实际步法由服务器在终结段决定。 */
public enum FinisherStep {
    NONE, FORWARD, RETREAT;

    public static FinisherStep fromWire(int value) {
        return switch (value) {
            case 0 -> NONE;
            case 1 -> FORWARD;
            case 2 -> RETREAT;
            default -> throw new IllegalArgumentException("Invalid finisher direction");
        };
    }
}
