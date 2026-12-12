package com.example.yuanxian.client.entity.beast;

import com.example.yuanxian.entity.beast.HumanBossEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The body uses the normal beast asset loader. Its effects are drawn outside the turning model. */
public final class HumanBossRenderer extends BeastRenderer<HumanBossEntity> {
    private static final RenderType ART = RenderType.entityTranslucentEmissive(
            ResourceLocation.parse("yuanxian:textures/entity/human_bosses/art.png"), false);

    public HumanBossRenderer(EntityRendererProvider.Context context, ResourceLocation id) {
        super(context, id);
    }

    @Override protected float getFlipDegrees(HumanBossEntity boss) { return 0; }

    @Override public void render(HumanBossEntity boss, float yaw, float partialTick, PoseStack poses,
                                 MultiBufferSource buffers, int light) {
        super.render(boss, yaw, partialTick, poses, buffers, light);
        if (!boss.isMoveShown() || boss.isInvisible() || !boss.isAlive()) return;
        var move = boss.shownMove().orElseThrow();
        Vec3 feet = boss.getPosition(partialTick);
        float body = Mth.rotLerp(partialTick, boss.yBodyRotO, boss.yBodyRot);
        var mesh = new ArtVoxels(poses.last(), buffers.getBuffer(ART), feet);
        var effect = new HumanBossEffects(boss, move, mesh, feet, boss.shownMoveTime(partialTick), body);
        effect.draw(name -> {
            var point = getModel().socket(name);
            return feet.add(new Vec3(-point.x, 1.501 - point.y, point.z).yRot((180 - body) * Mth.DEG_TO_RAD));
        });
    }
}
