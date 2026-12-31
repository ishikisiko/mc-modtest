package com.example.yuanxian.client.entity.beast;

import com.example.yuanxian.entity.beast.FoxFrame;
import com.example.yuanxian.entity.beast.NineTailedFoxEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

public final class NineTailedFoxRenderer extends EntityRenderer<NineTailedFoxEntity> {
    private final FoxSkin skin;

    public NineTailedFoxRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 1.6F;
        skin = new FoxSkin(context.getResourceManager());
    }

    @Override public ResourceLocation getTextureLocation(NineTailedFoxEntity entity) {
        return FoxSkin.TEXTURE;
    }

    @Override public void render(NineTailedFoxEntity fox, float yaw, float partial, PoseStack poses,
                                 MultiBufferSource buffers, int light) {
        if (fox.isInvisible()) return;
        var scene = new FoxScene(fox, partial);
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 eye = camera.getPosition(), origin = fox.getPosition(partial);
        float hurt = Math.clamp((fox.hurtTime - partial) / 10F, 0, 1);
        skin.draw(scene.body(), FoxSkin.Form.REAL, origin, eye, poses, buffers, light, hurt);
        skin.draw(scene.air(), FoxSkin.Form.MIRAGE, origin, eye, poses, buffers, light, 0);
        skin.draw(scene.flank(), FoxSkin.Form.MIRAGE, origin, eye, poses, buffers, light, 0);
        skin.draw(scene.avatar(), FoxSkin.Form.AVATAR, origin, eye, poses, buffers, light, 0);
        if (fox.isAlive() && fox.frame(0) != FoxFrame.EMPTY) {
            var fx = new FoxArt(poses, buffers, origin, camera);
            FoxBodyEffects.draw(scene, fx);
            FoxFireEffects.draw(scene, fx);
            FoxMindEffects.draw(scene, fx);
            FoxAvatarEffects.draw(scene, fx);
            fx.drawLights(buffers);
        }
        super.render(fox, yaw, partial, poses, buffers, light);
    }
}
