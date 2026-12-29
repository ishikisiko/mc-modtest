package com.example.yuanxian.client.cultivation;

import com.example.yuanxian.aptitude.SpiritGround;
import com.example.yuanxian.client.cultivation.panel.PanelContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.phys.Vec3;

final class SpiritGroundParticles {
    private static final int RANGE = 6;

    private SpiritGroundParticles() {}

    static void tick(Minecraft minecraft) {
        var level = minecraft.level;
        var player = minecraft.player;
        if (level == null || player == null || minecraft.isPaused()) return;

        // 每刻只看身边的一列，密集的天然苔藓、滴水石洞也限制粒子数量。
        int x = player.tickCount % (2 * RANGE + 1) - RANGE;
        var base = player.blockPosition();
        int emitted = 0;
        for (var pos : BlockPos.betweenClosed(base.offset(x, -3, -RANGE), base.offset(x, 3, RANGE))) {
            if (!level.hasChunkAt(pos)) continue;
            var ground = SpiritGround.at(level.getBlockState(pos));
            if (ground == null || !level.isEmptyBlock(pos.above()) || ground.missing(level, pos) != 0) continue;
            int color = PanelContext.capture(minecraft, minecraft.font).elementColor(ground.element);
            var dust = new DustParticleOptions(Vec3.fromRGB24(color).toVector3f().mul(1.45f), 1.05f);
            for (int i = 0; i < 3; i++) {
                double phase = level.random.nextDouble() * Math.PI * 2;
                level.addParticle(dust, pos.getX() + .5 + .27 * Math.cos(phase),
                        pos.getY() + 1.12 + level.random.nextDouble() * .38,
                        pos.getZ() + .5 + .27 * Math.sin(phase), 0, .035, 0);
            }
            if (++emitted == 3) break;
        }
    }
}
