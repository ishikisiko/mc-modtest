package com.example.yuanxian.client.tempering;

import static com.example.yuanxian.tempering.TubMenu.TEXT;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.client.workstation.MachineArt.Face;
import com.example.yuanxian.client.workstation.MachineControl;
import com.example.yuanxian.client.workstation.WorkstationScreen;
import com.example.yuanxian.forging.ForgingIngredients;
import com.example.yuanxian.tempering.BodyTempering;
import com.example.yuanxian.tempering.BodyTempering.Part;
import com.example.yuanxian.tempering.TemperingRules;
import com.example.yuanxian.tempering.TubBlock;
import com.example.yuanxian.tempering.TubBlock.Bath;
import com.example.yuanxian.tempering.TubContent;
import com.example.yuanxian.tempering.TubMenu;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

/** 左边是桶里的自己，右边选部位、看效果、放料。 */
public final class TubScreen extends WorkstationScreen<TubMenu> {
    private static final int VIEW_X = 9, VIEW_Y = 26, VIEW_W = 118, VIEW_H = 119;
    private static final int COLUMN = 134, EFFECT_X = 180, ROW_Y = 26, ROW = 15, NEED_Y = 91;
    private static final int LACK = 0xFF9A3326;
    private final List<Button> parts = new ArrayList<>();
    private Button start;

    public TubScreen(TubMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = TubMenu.WIDTH;
        imageHeight = TubMenu.HEIGHT;
    }

    @Override protected void init() {
        super.init();
        parts.clear();
        for (var part : Part.values())
            parts.add(addRenderableWidget(new MachineControl(leftPos + COLUMN, topPos + ROW_Y + ROW * part.ordinal(), 44, 14,
                    MachineArt.Part.RUNE, TubMenu.name(part), button -> send(part.ordinal()), () -> menu.part() == part)));
        start = control(MachineArt.Part.FIRE, COLUMN, 128, 56, 18, Component.translatable(TEXT + "start"), button -> send(TubMenu.START));
        refresh();
    }

    private void send(int button) {
        if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    @Override protected void containerTick() {
        super.containerTick();
        refresh();
    }

    private void refresh() {
        for (var part : Part.values()) {
            var label = TubMenu.name(part).copy().append(" " + menu.level(part));
            if (!label.equals(parts.get(part.ordinal()).getMessage())) parts.get(part.ordinal()).setMessage(label);
        }
        start.active = problem() == null;
    }

    private boolean full() { return menu.level(menu.part()) >= TemperingRules.get().maximum(); }

    /** 现在不能入浴的原因，能入浴时为 null。 */
    private Component problem() {
        if (full()) return Component.translatable(TEXT + "status.full");
        if (menu.layer() > menu.cap()) return Component.translatable(TEXT + "status.realm", Component.translatable(
                "cultivation.realm.yuanxian." + TemperingRules.get().realms().get(TemperingRules.get().realmOf(menu.layer()))));
        if (menu.bath() != Bath.WATER) return Component.translatable(TEXT + "status.water");
        if (!menu.supplied()) return Component.translatable(TEXT + "status.missing");
        return enoughStones() ? null : Component.translatable(TEXT + "status.stones");
    }

    private boolean enoughStones() {
        return ForgingIngredients.available(TubMenu.STONES, minecraft.player.getInventory().items)
                .compareTo(java.math.BigInteger.valueOf(TemperingRules.get().stones(menu.layer()))) >= 0;
    }

    private static Component effect(Part part, BodyTempering body) {
        double value = switch (part) {
            case SKIN -> body.resistance();
            case BONE -> body.poise();
            case SINEW -> body.dodge();
            case ORGAN -> body.medicine();
        };
        return Component.translatable(TEXT + "effect." + part.key(), Math.round(value * 100));
    }

    @Override protected void renderStation(GuiGraphics g, float partial, int mouseX, int mouseY) {
        casing(g, Face.WOOD);
        MachineArt.bevel(g, leftPos + VIEW_X, topPos + VIEW_Y, VIEW_W, VIEW_H, 0xFF8D877E, 0xFF605951, MachineArt.LIGHT);
        renderBather(g, partial);
        if (!full()) sockets(g);
    }

    /** 四格浴桶拼成整桶，自己站在桶心，腿脚由桶壁挡住；水面最后画，才能透出水下的身子。 */
    private void renderBather(GuiGraphics g, float partial) {
        int x = leftPos + VIEW_X, y = topPos + VIEW_Y;
        g.enableScissor(x + 1, y + 1, x + VIEW_W - 1, y + VIEW_H - 1);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x + VIEW_W / 2f, y + VIEW_H - 27, 120);
        pose.scale(44, -44, 44);
        pose.mulPose(Axis.XP.rotationDegrees(24));
        pose.mulPose(Axis.YP.rotationDegrees((float) (28 * Math.sin((minecraft.level.getGameTime() % 1200 + partial) * Math.PI / 300))));
        Lighting.setupForEntityInInventory();
        tub(g, pose, Bath.EMPTY);
        bather(g, pose, minecraft.player, partial);
        if (menu.bath() != Bath.EMPTY) tub(g, pose, full() || menu.layer() > menu.cap() ? menu.bath() : Bath.of(menu.part()));
        pose.popPose();
        Lighting.setupFor3DItems();
        g.disableScissor();
    }

    private void tub(GuiGraphics g, PoseStack pose, Bath bath) {
        var state = TubContent.TUB.get().defaultBlockState().setValue(TubBlock.FACING, Direction.SOUTH).setValue(TubBlock.BATH, bath);
        for (int corner = 0; corner < 4; corner++) {
            pose.pushPose();
            pose.translate((corner & 1) - 1, 0, (corner >> 1) - 1);
            minecraft.getBlockRenderer().renderSingleBlock(state.setValue(TubBlock.CORNER, corner), pose, g.bufferSource(),
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
            pose.popPose();
        }
        g.flush();
    }

    /** 借玩家自己的模型，面朝火口站好，画完把朝向还回去。 */
    private static void bather(GuiGraphics g, PoseStack pose, LocalPlayer player, float partial) {
        float body = player.yBodyRot, bodyOld = player.yBodyRotO, yaw = player.getYRot(), yawOld = player.yRotO, pitch = player.getXRot(),
                pitchOld = player.xRotO, head = player.yHeadRot, headOld = player.yHeadRotO;
        player.yBodyRot = player.yBodyRotO = player.yHeadRot = player.yHeadRotO = player.yRotO = 0;
        player.setYRot(0);
        player.setXRot(6);
        player.xRotO = 6;
        var dispatcher = net.minecraft.client.Minecraft.getInstance().getEntityRenderDispatcher();
        dispatcher.setRenderShadow(false);
        try {
            dispatcher.render(player, 0, -.3, 0, 0, partial, pose, g.bufferSource(), LightTexture.FULL_BRIGHT);
            g.flush();
        } finally {
            dispatcher.setRenderShadow(true);
            player.yBodyRot = body;
            player.yBodyRotO = bodyOld;
            player.setYRot(yaw);
            player.yRotO = yawOld;
            player.setXRot(pitch);
            player.xRotO = pitchOld;
            player.yHeadRot = head;
            player.yHeadRotO = headOld;
        }
    }

    @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, 10, 8, MachineArt.INK, false);
        var body = menu.body();
        if (body.stage() > 0) {
            var stage = Component.translatable(TEXT + "stage", TubMenu.stage(body.stage()), body.health());
            g.drawString(font, stage, imageWidth - 10 - font.width(stage), 8, MachineArt.COPPER, false);
        }
        for (var part : Part.values())
            g.drawString(font, effect(part, body), EFFECT_X, ROW_Y + 3 + ROW * part.ordinal(),
                    menu.level(part) > 0 ? MachineArt.INK : MachineArt.FAINT, false);
        if (!full()) {
            var rules = TemperingRules.get();
            var next = Component.translatable(TEXT + "next", menu.layer());
            g.drawString(font, next, COLUMN, NEED_Y, MachineArt.INK, false);
            g.drawString(font, effect(menu.part(), body.with(menu.part(), menu.layer())), EFFECT_X, NEED_Y, MachineArt.COPPER, false);
            var herb = sample(TemperingRules.herb(menu.part()), menu.part().ordinal());
            for (int i = 0; i < 2; i++) if (!menu.getSlot(i).hasItem()) hint(g, i, herb);
            if (!menu.getSlot(2).hasItem()) hint(g, 2, sample(rules.carcass(menu.part(), menu.layer()), 0));
            var stone = ForgingIngredients.display(TubMenu.STONES, List.of());
            g.renderItem(stone, TubMenu.SLOT_X + 63, TubMenu.SLOT_Y);
            g.drawString(font, "×" + rules.stones(menu.layer()), TubMenu.SLOT_X + 81, TubMenu.SLOT_Y + 5,
                    enoughStones() ? MachineArt.INK : LACK, false);
        }
        var problem = problem();
        if (problem != null) g.drawString(font, problem, COLUMN + 60, 133, full() ? MachineArt.INK : LACK, false);
    }

    /** renderLabels 已平移到面板左上角，格子提示按屏幕坐标画，先移回去。 */
    private void hint(GuiGraphics g, int slot, ItemStack stack) {
        g.pose().pushPose();
        g.pose().translate(-leftPos, -topPos, 0);
        ingredientHint(g, menu.getSlot(slot), stack, 0x809D958B);
        g.pose().popPose();
    }

    /** 标签里的东西轮流示意，每两秒换一样。 */
    private ItemStack sample(String tag, int offset) {
        var items = members(tag);
        return items.isEmpty() ? ItemStack.EMPTY : new ItemStack(items.get((int) (minecraft.level.getGameTime() / 40 + offset) % items.size()));
    }

    private static List<Item> members(String tag) {
        return BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, ResourceLocation.parse(tag.substring(1))))
                .stream().flatMap(set -> set.stream()).map(holder -> holder.value()).toList();
    }

    private boolean over(int mouseX, int mouseY, int x, int y, int width, int height) {
        return mouseX >= leftPos + x && mouseX < leftPos + x + width && mouseY >= topPos + y && mouseY < topPos + y + height;
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        renderTooltip(g, mouseX, mouseY);
        var lines = detail(mouseX, mouseY);
        if (!lines.isEmpty()) g.renderComponentTooltip(font, lines, mouseX, mouseY);
    }

    private List<Component> detail(int mouseX, int mouseY) {
        var rules = TemperingRules.get();
        var body = menu.body();
        var lines = new ArrayList<Component>();
        if (over(mouseX, mouseY, EFFECT_X, ROW_Y + ROW * Part.SINEW.ordinal(), 74, ROW)) {
            lines.add(effect(Part.SINEW, body));
            lines.add(body.airTicks() > 0 ? Component.translatable(TEXT + "effect.air", body.airTicks() / 20.0)
                    : Component.translatable(TEXT + "effect.air_later", rules.airFrom()));
        } else if (over(mouseX, mouseY, EFFECT_X, ROW_Y + ROW * Part.ORGAN.ordinal(), 74, ROW)) {
            lines.add(effect(Part.ORGAN, body));
            lines.add(Component.translatable(TEXT + "effect.organ_detail"));
        } else if (over(mouseX, mouseY, imageWidth / 2, 3, imageWidth / 2 - 8, 18) && body.stage() < rules.realms().size()) {
            lines.add(Component.translatable(TEXT + "stage_next", (body.stage() + 1) * rules.layersPerRealm(),
                    TubMenu.stage(body.stage() + 1), rules.health().get(body.stage())));
        } else if (!full() && menu.getCarried().isEmpty() && over(mouseX, mouseY, TubMenu.SLOT_X, TubMenu.SLOT_Y, 57, 17)) {
            int slot = (mouseX - leftPos - TubMenu.SLOT_X) / 20;
            if (menu.getSlot(slot).hasItem()) return lines;
            var tag = slot < 2 ? TemperingRules.herb(menu.part()) : rules.carcass(menu.part(), menu.layer());
            lines.add(ForgingIngredients.description(tag).copy().append(" ×" + (slot < 2 ? rules.herbs() : 1)));
            if (slot < 2) {
                members(tag).forEach(item -> lines.add(item.getDescription().copy().withStyle(net.minecraft.ChatFormatting.GRAY)));
                if (menu.boss() != null) lines.add(Component.translatable(TEXT + "boss", ForgingIngredients.description(menu.boss())));
            }
        }
        return lines;
    }

    @EventBusSubscriber(modid = YuanxianMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Registration {
        /** 原版水面贴图偏灰，颜色提亮后叠出来才是药汤本来的颜色。 */
        private static final int[] WATER = {-1, 0x3F76E4, 0xE16C3C, 0xFFF4C4, 0x51B4C8, 0xE0A33B};

        private Registration() {}

        @SubscribeEvent static void screens(RegisterMenuScreensEvent event) { event.register(TubContent.MENU.get(), TubScreen::new); }

        @SubscribeEvent static void renderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(TubContent.SEAT.get(), NoopRenderer::new);
        }

        @SubscribeEvent static void colors(RegisterColorHandlersEvent.Block event) {
            event.register((state, level, pos, tint) -> WATER[state.getValue(TubBlock.BATH).ordinal()], TubContent.TUB.get());
        }
    }
}
