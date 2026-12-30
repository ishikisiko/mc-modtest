package com.example.yuanxian.client.hmenu;

import static com.example.yuanxian.story.net.FirstCraftIntentPayload.Action.CLAIM;
import static com.example.yuanxian.story.net.FirstCraftIntentPayload.Action.STOP;
import static com.example.yuanxian.story.net.FirstCraftIntentPayload.Action.TRACK;

import com.example.yuanxian.client.cultivation.panel.PanelContext;
import com.example.yuanxian.client.hmenu.Skin.Node;
import com.example.yuanxian.client.hmenu.Skin.Tile;
import com.example.yuanxian.client.story.ClientFirstCrafts;
import com.example.yuanxian.cultivation.data.RealmStageDefinition;
import com.example.yuanxian.sim.runtime.commerce.CommerceInventory;
import com.example.yuanxian.sim.runtime.net.MentorCancelPayload;
import com.example.yuanxian.story.craft.FirstCraft;
import com.example.yuanxian.story.net.FirstCraftIntentPayload;
import com.example.yuanxian.story.realm.RealmIdentity;
import com.mojang.blaze3d.platform.NativeImage;
import java.awt.geom.Path2D;
import java.util.List;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** 行迹：从凡人到化神的十九步排在五重山上，下面是入门任务和委托远征。 */
final class TrailPage extends MenuPage {
    /** 山路上的一步。page 是手册里讲它的那一页。 */
    private record Step(String name, String icon, int ridge, String how, List<String> items, String page, boolean big, String stage) { }

    private static Step step(String name, String icon, int ridge, String how, String items, String page, boolean big, String stage) {
        return new Step(name, icon, ridge, how, List.of(items.split(" ")), page, big, stage);
    }

    private static final List<Step> STEPS = List.of(
            step("觉醒灵根", "timind", 0, "在自身页觉醒灵根，自动学会《基础吐纳诀》。", "spirit_testing_stele", "initiation", false, "root"),
            step("确认天命", "s0", 0, "在自身页的点数上限内任选天命，空选也算。确认后才有炼丹和炼器资质。", "technique_inheritance_stele", "fates_and_skills", false, "fates"),
            step("踏入炼气", "xw", 0, "打坐修到炼气一层。", "basic_breathing_manual", "cultivation_loop", true, "qi_refining_1"),
            step("炼气三层", "sit", 0, "继续打坐，前三层自动突破，大约五分钟。", "basic_breathing_manual", "cultivation_loop", false, "qi_refining_3"),
            step("炼气四层", "friend", 0, "服下开脉丹，站着别动 10 秒。", "pill_stage_qi", "alchemy", false, "qi_refining_4"),
            step("炼气七层", "friend", 0, "再服一颗开脉丹。", "pill_stage_qi", "alchemy", false, "qi_refining_7"),
            step("炼气九层", "sit", 0, "修到炼气最后一层。", "medium_grade_spirit_stone", "cultivation_loop", false, "qi_refining_9"),
            step("筑基", "wd", 1, "长按右键服筑基丹。想渡天道雷劫，拿中品以上筑基丹到露天平地，潜行长按右键 1 秒。", "pill_zhuji", "foundation_pills", true, "foundation_early"),
            step("筑基中期", "friend", 1, "服下拓基丹。自己炼需要青铜丹炉阵。", "pill_stage_foundation", "alchemy", false, "foundation_middle"),
            step("筑基后期", "friend", 1, "再服一颗拓基丹。", "pill_stage_foundation", "alchemy", false, "foundation_late"),
            step("结丹", "pill", 2, "备一颗凝金丹，到露天平地，在「自身 → 突破」选择金丹品级。上品要扛 12 道雷。", "pill_ningjin", "tribulation", true, "golden_early"),
            step("金丹中期", "friend", 2, "服下淬金丹。", "pill_stage_golden", "cultivation_loop", false, "golden_middle"),
            step("金丹后期", "friend", 2, "修为和稳定度都满之后，手持淬金丹长按右键，站着别动。", "pill_stage_golden", "cultivation_loop", false, "golden_late"),
            step("结婴", "cave", 3, "在「自身 → 突破」选择服凝婴丹、炼化妖丹或斩心魔。前两种要把丹拿在主手。", "pill_ningying beast_core_wood_golden_core_rare", "cultivation_loop", true, "nascent_early"),
            step("元婴中期", "friend", 3, "服下育婴丹。", "pill_stage_nascent", "cultivation_loop", false, "nascent_middle"),
            step("元婴后期", "friend", 3, "再服一颗育婴丹。", "pill_stage_nascent", "cultivation_loop", false, "nascent_late"),
            step("化神", "s4", 4, "带着完整元婴，备一颗化神丹，到露天平地渡化神雷劫。", "pill_huashen", "tribulation", true, "spirit_early"),
            step("化神中期", "friend", 4, "服下炼神丹。", "pill_stage_spirit", "cultivation_loop", false, "spirit_middle"),
            step("化神后期", "friend", 4, "再服一颗炼神丹。目前最高的境界。", "pill_stage_spirit", "cultivation_loop", false, "spirit_late"));
    private static final List<String> STAGES = List.of("mortal_unawakened", "mortal_qi_sensed", "qi_refining_1", "qi_refining_2", "qi_refining_3", "qi_refining_4",
            "qi_refining_5", "qi_refining_6", "qi_refining_7", "qi_refining_8", "qi_refining_9", "foundation_early", "foundation_middle", "foundation_late",
            "golden_early", "golden_middle", "golden_late", "nascent_early", "nascent_middle", "nascent_late", "spirit_early", "spirit_middle", "spirit_late");
    /** 每重山对应的去处和要备的东西。 */
    private static final String[][] PLACES = {{"东荒", "下大矿洞备齐铁、铜和玄铁"}, {"灵岳、北原、下界", "采白青金锭的料和寒铁"},
            {"东海、西漠、末地", "东海采潮晶，西漠挖雷砂，末地外岛采星露草"}, {"南疆、魔域", "南疆挖木珀，魔域打元婴妖丹"}, {"中州", "炼三种化神锭，学《御空诀》"}};

    // 山脊线：基准高、起伏、宽窄、种子、两端抬升。着色器照这条线着色，节点和路也踩在上面。
    private static final double[][] RIDGES = {{716, 58, 170, 3.1, 14}, {606, 84, 215, 8.3, 20}, {500, 96, 190, 14.2, 52}, {404, 96, 200, 21.4, 96}, {316, 70, 150, 5.7, 150}};
    private static final double[][] PLACED = {{60, 215, 372, 522, 680, 850, 1020}, {960, 730, 500}, {250, 470, 720}, {900, 690, 455}, {330, 480, 640}};
    private static final double[][] AT = new double[STEPS.size()][];

    static {
        int[] used = new int[RIDGES.length];
        for (int i = 0; i < AT.length; i++) {
            var step = STEPS.get(i);
            double x = PLACED[step.ridge][used[step.ridge]++];
            AT[i] = new double[]{x, ridge(step.ridge, x) - (step.big ? 30 : 16)};
        }
    }

    private static final int CRAFTS = -1, EXPEDITION = -2, UNSET = -3, MENTOR = -4;
    private static DynamicTexture ridges;
    private static double ridgesLeft;
    private int chosen = UNSET;

    TrailPage(HMenuScreen menu) { super(menu); }

    @Override void open() { chosen = ClientFirstCrafts.hasReward() || ClientFirstCrafts.progress().tracked() != null ? CRAFTS : UNSET; }

    private static double hash(double i, double seed) {
        double q = Math.sin(i * 127.1 + seed * 311.7) * 43758.5453;
        return q - Math.floor(q);
    }

    private static double noise(double x, double seed) {
        double i = Math.floor(x), f = x - i, u = f * f * (3 - 2 * f);
        return hash(i, seed) * (1 - u) + hash(i + 1, seed) * u;
    }

    private static double fold(double n) { return 1 - Math.abs(2 * n - 1); }

    static double ridge(int i, double x) {
        double[] r = RIDGES[i];
        double width = r[2], seed = r[3];
        double v = .62 * fold(noise(x / width, seed)) + .26 * fold(noise(x / width * 2.3, seed + 3)) + .10 * noise(x / width * 6.1, seed + 5)
                + .04 * noise(x / width * 15, seed + 7);
        double y = r[0] - r[1] * (v - .3) + r[4] * Math.pow(Math.abs(x - 600) / 600, 2);
        if (i == 4) y -= 150 * Math.exp(-Math.pow((x - 640) / 135, 2));
        if (i == 3) y -= 46 * Math.exp(-Math.pow((x - 470) / 170, 2));
        return y;
    }

    /** 一行一重山，每个像素存这一列的山脊高。 */
    @Override int texture() {
        double left = menu.skin().left;
        if (ridges == null || ridgesLeft != left) {
            if (ridges == null) ridges = new DynamicTexture(Layers.WIDTH, RIDGES.length, false);
            NativeImage image = ridges.getPixels();
            for (int i = 0; i < RIDGES.length; i++) for (int x = 0; x < Layers.WIDTH; x++) {
                int v = (int) Math.round(Math.clamp(ridge(i, x - left) / Layers.HEIGHT, 0, 1) * 65535);
                image.setPixelRGBA(x, i, 0xff000000 | (v & 255) << 8 | v >> 8);
            }
            ridges.upload();
            ridgesLeft = left;
        }
        return ridges.getId();
    }

    /** 沿着山脊走，换山时绕到外侧再上去。 */
    private static Path2D road(double left, int from, int to) {
        var path = new Path2D.Double();
        for (int j = from; j < to; j++) {
            int here = STEPS.get(j).ridge, next = STEPS.get(j + 1).ridge;
            double x0 = AT[j][0], x1 = AT[j + 1][0], y0 = ridge(here, x0) - 7, y1 = ridge(next, x1) - 7;
            if (j == from) path.moveTo(left + x0, y0);
            if (here == next) {
                int n = (int) Math.ceil(Math.abs(x1 - x0) / 6);
                for (int k = 0; k <= n; k++) {
                    double x = x0 + (x1 - x0) * k / n;
                    path.lineTo(left + x, ridge(here, x) - 7);
                }
            } else {
                int side = x0 > 600 ? 1 : -1;
                double u = Math.clamp((side > 0 ? Math.max(x0, x1) : Math.min(x0, x1)) + side * 86, -20, 1140);
                path.curveTo(left + u, y0 - 6, left + u, y1 + 10, left + x1, y1);
            }
        }
        return path;
    }

    private static Path2D crest(double left, int i, double drop, double step) {
        var path = new Path2D.Double();
        for (double x = -16; x <= 1130; x += step) {
            if (x == -16) path.moveTo(left + x, ridge(i, x) + drop);
            else path.lineTo(left + x, ridge(i, x) + drop);
        }
        return path;
    }

    /** 铜镜背上铸出来的山。漆盒的山由着色器画。 */
    private static void mountains(Layers g, Skin skin, int reached) {
        double left = skin.left;
        g.clip(new java.awt.geom.Rectangle2D.Double(66, 62, 1146, 740));
        g.groove(Draw.circle(left + 640, 196, 118), 5, 34, 1.2);
        g.relief(Draw.circle(left + 640, 196, 112), 40, 2);
        for (int i = RIDGES.length - 1; i >= 0; i--) {
            boolean on = i <= reached;
            var line = crest(left, i, 0, 4);
            var body = new Path2D.Double(line);
            body.lineTo(left + 1130, 810);
            body.lineTo(left - 16, 810);
            body.closePath();
            g.cut(body, 0);
            g.relief(body, -9 - (4 - i) * 2.5, 1.6);
            g.groove(line, 4, on ? 36 : 20, 1.1);
            g.groove(crest(left, i, 10, 6), 1.6, on ? 20 : 8, .5);
            g.groove(crest(left, i, 18, 6), 1.4, on ? 14 : 4, .5);
            var strokes = new Path2D.Double();
            for (double x = -10; x < 1126; x += 15) {
                double y = ridge(i, x) + 26, h = 16 + 26 * noise(x / 40, i + 2);
                strokes.moveTo(left + x, y);
                strokes.quadTo(left + x + 5, y + h * .5, left + x + 1, y + h);
            }
            g.groove(strokes, 1.5, on ? 13 : 5, .4);
            if (on) g.shell(line, "#e8bf74", 1.7);
        }
        g.clip(null);
    }

    private static boolean done(PanelContext c, Step step) {
        var p = c.profile();
        if (p == null) return false;
        return switch (step.stage) {
            case "root" -> p.awakened();
            case "fates" -> c.fates().confirmed();
            default -> STAGES.indexOf(p.stageId().getPath()) >= STAGES.indexOf(step.stage);
        };
    }

    /** 眼下这一步走了多少：按当前小阶段的修为算。 */
    private static double share(PanelContext c) {
        long cap = c.profile() == null ? 0 : c.currentStage().flatMap(RealmStageDefinition::cultivationCap).orElse(0L);
        return cap <= 0 ? 0 : Math.clamp(c.profile().cultivationProgress() / (double) cap, 0, 1);
    }

    private static ItemStack stack(String id) { return new ItemStack(CommerceInventory.item(id.indexOf(':') < 0 ? "yuanxian:" + id : id)); }

    @Override void build(Board b, PanelContext c) {
        double left = b.skin.left, side = left + 1200;
        int now = 0;
        while (now < STEPS.size() && done(c, STEPS.get(now))) now++;
        if (chosen == UNSET || chosen == MENTOR && menu.mentorNotes.roster().task().isEmpty())
            chosen = Math.min(now, STEPS.size() - 1);
        int reached = STEPS.get(Math.min(now, STEPS.size() - 1)).ridge, walked = now;
        b.reached = reached;
        if (!b.skin.lacquer()) b.custom("mountains " + reached, (g, skin) -> mountains(g, skin, reached));
        b.custom("road " + walked, (g, skin) -> {
            if (walked > 1) g.shell(road(skin.left, 0, walked - 1), skin.accent, 4);
            if (walked < STEPS.size()) g.dots(road(skin.left, Math.max(0, walked - 1), STEPS.size() - 1), 4, 11, .85);
        });
        for (int i = 0; i < STEPS.size(); i++) {
            var step = STEPS.get(i);
            boolean done = done(c, step), here = i == now;
            double x = left + AT[i][0], y = AT[i][1], r = (step.big ? 30 : 16) + (here ? 8 : 0);
            b.node(x, y, r, step.icon, Node.PLAIN.zoom(1.36).on(done || here).dim(!done && !here).marked().now(here));
            if (step.big || here || i == chosen) {
                var name = b.text(x, y + r + 10, step.name, here ? 26 : 22).centre().plate();
                if (here || i == chosen) name.color(Board.ACCENT);
                else if (!done) name.color(Tip.argb(b.skin.dim));
            }
            if (i == chosen) b.custom("pick " + i + here, (g, skin) -> skin.select(g, Draw.circle(x, y, r + 9)));
            int at = i;
            b.circle(x, y, r + 6).tip(() -> tip(step, done ? "已完成" : here ? "下一步" : "还没到")).click(() -> chosen = at);
        }
        cards(b, left);
        b.panel(left + 1160, 64, 500, 952);
        if (chosen == CRAFTS) crafts(b, side);
        else if (chosen == EXPEDITION) expedition(b, side);
        else if (chosen == MENTOR) mentor(b, side);
        else step(b, c, side, chosen, now);
    }

    private static Tip tip(Step step, String state) {
        var tip = Tip.of(step.name, state).icon(step.icon).text(step.how);
        for (String id : step.items) tip.pair("要用的东西", stack(id).getHoverName().getString());
        return tip;
    }

    private void cards(Board b, double left) {
        var progress = ClientFirstCrafts.progress();
        b.tile(left, 812, 560, 204, chosen == CRAFTS ? Tile.ON : Tile.PLAIN);
        b.text(left + 24, 832, "入门任务", 28).title();
        b.spot(left, 812, 560, 204).click(() -> chosen = CRAFTS);
        int claimed = 0;
        for (var task : FirstCraft.values()) {
            boolean done = progress.done(task), paid = progress.paid(task);
            if (paid) claimed++;
            double x = left + 24 + task.ordinal() * 108;
            b.tile(x, 884, 96, 96, progress.tracked() == task ? Tile.ON : done && !paid ? Tile.HALF : Tile.PLAIN);
            b.item(new ItemStack(task.product()), x + 14, 898, 68, paid ? .45 : 1);
            if (done && !paid) b.custom("due " + x, (g, skin) -> g.glow(Draw.circle(x + 90, 890, 8), "#f0705c", .95, 0, 0));
            b.spot(x, 884, 96, 96).tip(() -> Tip.of(new ItemStack(task.product()))).click(() -> chosen = CRAFTS);
        }
        var tracked = progress.tracked();
        double tx = left + 366;
        if (ClientFirstCrafts.hasReward()) b.text(tx, 932, "有奖励可领", 25).middle().color(Board.ACCENT).shrink(180);
        else if (tracked != null) {
            b.dim(tx, 892, "正在追踪", 21);
            b.text(tx, 924, tracked.title, 23).shrink(180);
        } else b.text(tx, 932, claimed, 44).title().middle().tail("/ " + FirstCraft.values().length, 24, Tip.argb(b.skin.dim));
        var task = menu.mentorNotes.roster().task();
        boolean split = !task.isEmpty();
        double width = split ? 244 : 560;
        b.tile(left + 580, 812, width, 204, chosen == EXPEDITION ? Tile.ON : Tile.PLAIN);
        if (!split) b.icon("fort", left + 660, 932, 88);
        b.text(left + 604, 832, "委托远征", 28).title();
        b.text(left + (split ? 604 : 740), 932, away() ? "正在远征" : "在千机阁江湖榜接委托", 24)
                .middle().within(split ? 196 : 360).lines(2).color(away() ? Board.ACCENT : Tip.argb(b.skin.dim));
        b.spot(left + 580, 812, width, 204).click(() -> chosen = EXPEDITION);
        if (split) {
            b.tile(left + 844, 812, 296, 204, chosen == MENTOR ? Tile.ON : Tile.PLAIN);
            b.accent(left + 868, 832, "师门托付", 28);
            b.icon("master", left + 1090, 850, 42);
            b.text(left + 868, 934, task.getFirst(), 23).middle().within(248).lines(3);
            b.spot(left + 844, 812, 296, 204).tip(() -> {
                var tip = Tip.of("师门托付");
                task.forEach(tip::text);
                return tip;
            }).click(() -> chosen = MENTOR);
        }
    }

    private void mentor(Board b, double x) {
        var snapshot = menu.mentorNotes.snapshot();
        var roster = snapshot.mentorship().roster();
        var target = MentorPage.person(snapshot, roster.targetId());
        b.text(x, 104, "师门托付", 44).title();
        if (target != null) {
            WorldPage.portrait(b, target, x + 374, 132, 44);
            b.spot(x + 328, 86, 92, 92).tip(target.name());
        }
        b.line(x, 194, x + 420, 194);
        var task = roster.task();
        double step = Math.min(124, (roster.orderSerial() > 0 ? 530.0 : 620.0) / Math.max(1, task.size()));
        for (int i = 0; i < task.size(); i++) {
            String text = task.get(i);
            double y = 220 + i * step;
            b.text(x, y, text, 23).within(420).lines((int) (step / 36)).color(i == 0 ? Board.ACCENT : 0xffe8e4dd);
            b.spot(x, y, 420, step).tip(() -> Tip.of("师门托付").text(text));
        }
        if (roster.orderSerial() > 0 && !task.isEmpty()) {
            b.button(x, 770, 420, 62, false);
            b.text(x + 210, 801, "放弃托付", 26).centre().middle();
            b.spot(x, 770, 420, 62).click(() -> menu.popup(new Popup("放弃「" + task.getFirst() + "」？",
                    x, 680, 1, List.of(
                    new Popup.Entry("back", "保留托付", "", true, null, () -> {}),
                    new Popup.Entry("scroll", "确认放弃", "物品会留在背包里", true, null, () ->
                            PacketDistributor.sendToServer(new MentorCancelPayload(roster.orderSerial())))))));
        }
        if (roster.targetId() >= 0) MentorTracker.button(b, menu, x, snapshot, target);
    }

    private void step(Board b, PanelContext c, double x, int index, int now) {
        var step = STEPS.get(index);
        boolean done = done(c, step), here = index == now;
        b.node(x + 210, 206, 92, step.icon, Node.PLAIN.large().zoom(1.2).on(done || here).dim(!done && !here).gauge(done ? 1 : here ? share(c) : 0, b.skin.accent));
        b.circle(x + 210, 206, 100).tip(() -> {
            var tip = tip(step, done ? "已完成" : here ? "下一步" : "还没到");
            if (here && c.profile() != null) tip.rule().pair("眼下的修为", c.progressValue());
            return tip;
        });
        b.text(x + 210, 322, step.name, 54).title().centre();
        b.text(x + 210, 400, done ? "已完成" : here ? "下一步" : "还没到", 25).centre().color(here ? Board.ACCENT : Tip.argb(b.skin.dim));
        b.text(x, 448, step.how, 26).within(420).lines(4);
        b.line(x, 612, x + 420, 612);
        for (int i = 0; i < step.items.size(); i++) {
            var item = stack(step.items.get(i));
            b.tile(x + i * 112, 648, 96, 96, Tile.PLAIN);
            b.item(item, x + i * 112 + 14, 662, 68);
            b.spot(x + i * 112, 648, 96, 96).tip(() -> Tip.of(item));
        }
        double tx = x + step.items.size() * 112 + 14, room = 420 - (tx - x);
        b.text(tx, 678, stack(step.items.getFirst()).getHoverName().getString(), 27).shrink(room);
        if (step.items.size() > 1) b.dim(tx, 714, "或 " + stack(step.items.get(1)).getHoverName().getString(), 21).shrink(room);
        else if (step.items.getFirst().startsWith("pill")) b.dim(tx, 714, "自炼或向商行限购", 21);
        String[] place = PLACES[step.ridge];
        b.icon("map", x + 26, 806, 42);
        b.text(x + 70, 806, place[0], 27).middle();
        b.dim(x + 70, 832, place[1], 22).within(350).lines(2);
        b.button(x, 928, 420, 60, false);
        b.icon("book", x + 130, 958, 34);
        b.text(x + 232, 958, "翻到手册", 27).middle().centre();
        b.spot(x, 928, 420, 60).click(() -> menu.article("getting_started/" + step.page));
    }

    private void crafts(Board b, double x) {
        var progress = ClientFirstCrafts.progress();
        b.text(x, 92, "入门任务", 46).title();
        if (ClientFirstCrafts.inventoryFull()) b.text(x + 420, 120, "背包空间不足", 23).middle().right().color(Board.BAD);
        for (var task : FirstCraft.values()) {
            double y = 176 + task.ordinal() * 272;
            boolean done = progress.done(task), paid = progress.paid(task), tracked = progress.tracked() == task;
            var product = new ItemStack(task.product());
            if (task.ordinal() > 0) b.line(x, y - 36, x + 420, y - 36);
            b.tile(x, y, 112, 112, tracked ? Tile.ON : done && !paid ? Tile.HALF : Tile.PLAIN);
            b.item(product, x + 16, y + 16, 80, paid ? .45 : 1);
            b.spot(x, y, 112, 112).tip(() -> {
                var tip = Tip.of(product);
                if (tracked) {
                    String next = ClientFirstCrafts.hint().step().text;
                    if (!next.isEmpty()) tip.rule().text("下一步：" + next, Board.ACCENT);
                }
                return tip;
            });
            b.text(x + 136, y + 2, task.title, 29);
            int i = 0;
            for (var reward : task.rewards()) {
                var gift = new ItemStack(CommerceInventory.item(reward.item()), reward.count());
                double gx = x + 136 + i++ * 82;
                b.tile(gx, y + 52, 60, 60, Tile.PLAIN);
                b.item(gift.copyWithCount(1), gx + 8, y + 60, 44, paid ? .45 : 1);
                b.cap(gx + 56, y + 106, String.valueOf(reward.count()), 18);
                b.spot(gx, y + 52, 60, 60).tip(() -> Tip.of(gift));
            }
            if (paid) {
                b.text(x + 210, y + 163, "已领取", 26).middle().centre().color(Tip.argb(b.skin.dim));
                continue;
            }
            b.button(x, y + 134, 420, 58, done || tracked);
            var label = b.text(x + 210, y + 163, done ? "领取奖励" : tracked ? "取消追踪" : "追踪", 26).middle().centre();
            if (done || tracked) label.color(Board.ACCENT);
            b.spot(x, y + 134, 420, 58).click(() -> {
                PacketDistributor.sendToServer(new FirstCraftIntentPayload(task, done ? CLAIM : tracked ? STOP : TRACK));
                // 开始追踪后要照着画面上的提示去做，面板先收起来。
                if (!done && !tracked) menu.onClose();
            });
        }
    }

    /** 还留在个人秘境里的角色，要有路可以出来。 */
    private static boolean secluded() {
        var player = mc().player;
        return player != null && RealmIdentity.owner(player.level().dimension().location().toString()).filter(player.getUUID()::equals).isPresent();
    }

    private static boolean away() {
        var level = mc().level;
        return level != null && level.dimension().location().toString().startsWith("yuanxian:expedition/");
    }

    private void expedition(Board b, double x) {
        boolean away = away();
        b.node(x + 210, 196, 82, "fort", Node.PLAIN.large().zoom(1.2).on(away));
        b.text(x + 210, 300, "委托远征", 52).title().centre();
        if (away) b.text(x + 210, 378, "正在远征", 25).centre().color(Board.ACCENT);
        String[][] rules = {{"foe", "清掉沿途守敌，屏幕上方有进度条。"}, {"target", "到出口的磁石验核，回千机阁江湖榜领报酬。"}, {"life", "暂离要站定 6 秒，进度会保留 24 小时。"}};
        for (int i = 0; i < rules.length; i++) {
            b.icon(rules[i][0], x + 26, 470 + i * 112, 44);
            b.text(x + 72, 470 + i * 112, rules[i][1], 24).within(348).lines(2).middle();
        }
        b.line(x, 820, x + 420, 820);
        if (secluded()) {
            order(b, x, 928, "返回原世界", "qianzhen leave", "离开个人秘境，进度会保留");
            return;
        }
        order(b, x, 856, away ? "暂离远征" : "远征状态", away ? "expedition leave" : "expedition status", away ? "站定 6 秒后离开，进度保留 24 小时" : "签发地、境界和救援余量");
        order(b, x, 928, away ? "出口验核" : "进入远征", away ? "expedition finish" : "expedition enter", away ? "站在出口的磁石旁边再点" : "先在千机阁江湖榜接下委托");
    }

    private void order(Board b, double x, double y, String name, String command, String tip) {
        b.button(x, y, 420, 60, false);
        b.text(x + 210, y + 30, name, 27).middle().centre();
        b.spot(x, y, 420, 60).tip(tip).click(() -> {
            var connection = mc().getConnection();
            if (connection == null) return;
            connection.sendCommand(command);
            menu.onClose();
        });
    }
}
