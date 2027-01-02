package com.example.yuanxian.client.entity;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.sect.LiftTheme;
import com.example.yuanxian.sect.SectLiftPlatform;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/** Renders the three themed elevator cars (pavilion / cloud / gear) from the 4x4 pixel-art atlas. */
@OnlyIn(Dist.CLIENT)
public final class SectLiftRenderer extends EntityRenderer<SectLiftPlatform> {
    private static final ResourceLocation ATLAS = ResourceLocation.fromNamespaceAndPath(
            YuanxianMod.MOD_ID, "textures/block/sect_lift/atlas.png");
    private static final int GRID = 4;

    // 4x4 图集索引，与 tools/sect_blueprints/lift_assets.py 严格一致
    private static final int IRON_PLAIN = 0;
    private static final int IRON_FRET = 1;
    private static final int IRON_EDGED = 2;
    private static final int IRON_STUDS = 3;
    private static final int IRON_TICKS = 4;
    private static final int WOOD_PLAIN = 5;
    private static final int SLATE_ROOF = 6;
    private static final int GOLD_PLAIN = 7;
    private static final int BRONZE_PLAIN = 8;
    private static final int BRONZE_FRET = 9;
    private static final int COPPER_PLAIN = 10;
    private static final int TEAL_CLOUD = 11;
    private static final int TEAL_TICKS = 12;
    private static final int JADE_ARRAY = 13;
    private static final int JADE_PLAIN = 14;
    private static final int EMBER_PLAIN = 15;

    public SectLiftRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override public void render(SectLiftPlatform deck, float yaw, float partialTick, PoseStack pose,
                                 MultiBufferSource buffers, int light) {
        float half = deck.width() * .5F;
        float r = half - .04F;
        boolean moving = deck.isTravelling();
        float time = (deck.tickCount + partialTick) * .05F;
        float doorYaw = switch (deck.facing().getOpposite()) {
            case NORTH -> 180F;
            case EAST -> 90F;
            case WEST -> -90F;
            default -> 0F;
        };

        pose.pushPose();
        // 实体脚底位于 0.25 格底板底面，抬升至踏面 y = 0 便于以踏面为基准构筑栏杆与檐顶
        pose.translate(0F, SectLiftPlatform.THICKNESS, 0F);
        pose.mulPose(Axis.YP.rotationDegrees(doorYaw));

        VertexConsumer solid = buffers.getBuffer(RenderType.entityCutoutNoCull(ATLAS));
        VertexConsumer glow = buffers.getBuffer(RenderType.entityTranslucent(ATLAS));

        switch (deck.theme()) {
            case CLOUD -> renderCloud(pose, solid, glow, r, moving, time, light);
            case GEAR -> renderGear(pose, solid, glow, r, moving, (float) Mth.lerp(partialTick, deck.yo, deck.getY()), light);
            default -> renderPavilion(pose, solid, glow, r, moving, time, light);
        }

        pose.popPose();
        super.render(deck, yaw, partialTick, pose, buffers, light);
    }

    /** 方向 A：玄铁灵辇（深玄铁回纹叠台 + 玉青阵盘 + 四角攒尖黛瓦顶 + 运行态防坠光丝）。 */
    private static void renderPavilion(PoseStack pose, VertexConsumer solid, VertexConsumer glow,
                                       float r, boolean moving, float time, int light) {
        var mat = pose.last();
        // 双层玄铁回纹叠台底盘
        box(mat, solid, -r, -.24F, -r, r, 0F, r, IRON_FRET, light, 0xFFFFFFFF);
        box(mat, solid, -(r - .14F), -.36F, -(r - .14F), r - .14F, -.24F, r - .14F, BRONZE_PLAIN, light, 0xFFFFFFFF);
        // 踏面中央玉青阵盘（运行态全亮）
        float arrR = Math.max(.55F, r - .38F);
        int arrLight = moving ? LightTexture.FULL_BRIGHT : light;
        int arrTint = moving ? 0xFFFFFFFF : 0xFFB8DCD4;
        box(mat, solid, -arrR, -.005F, -arrR, arrR, .012F, arrR, JADE_ARRAY, arrLight, arrTint);

        // 三面低栏（背板 -Z 与左右 ±X），正门 +Z 完全敞开
        float wall = .10F;
        box(mat, solid, -r + .12F, 0F, -r, r - .12F, .66F, -r + wall, IRON_EDGED, light, 0xFFFFFFFF);
        box(mat, solid, -r + .10F, .66F, -r - .02F, r - .10F, .78F, -r + wall + .02F, WOOD_PLAIN, light, 0xFFFFFFFF);
        for (int s : new int[]{-1, 1}) {
            float x0 = s < 0 ? -r : r - wall;
            float x1 = s < 0 ? -r + wall : r;
            box(mat, solid, x0, 0F, -r + .12F, x1, .66F, r - .12F, IRON_EDGED, light, 0xFFFFFFFF);
            box(mat, solid, x0 - .02F, .66F, -r + .10F, x1 + .02F, .78F, r - .10F, WOOD_PLAIN, light, 0xFFFFFFFF);
        }

        // 四角黑檀立柱与铜金柱箍
        float cPos = r - .11F;
        float colH = 2.30F;
        for (int sx : new int[]{-1, 1}) {
            for (int sz : new int[]{-1, 1}) {
                float cx = sx * cPos, cz = sz * cPos;
                box(mat, solid, cx - .11F, -.28F, cz - .11F, cx + .11F, .04F, cz + .11F, GOLD_PLAIN, light, 0xFFFFFFFF);
                box(mat, solid, cx - .085F, .04F, cz - .085F, cx + .085F, colH, cz + .085F, WOOD_PLAIN, light, 0xFFFFFFFF);
                box(mat, solid, cx - .105F, .72F, cz - .105F, cx + .105F, .84F, cz + .105F, GOLD_PLAIN, light, 0xFFFFFFFF);
                box(mat, solid, cx - .105F, colH - .14F, cz - .105F, cx + .105F, colH, cz + .105F, GOLD_PLAIN, light, 0xFFFFFFFF);
            }
        }

        // 顶部回纹枋梁与双层攒尖黛瓦檐顶（总高 2.94 格，严格低于 3 格站台净高）
        float beamY = colH;
        box(mat, solid, -r - .02F, beamY, -r - .02F, r + .02F, beamY + .14F, -r + .16F, IRON_FRET, light, 0xFFFFFFFF);
        box(mat, solid, -r - .02F, beamY, r - .16F, r + .02F, beamY + .14F, r + .02F, IRON_FRET, light, 0xFFFFFFFF);
        box(mat, solid, -r - .02F, beamY, -r + .16F, -r + .16F, beamY + .14F, r - .16F, IRON_FRET, light, 0xFFFFFFFF);
        box(mat, solid, r - .16F, beamY, -r + .16F, r + .02F, beamY + .14F, r - .16F, IRON_FRET, light, 0xFFFFFFFF);

        // 叠级攒尖瓦顶
        box(mat, solid, -r - .16F, beamY + .14F, -r - .16F, r + .16F, beamY + .25F, r + .16F, SLATE_ROOF, light, 0xFFFFFFFF);
        box(mat, solid, -r * .78F, beamY + .25F, -r * .78F, r * .78F, beamY + .37F, r * .78F, SLATE_ROOF, light, 0xFFFFFFFF);
        box(mat, solid, -r * .48F, beamY + .37F, -r * .48F, r * .48F, beamY + .47F, r * .48F, SLATE_ROOF, light, 0xFFFFFFFF);
        box(mat, solid, -.26F, beamY + .47F, -.26F, .26F, beamY + .54F, .26F, BRONZE_PLAIN, light, 0xFFFFFFFF);
        box(mat, solid, -.14F, beamY + .54F, -.14F, .14F, beamY + .64F, .14F, GOLD_PLAIN, LightTexture.FULL_BRIGHT, 0xFFFFEAB8);

        // 顶心暖玉宫灯
        box(mat, solid, -.16F, beamY - .10F, -.16F, .16F, beamY + .02F, .16F, EMBER_PLAIN, LightTexture.FULL_BRIGHT, 0xFFFFE0A8);

        // 运行态正门双道玉青防坠光丝
        if (moving) {
            int pulse = (int) (170 + 45 * Mth.sin(time * 5F));
            int col = (pulse << 24) | 0x90FFE8;
            box(mat, glow, -cPos + .08F, .38F, cPos - .02F, cPos - .08F, .46F, cPos + .02F, JADE_PLAIN, LightTexture.FULL_BRIGHT, col);
            box(mat, glow, -cPos + .08F, .76F, cPos - .02F, cPos - .08F, .84F, cPos + .02F, JADE_PLAIN, LightTexture.FULL_BRIGHT, col);
        }
    }

    /** 方向 B：青铜云台（无顶盖八角青铜叠莲浮盘 + 底部玉青托举光环 + 四角矮玉灯柱）。 */
    private static void renderCloud(PoseStack pose, VertexConsumer solid, VertexConsumer glow,
                                    float r, boolean moving, float time, int light) {
        var mat = pose.last();
        // 八角近似叠莲底盘（纵横十字叠加形成切角轮廓）
        float cut = r * .76F;
        box(mat, solid, -r, -.18F, -cut, r, 0F, cut, TEAL_CLOUD, light, 0xFFFFFFFF);
        box(mat, solid, -cut, -.18F, -r, cut, 0F, r, TEAL_CLOUD, light, 0xFFFFFFFF);
        box(mat, solid, -r * .84F, -.32F, -r * .84F, r * .84F, -.18F, r * .84F, BRONZE_FRET, light, 0xFFFFFFFF);
        box(mat, solid, -r * .56F, -.44F, -r * .56F, r * .56F, -.32F, r * .56F, BRONZE_PLAIN, light, 0xFFFFFFFF);

        // 底部托举玉青灵盘
        float underR = r * .46F;
        int liftAlpha = moving ? (int) (185 + 50 * Mth.sin(time * 6F)) : 120;
        box(mat, glow, -underR, -.52F, -underR, underR, -.44F, underR, JADE_PLAIN, LightTexture.FULL_BRIGHT, (liftAlpha << 24) | 0x80FFE8);

        // 踏面玉青阵盘
        float arrR = Math.max(.55F, r - .32F);
        box(mat, solid, -arrR, -.005F, -arrR, arrR, .012F, arrR, JADE_ARRAY,
                moving ? LightTexture.FULL_BRIGHT : light, moving ? 0xFFFFFFFF : 0xFFB8E2DA);

        // 三面低矮如意云纹护栏（高仅 0.64 格，不挡海景）
        float wall = .10F;
        box(mat, solid, -cut, 0F, -r, cut, .54F, -r + wall, TEAL_CLOUD, light, 0xFFFFFFFF);
        box(mat, solid, -cut - .04F, .54F, -r - .02F, cut + .04F, .64F, -r + wall + .02F, GOLD_PLAIN, light, 0xFFFFFFFF);
        for (int s : new int[]{-1, 1}) {
            float x0 = s < 0 ? -r : r - wall;
            float x1 = s < 0 ? -r + wall : r;
            box(mat, solid, x0, 0F, -cut, x1, .54F, cut, TEAL_CLOUD, light, 0xFFFFFFFF);
            box(mat, solid, x0 - .02F, .54F, -cut - .04F, x1 + .02F, .64F, cut + .04F, GOLD_PLAIN, light, 0xFFFFFFFF);
        }

        // 四角 1.24 格矮玉灯柱
        float pOff = r * .78F;
        for (int sx : new int[]{-1, 1}) {
            for (int sz : new int[]{-1, 1}) {
                float px = sx * pOff, pz = sz * pOff;
                box(mat, solid, px - .10F, 0F, pz - .10F, px + .10F, .96F, pz + .10F, BRONZE_PLAIN, light, 0xFFFFFFFF);
                box(mat, solid, px - .09F, .96F, pz - .09F, px + .09F, 1.18F, pz + .09F, JADE_PLAIN, LightTexture.FULL_BRIGHT, 0xFFFFFFFF);
                box(mat, solid, px - .12F, 1.18F, pz - .12F, px + .12F, 1.25F, pz + .12F, GOLD_PLAIN, light, 0xFFFFFFFF);
            }
        }

        // 运行态正门防坠玉青光带 + 环绕升腾光粒
        if (moving) {
            int col = (190 << 24) | 0x8CFFEE;
            box(mat, glow, -pOff + .10F, .46F, pOff - .03F, pOff - .10F, .54F, pOff + .03F, JADE_PLAIN, LightTexture.FULL_BRIGHT, col);
            for (int i = 0; i < 4; i++) {
                float ang = time * 2.2F + i * (Mth.HALF_PI);
                float lift = ((time * 1.4F + i * .25F) % 1F);
                float mx = Mth.cos(ang) * (r * .92F);
                float mz = Mth.sin(ang) * (r * .92F);
                float my = -.35F + lift * 1.15F;
                int ma = (int) (Math.sin(lift * Math.PI) * 200);
                box(mat, glow, mx - .05F, my, mz - .05F, mx + .05F, my + .16F, mz + .05F, JADE_PLAIN,
                        LightTexture.FULL_BRIGHT, (ma << 24) | 0xA8FFF0);
            }
        }
    }

    /** 方向 C：玄枢机楼（铆钉钢盘 + 交叉钢撑桁架 + 随升降咬合转动的双青铜大齿轮 + 琥珀炉心）。 */
    private static void renderGear(PoseStack pose, VertexConsumer solid, VertexConsumer glow,
                                   float r, boolean moving, float worldY, int light) {
        var mat = pose.last();
        // 铆钉玄铁重盘与四角重铜防撞护角
        box(mat, solid, -r, -.28F, -r, r, 0F, r, IRON_STUDS, light, 0xFFFFFFFF);
        box(mat, solid, -(r - .16F), -.38F, -(r - .16F), r - .16F, -.28F, r - .16F, IRON_PLAIN, light, 0xFFFFFFFF);
        for (int sx : new int[]{-1, 1}) {
            for (int sz : new int[]{-1, 1}) {
                box(mat, solid, sx * r - (sx > 0 ? .24F : .04F), -.30F, sz * r - (sz > 0 ? .24F : .04F),
                        sx * r + (sx > 0 ? .04F : .24F), .06F, sz * r + (sz > 0 ? .04F : .24F), COPPER_PLAIN, light, 0xFFFFFFFF);
            }
        }

        // 中央暖琥珀炉心踏板纹
        float coreR = Math.max(.46F, r - .52F);
        box(mat, solid, -coreR, -.005F, -coreR, coreR, .012F, coreR, IRON_EDGED, light, 0xFFFFFFFF);
        box(mat, solid, -coreR * .45F, .004F, -coreR * .45F, coreR * .45F, .018F, coreR * .45F,
                EMBER_PLAIN, moving ? LightTexture.FULL_BRIGHT : light, moving ? 0xFFFFFFFF : 0xFFC89050);

        // 三面重工护板与铜管横栏
        float wall = .10F;
        box(mat, solid, -r + .14F, 0F, -r, r - .14F, .72F, -r + wall, BRONZE_PLAIN, light, 0xFFFFFFFF);
        box(mat, solid, -r + .12F, .72F, -r - .02F, r - .12F, .84F, -r + wall + .02F, IRON_STUDS, light, 0xFFFFFFFF);
        for (int s : new int[]{-1, 1}) {
            float x0 = s < 0 ? -r : r - wall;
            float x1 = s < 0 ? -r + wall : r;
            box(mat, solid, x0, 0F, -r + .14F, x1, .72F, r - .14F, BRONZE_PLAIN, light, 0xFFFFFFFF);
            box(mat, solid, x0 - .02F, .72F, -r + .12F, x1 + .02F, .84F, r - .12F, IRON_STUDS, light, 0xFFFFFFFF);
        }

        // 四角铆钉钢柱 + 顶纵梁
        float cPos = r - .11F;
        float topY = 2.42F;
        for (int sx : new int[]{-1, 1}) {
            for (int sz : new int[]{-1, 1}) {
                float cx = sx * cPos, cz = sz * cPos;
                box(mat, solid, cx - .10F, 0F, cz - .10F, cx + .10F, topY, cz + .10F, IRON_STUDS, light, 0xFFFFFFFF);
            }
            // 左右顶部纵梁与斜撑桁架
            float lx = sx * cPos;
            box(mat, solid, lx - .09F, topY - .14F, -cPos, lx + .09F, topY + .04F, cPos, IRON_PLAIN, light, 0xFFFFFFFF);
            // 两侧交叉铜撑
            for (int diag : new int[]{-1, 1}) {
                pose.pushPose();
                pose.translate(lx, 1.56F, 0F);
                pose.mulPose(Axis.XP.rotationDegrees(diag * 44F));
                box(pose.last(), solid, -.05F, -.92F, -.05F, .05F, .92F, .05F, COPPER_PLAIN, light, 0xFFFFFFFF);
                pose.popPose();
            }
        }

        // 顶部粗铜传动主轴 + 中央变速箱 + 底部琥珀炉心灯
        float axleY = topY + .08F;
        box(mat, solid, -r - .16F, axleY - .11F, -.11F, r + .16F, axleY + .11F, .11F, BRONZE_FRET, light, 0xFFFFFFFF);
        box(mat, solid, -.44F, axleY - .22F, -.24F, .44F, axleY + .22F, .24F, IRON_EDGED, light, 0xFFFFFFFF);
        box(mat, solid, -.18F, axleY - .34F, -.18F, .18F, axleY - .20F, .18F,
                EMBER_PLAIN, LightTexture.FULL_BRIGHT, moving ? 0xFFFFFFFF : 0xFFE0A050);

        // 轿顶左右两枚随垂直位移精确正反转的青铜大齿轮（总高 2.50 + 0.42 = 2.92 格）
        float gearDeg = worldY * 95F;
        for (int s : new int[]{-1, 1}) {
            pose.pushPose();
            pose.translate(s * (r + .03F), axleY, 0F);
            pose.mulPose(Axis.XP.rotationDegrees(gearDeg));
            var gm = pose.last();
            box(gm, solid, -.08F, -.30F, -.30F, .08F, .30F, .30F, COPPER_PLAIN, light, 0xFFFFFFFF);
            box(gm, solid, -.11F, -.14F, -.14F, .11F, .14F, .14F, BRONZE_PLAIN, light, 0xFFFFFFFF);
            for (int i = 0; i < 8; i++) {
                pose.pushPose();
                pose.mulPose(Axis.XP.rotationDegrees(i * 45F));
                box(pose.last(), solid, -.07F, .28F, -.065F, .07F, .42F, .065F, GOLD_PLAIN, light, 0xFFFFFFFF);
                pose.popPose();
            }
            pose.popPose();
        }

        // 运行态正门暖琥珀防坠光栏
        if (moving) {
            box(mat, glow, -cPos + .10F, .64F, cPos - .03F, cPos - .10F, .74F, cPos + .03F,
                    EMBER_PLAIN, LightTexture.FULL_BRIGHT, 0xC8FFB048);
        }
    }

    /** Emit one axis-aligned textured box from the 4x4 atlas with vanilla-like directional face shading. */
    private static void box(PoseStack.Pose pose, VertexConsumer out,
                            float x0, float y0, float z0, float x1, float y1, float z1,
                            int tile, int light, int color) {
        float step = 1F / GRID;
        float pad = step / 64F;
        float u0 = (tile % GRID) * step + pad;
        float v0 = (tile / GRID) * step + pad;
        float u1 = u0 + step - 2F * pad;
        float v1 = v0 + step - 2F * pad;
        int a = (color >>> 24) & 0xFF;
        int r = (color >>> 16) & 0xFF;
        int g = (color >>> 8) & 0xFF;
        int b = color & 0xFF;

        // +Y 顶面 (1.0)
        quad(pose, out, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, u0, v0, u1, v1, 0, 1, 0, light, shade(a, r, g, b, 1.00F));
        // -Y 底面 (0.55)
        quad(pose, out, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, u0, v0, u1, v1, 0, -1, 0, light, shade(a, r, g, b, .55F));
        // +Z 正面 (0.86)
        quad(pose, out, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, u0, v1, u1, v0, 0, 0, 1, light, shade(a, r, g, b, .86F));
        // -Z 背面 (0.86)
        quad(pose, out, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, u0, v1, u1, v0, 0, 0, -1, light, shade(a, r, g, b, .86F));
        // +X 右面 (0.72)
        quad(pose, out, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, u0, v1, u1, v0, 1, 0, 0, light, shade(a, r, g, b, .72F));
        // -X 左面 (0.72)
        quad(pose, out, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, u0, v1, u1, v0, -1, 0, 0, light, shade(a, r, g, b, .72F));
    }

    private static int shade(int a, int r, int g, int b, float f) {
        return (a << 24) | ((int) (r * f) << 16) | ((int) (g * f) << 8) | (int) (b * f);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer out,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3,
                             float u0, float v0, float u1, float v1,
                             float nx, float ny, float nz, int light, int color) {
        out.addVertex(pose, x0, y0, z0).setColor(color).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        out.addVertex(pose, x1, y1, z1).setColor(color).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        out.addVertex(pose, x2, y2, z2).setColor(color).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        out.addVertex(pose, x3, y3, z3).setColor(color).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
    }

    @Override public ResourceLocation getTextureLocation(SectLiftPlatform deck) {
        return ATLAS;
    }
}
