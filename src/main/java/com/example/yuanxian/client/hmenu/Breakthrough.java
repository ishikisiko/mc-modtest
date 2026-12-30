package com.example.yuanxian.client.hmenu;

import com.example.yuanxian.client.cultivation.ClientCultivationEvents;
import com.example.yuanxian.client.cultivation.ClientCultivationIntentSender;
import com.example.yuanxian.client.cultivation.panel.PanelContext;
import com.example.yuanxian.client.tribulation.TribulationClient;
import com.example.yuanxian.cultivation.CultivationRecovery;
import com.example.yuanxian.cultivation.nascent.NascentTrial;
import com.example.yuanxian.cultivation.network.MeditationIntentAction;
import com.example.yuanxian.cultivation.tribulation.SpiritTrial;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

/** 当前境界能走的突破路子。按钮只递交意图，成不成由服务器判。 */
final class Breakthrough {
    /** action 为空的是要动手服药的路子，只作说明。 */
    private record Choice(String icon, String name, String note, String detail, boolean ready, MeditationIntentAction action) { }

    private Breakthrough() { }

    private static boolean idle(PanelContext c) { return c.meditation() != null && !c.meditation().state().active(); }

    /** 修为和稳定度都够，手头也没有别的事。 */
    static boolean ready(PanelContext c) {
        var p = c.profile();
        return p != null && !ClientCultivationEvents.spiritTrialActive() && c.progressFull()
                && c.currentStage().flatMap(s -> s.advancement()).map(a -> p.stability() >= a.requiredStability()).orElse(false)
                && ClientCultivationEvents.nascent().phase() == NascentTrial.Phase.INACTIVE && idle(c)
                && !TribulationClient.active() && !TribulationClient.recovering();
    }


    private static List<Choice> choices(PanelContext c) {
        var out = new ArrayList<Choice>();
        var p = c.profile();
        if (p == null || !p.awakened()) return out;
        boolean ready = ready(c), spiritActive = ClientCultivationEvents.spiritTrialActive();
        var phase = ClientCultivationEvents.nascent().phase();
        if (phase == NascentTrial.Phase.READY) {
            out.add(new Choice("pill", "自行碎丹", "碎丹成婴", "心魔已败，碎丹后结成元婴。", true, MeditationIntentAction.START_BREAKTHROUGH));
            return out;
        }
        if (CultivationRecovery.canRestore(c.registries(), p)) {
            var best = p.memory().highest().orElseThrow();
            out.add(new Choice("up", "恢复原境界", "回到" + c.stageName(best.realm(), best.id()).getString(),
                    "补满这一段修为，即可按记录恢复境界和品级。", c.progressFull() && idle(c), MeditationIntentAction.START_BREAKTHROUGH));
        } else switch (p.stageId().getPath()) {
            case "qi_refining_9" -> {
                out.add(new Choice("pill", "服筑基丹", "手持筑基丹长按右键", "筑基丹的品质决定地道筑基的品级。", ready, null));
                out.add(new Choice("bolt", "天道筑基引劫", "露天平地渡雷劫", TRIAL, ready, MeditationIntentAction.TRIAL_FOUNDATION_HEAVEN));
            }
            case "foundation_late" -> {
                out.add(new Choice("bolt", "下品金丹引劫", "消耗一颗凝金丹", GOLDEN, ready, MeditationIntentAction.TRIAL_GOLDEN_LOW));
                out.add(new Choice("bolt", "中品金丹引劫", "消耗一颗凝金丹", GOLDEN, ready, MeditationIntentAction.TRIAL_GOLDEN_MIDDLE));
                out.add(new Choice("bolt", "上品金丹引劫", "消耗一颗凝金丹", GOLDEN, ready, MeditationIntentAction.TRIAL_GOLDEN_HIGH));
            }
            default -> {
                if (NascentTrial.canChoose(c.registries(), p) && phase == NascentTrial.Phase.INACTIVE) {
                    out.add(new Choice("pill", "下品结婴", "手持凝婴丹长按右键", "服丹后静坐凝婴。", ready, null));
                    out.add(new Choice("beast", "中品结婴，炼化妖丹", "主手持金丹境及以上、不凡及以上的妖丹",
                            "炼成时扣妖丹和半槽灵力，随后静坐凝婴。", ready, MeditationIntentAction.NASCENT_REFINE));
                    out.add(new Choice("soul", "上品结婴，引心魔", "单人斩心魔后自行碎丹",
                            "战败或中断损失四分之一修为与一半稳定度。真实死亡按掉境规则结算。", ready, MeditationIntentAction.NASCENT_DUEL));
                } else if (SpiritTrial.canChoose(c.registries(), p) && !spiritActive) {
                    out.add(new Choice("bolt", "下品化神，守婴渡劫", "消耗一颗化神丹",
                            "完整元婴分担六道雷的伤害，合神时散形并留下婴种。", ready, MeditationIntentAction.SPIRIT_LOW));
                    out.add(new Choice("bolt", "中品化神，三雷后散婴", "消耗一颗化神丹",
                            "第三道雷后按提示散形并留下婴种，后续雷击由肉身承受。", ready, MeditationIntentAction.SPIRIT_MIDDLE));
                    out.add(new Choice("bolt", "上品化神，散尽渡劫", "消耗一颗化神丹",
                            "散尽元婴和婴种。重新获得护境需要先炼养婴种，再重凝元婴。", ready, MeditationIntentAction.SPIRIT_HIGH));
                } else c.currentStage().flatMap(s -> s.advancement()).ifPresent(a -> {
                    if (phase != NascentTrial.Phase.INACTIVE || spiritActive) return;
                    if (a.breakthroughPill().isPresent()) {
                        String pill = new ItemStack(BuiltInRegistries.ITEM.get(a.breakthroughPill().get())).getHoverName().getString();
                        out.add(new Choice("pill", "服" + pill, "手持" + pill + "长按右键，站着别动", "", ready, null));
                    } else if (a.automaticFrom(p.realmId(), p.stageId()))
                        out.add(new Choice("sit", "继续打坐", "修为和稳定度都满后自动进阶", "", ready, null));
                    else if (!SpiritTrial.source(p) && !NascentTrial.source(p))
                        out.add(new Choice("up", "冲关", "静坐片刻，中途别动", "", ready, MeditationIntentAction.START_BREAKTHROUGH));
                });
            }
        }
        if (!spiritActive && CultivationRecovery.canReform(c.registries(), p))
            out.add(p.memory().seedLost()
                    ? new Choice("soul", "炼养婴种", "婴种散尽，先养回来", "养成后再重凝元婴。续婴丹可以加快。", idle(c), MeditationIntentAction.NASCENT_REFORM)
                    : new Choice("soul", "重凝元婴", "恢复一次护境", "续婴丹可以加快。", idle(c), MeditationIntentAction.NASCENT_REFORM));
        return out;
    }

    private static final String TRIAL = "修为与稳定度达标后可开始雷劫，承受所需次数的雷击并存活即可突破。";
    private static final String GOLDEN = "开始时从背包扣一颗凝金丹。品级越高，要扛的雷越多。";

    static boolean any(PanelContext c) { return !choices(c).isEmpty(); }
    /** 有能立刻动手的路子。 */
    static boolean open(PanelContext c) { return choices(c).stream().anyMatch(choice -> choice.ready); }

    static List<Popup.Entry> entries(PanelContext c) {
        var out = new ArrayList<Popup.Entry>();
        for (var choice : choices(c)) out.add(new Popup.Entry(choice.icon, choice.name, choice.note, choice.ready, () -> {
            var tip = Tip.of(choice.name, choice.note).icon(choice.icon);
            if (!choice.detail.isEmpty()) tip.text(choice.detail);
            if (!choice.ready) needs(tip.rule(), c);
            return tip;
        }, choice.action == null ? null : () -> {
            ClientCultivationIntentSender.send(choice.action);
            Minecraft.getInstance().setScreen(null);
        }));
        return out;
    }

    private static void needs(Tip tip, PanelContext c) {
        var stage = c.currentStage().orElse(null);
        if (stage == null || stage.advancement().isEmpty()) return;
        long cap = stage.cultivationCap().orElse(0L);
        int stability = stage.advancement().get().requiredStability();
        if (c.profile().cultivationProgress() < cap) tip.pair("还差修为", Long.toString(cap - c.profile().cultivationProgress()), Board.BAD);
        if (c.profile().stability() < stability) tip.pair("还差稳定度", Integer.toString(stability - c.profile().stability()), Board.BAD);
        if (TribulationClient.recovering()) tip.text("渡劫失败后还在调息。", Board.BAD);
        if (!idle(c)) tip.text("先停下打坐。", Board.BAD);
    }

    static Tip tip(PanelContext c) {
        var advancement = c.currentStage().flatMap(s -> s.advancement()).orElse(null);
        if (advancement == null) return Tip.of("突破", c.releaseCeiling() ? "已是目前最高的境界" : "").icon("up");
        var p = c.profile();
        var tip = Tip.of("突破", "下一步 " + c.stageName(advancement.targetRealm(), advancement.targetStage()).getString()).icon("up");
        long cap = c.currentStage().get().cultivationCap().orElse(0L);
        tip.pair("修为", p.cultivationProgress() + " / " + cap, p.cultivationProgress() >= cap ? 0xff9fe8c8 : Board.BAD);
        tip.pair("稳定度", p.stability() + " / " + advancement.requiredStability(), p.stability() >= advancement.requiredStability() ? 0xff9fe8c8 : Board.BAD);
        if (advancement.stabilityCost() > 0) tip.pair("耗稳定度", Integer.toString(advancement.stabilityCost()));
        tip.rule();
        for (var choice : choices(c)) tip.text(choice.name + (choice.action == null && !choice.note.isEmpty() ? "：" + choice.note : ""));
        return tip;
    }
}
