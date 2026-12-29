package com.example.yuanxian.client.immortal;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.resources.ResourceLocation;

/** 每次重载资源时随网格一起新建，不进无限增长的缓存。 */
final class ImmortalRenderTypes extends RenderType {
    private ImmortalRenderTypes() { super("immortal_unused", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, false, () -> { }, () -> { }); }

    /** 布料、甲片和常亮纹样：带镂空，两面可见。 */
    static RenderType cutout(ResourceLocation texture) {
        return create("immortal_cutout", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, true, false,
                CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_CUTOUT_NO_CULL_SHADER)
                        .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                        .setCullState(NO_CULL).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).createCompositeState(true));
    }
    /** 半透明件不写深度，上传时按面的远近排序。 */
    static RenderType glass(ResourceLocation texture) {
        return create("immortal_glass", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, true, true,
                CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                        .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE)
                        .setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).createCompositeState(true));
    }
    /** 明灭的发光层，与底面顶点相同，用多边形偏移压在上面。 */
    static RenderType light(ResourceLocation texture) { return emissive("immortal_light", texture, false); }
    static final RenderType SPRITES = emissive("immortal_sprites",
            ResourceLocation.fromNamespaceAndPath("yuanxian", "textures/immortal_equipment/effects.png"), true);
    private static RenderType emissive(String name, ResourceLocation texture, boolean sprites) {
        return create(name, DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, sprites,
                CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                        .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE)
                        .setLayeringState(sprites ? NO_LAYERING : POLYGON_OFFSET_LAYERING)
                        .setOverlayState(OVERLAY).createCompositeState(false));
    }
    /** 原版附魔光效。深度必须与底面完全相等，镂空处才不会亮，所以这里不能加层偏移。 */
    static final RenderType GLINT = create("immortal_armor_glint", DefaultVertexFormat.POSITION_TEX,
            VertexFormat.Mode.QUADS, 1536, false, false, CompositeState.builder()
                    .setShaderState(RENDERTYPE_ARMOR_ENTITY_GLINT_SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(ItemRenderer.ENCHANTED_GLINT_ENTITY, true, false))
                    .setWriteMaskState(COLOR_WRITE).setCullState(NO_CULL).setDepthTestState(EQUAL_DEPTH_TEST)
                    .setTransparencyState(GLINT_TRANSPARENCY).setTexturingState(ENTITY_GLINT_TEXTURING).createCompositeState(false));
}
