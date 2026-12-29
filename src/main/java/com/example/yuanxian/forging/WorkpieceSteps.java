package com.example.yuanxian.forging;

import java.util.List;

/** 起坯之后的手工工序。器坯说明、锻器台、加热窑和 JEI 都读这一份。 */
public final class WorkpieceSteps {
    public static final int HEAT = 0, HAMMER = 1, QUENCH = 2, ASSEMBLE = 3;
    private static final List<String> LABELS = List.of("加热", "锤打", "淬火", "装配");

    private WorkpieceSteps() {}

    /** 护甲和拳套淬火后直接成器，少最后一步。 */
    public static List<String> labels(String recipe) {
        return LABELS.subList(0, WorkshopItems.lastStage(recipe) + 2);
    }

    public static int current(Workpiece piece, int heat) {
        if (piece.quenched()) return ASSEMBLE;
        if (piece.formed()) return heat > 0 ? QUENCH : HEAT;
        return heat >= FoundryRules.get().heat().minimum() ? HAMMER : HEAT;
    }

    /** 器坯拿在手里时不知道当前火候，从烧热说起。 */
    public static String next(Workpiece piece) {
        if (piece.quenched()) return "到组装台装上" + handle(piece.recipe());
        if (piece.formed()) return "烧热后放到锻器台，点「淬火」";
        return piece.stage() == 0 ? "用加热窑烧热，放到锻器台锤打" : "继续烧热锤打，成形进度满后淬火";
    }

    /** 工位界面按现在的火候说明手上这一步怎么做。 */
    public static String action(Workpiece piece, int heat, boolean kiln) {
        return switch (current(piece, heat)) {
            case ASSEMBLE -> "取出器坯，到组装台装上" + handle(piece.recipe()) + "。";
            case QUENCH -> kiln ? "趁热放到锻器台淬火。" : "点「淬火」。锻器台旁要有装水的淬火水槽。";
            case HAMMER -> kiln ? "可以锻打了，放到锻器台上。" : "关掉面板，持锤潜行右键锤打。";
            default -> kiln ? "正在加热。" : "器坯冷了，送回加热窑。";
        };
    }

    public static String handle(String recipe) {
        return WorkshopRules.get().craft(recipe).flyingSword() ? "普通木柄" : "柄材";
    }
}
