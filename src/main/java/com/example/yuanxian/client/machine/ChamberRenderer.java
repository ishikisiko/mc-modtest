package com.example.yuanxian.client.machine;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.alchemy.array.AlchemyArrayBlockEntity;
import com.example.yuanxian.client.arrayterminal.ArrayTerminalProjection;
import com.example.yuanxian.forging.array.ForgingArrayBlock;
import com.example.yuanxian.forging.array.ForgingArrayBlockEntity;
import com.example.yuanxian.forging.array.ForgingArrayRules;
import com.example.yuanxian.machine.ChamberContent;
import com.example.yuanxian.machine.ChamberEntity;
import com.example.yuanxian.talisman.array.TalismanArrayEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
public final class ChamberRenderer implements BlockEntityRenderer<ChamberEntity> {
    private record Surface(RenderType material, int grid, int wall, int edge, int panel, int recess, int jade) {
        Surface(String atlas, int grid, int wall, int edge, int panel, int recess, int jade) {
            this(RenderType.entityCutoutNoCull(ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID,
                    "textures/block/" + atlas + ".png")), grid, wall, edge, panel, recess, jade);
        }
    }

    private static final Surface TALISMAN = new Surface("talisman_array", 4, 1, 2, 7, 0, 8);
    private static final Surface[] DING = {
        new Surface("forging_array_formed", 4, 8, 9, 0, 7, 5),
        new Surface("forging_array_expanded", 8, 16, 17, 0, 25, 17),
        new Surface("forging_array_expanded", 8, 21, 20, 29, 33, 35)
    };
    private static final Surface[] FURNACE = {
        new Surface("alchemy_casting_bronze", 8, 32, 21, 12, 1, 14),
        new Surface("alchemy_casting_return_flame", 8, 32, 21, 12, 1, 14),
        new Surface("alchemy_casting_condensing", 8, 32, 21, 31, 24, 30)
    };
    private static final int[] STONE_INSETS = {0xFFA884BE, 0xFF75B1BD, 0xFF99C2A2};
    private final ItemRenderer items;

    public ChamberRenderer(BlockEntityRendererProvider.Context context) { items = context.getItemRenderer(); }

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ChamberContent.ENTITY.get(), ChamberRenderer::new);
    }

    @Override public void render(ChamberEntity chamber, float partial, PoseStack pose, MultiBufferSource buffers,
            int light, int overlay) {
        var host = chamber.presentation();
        if (host instanceof ForgingArrayBlockEntity) return; // The ding draws one continuous apron.
        if (host instanceof net.minecraft.world.level.block.entity.BlockEntity controller
                && ArrayTerminalProjection.showingOtherForm(controller.getBlockPos())) return;
        pose.pushPose();
        pose.translate(.5, 0, .5);
        pose.mulPose(Axis.YP.rotationDegrees(-chamber.outward().toYRot()));
        if (host instanceof TalismanArrayEntity) {
            var pen = new Panel(pose.last(), buffers.getBuffer(TALISMAN.material()), TALISMAN, light, overlay);
            pen.door(chamber.mode(), .476f, .56f, .44f);
        } else if (host instanceof AlchemyArrayBlockEntity furnace) {
            var palette = FURNACE[furnace.tier().ordinal() - 1];
            var pen = new Panel(pose.last(), buffers.getBuffer(palette.material()), palette, light, overlay);
            pen.door(chamber.mode(), .79f, .55f, .61f);
        } else {
            pose.translate(0, .5, 0);
            pose.mulPose(Axis.YP.rotationDegrees(180));
            items.renderStatic(new ItemStack(ChamberContent.BLOCK.get()), ItemDisplayContext.NONE,
                    light, overlay, pose, buffers, chamber.getLevel(), chamber.getBlockPos().hashCode());
        }
        pose.popPose();
    }

    public static void drawApron(ForgingArrayBlockEntity ding, PoseStack pose, MultiBufferSource buffers,
            int light, int overlay) {
        var level = ding.getLevel();
        if (level == null || !ding.formed()) return;
        var palette = DING[ding.tier().ordinal() - 1];
        var out = buffers.getBuffer(palette.material());
        BlockPos origin = ding.getBlockPos();
        for (var seat : ding.chamberSeats(false)) {
            var installed = level.getBlockEntity(seat.pos()) instanceof ChamberEntity chamber && seat.faces(chamber.outward())
                    ? chamber : null;
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                if (!seat.faces(direction)) continue;
                var pos = seat.pos().subtract(origin);
                pose.pushPose();
                pose.translate(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
                pose.mulPose(Axis.YP.rotationDegrees(-direction.toYRot()));
                forgePanel(pose.last(), out, palette, installed != null && installed.outward() == direction ? installed.mode() : null,
                        light, overlay, 255);
                pose.popPose();
            }
        }
    }

    public static void previewApron(Direction front, ForgingArrayRules.Tier tier, PoseStack pose,
            MultiBufferSource.BufferSource buffers, int light, int overlay) {
        var palette = DING[tier.ordinal() - 1];
        var type = RenderType.entityTranslucent(ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID,
                tier == ForgingArrayRules.Tier.BASE ? "textures/block/forging_array_formed.png"
                        : "textures/block/forging_array_expanded.png"));
        var out = buffers.getBuffer(type);
        for (var seat : com.example.yuanxian.forging.array.ForgingArrayPattern.chamberSeats(BlockPos.ZERO, front, tier)) {
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                if (!seat.faces(direction)) continue;
                pose.pushPose();
                pose.translate(seat.pos().getX() + .5, seat.pos().getY(), seat.pos().getZ() + .5);
                pose.mulPose(Axis.YP.rotationDegrees(-direction.toYRot()));
                forgePanel(pose.last(), out, palette, null, light, overlay, 174);
                pose.popPose();
            }
        }
        buffers.endBatch(type);
    }

    private static void forgePanel(PoseStack.Pose pose, VertexConsumer out, Surface palette, ChamberEntity.Mode mode,
            int light, int overlay, int alpha) {
        var pen = new Panel(pose, out, palette, light, overlay, alpha);
        pen.rect(0, .507f, 1, .98f, .501f, palette.wall());
        pen.rect(0, .105f, 1, .046f, .502f, palette.edge());
        pen.rect(0, .857f, 1, .059f, .502f, palette.edge());
        pen.rect(0, .930f, 1, .025f, .504f, palette.edge());
        pen.door(mode, .49f, .80f, .59f);
    }

    private record Panel(PoseStack.Pose pose, VertexConsumer out, Surface surface, int light, int overlay, int alpha) {
        Panel(PoseStack.Pose pose, VertexConsumer out, Surface surface, int light, int overlay) {
            this(pose, out, surface, light, overlay, 255);
        }
        void door(ChamberEntity.Mode mode, float y, float width, float height) {
            rect(0, y, width, height, .505f, surface.edge());
            rect(0, y, width * .90f, height * .88f, .507f, surface.panel());
            if (mode == null) {
                rect(0, y, width * .48f, .033f, .509f, surface.jade());
                return;
            }
            rect(0, y, width * .74f, height * .68f, .509f, surface.recess());
            for (float sign : new float[]{-1, 1}) {
                rect(sign * width * .415f, y + height * .33f, .028f, .029f, .511f, surface.edge());
                rect(sign * width * .415f, y - height * .33f, .028f, .029f, .511f, surface.edge());
            }
            switch (mode) {
                case INPUT -> {
                    rect(0, y + height * .155f, width * .60f, .037f, .511f, surface.wall());
                    rect(0, y - height * .172f, width * .61f, .049f, .512f, surface.edge());
                    rect(0, y + height * .24f, width * .25f, .016f, .513f, surface.jade());
                }
                case OUTPUT -> {
                    for (int i = -2; i <= 2; i++)
                        rect(width * .115f * i, y + height * .025f, .025f, height * .33f, .511f, surface.edge());
                    rect(0, y - height * .19f, width * .61f, .037f, .512f, surface.wall());
                }
                case SPIRIT -> {
                    for (int i = 0; i < 3; i++) {
                        float x = (i - 1) * width * .22f;
                        rect(x, y, width * .175f, height * .35f, .512f, surface.wall());
                        diamond(x, y, Math.min(width * .072f, height * .14f), STONE_INSETS[i]);
                    }
                    rect(0, y - height * .24f, width * .54f, .015f, .513f, surface.jade());
                }
            }
        }

        void rect(float x, float y, float w, float h, float z, int material) {
            quad(new float[]{x - w / 2, y - h / 2, x + w / 2, y - h / 2,
                    x + w / 2, y + h / 2, x - w / 2, y + h / 2}, z, material, 0xFFFFFFFF);
        }

        void diamond(float x, float y, float r, int color) {
            quad(new float[]{x - r, y, x, y - r, x + r, y, x, y + r},
                    .514f, surface.edge(), color);
        }

        private void quad(float[] xy, float z, int material, int color) {
            float tile = 1f / surface.grid(), inset = tile / 32f;
            float u = material % surface.grid() * tile, v = material / surface.grid() * tile;
            for (int i = 0; i < 4; i++) {
                out.addVertex(pose, xy[i * 2], xy[i * 2 + 1], z).setColor((alpha << 24) | (color & 0xffffff))
                        .setUv(u + (i == 1 || i == 2 ? tile - inset : inset), v + (i < 2 ? tile - inset : inset))
                        .setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, 1);
            }
        }
    }
}
