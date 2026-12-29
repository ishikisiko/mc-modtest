package com.example.yuanxian.client.immortal;

import com.example.yuanxian.equipment.EquipmentArmorItem;
import com.example.yuanxian.equipment.immortal.ImmortalArmorItem;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;

/** Uses the renderer's live humanoid bone contract. Vanilla player/armor-stand shapes are the
 * fitting baseline; other HumanoidModel renderers retain their own pose and entity scale, but
 * nonstandard body proportions and custom age transforms require their renderer's adapter. */
final class ImmortalArmorLayer<T extends LivingEntity,M extends HumanoidModel<T>> extends RenderLayer<T,M> {
    ImmortalArmorLayer(RenderLayerParent<T,M> parent) {super(parent);}
    static List<ImmortalMeshRenderer.Wearing> wearing(LivingEntity entity) {
        boolean slim=entity instanceof AbstractClientPlayer player&&player.getSkin().model()==PlayerSkin.Model.SLIM;
        List<ImmortalMeshRenderer.Wearing> result=new ArrayList<>(4);
        for(EquipmentSlot slot:List.of(EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET,EquipmentSlot.HEAD)) {
            var stack=entity.getItemBySlot(slot);
            var model=stack.getItem() instanceof ArmorItem armor&&armor.getEquipmentSlot()==slot?model(armor):null;
            var mesh=model==null?null:ImmortalMeshResources.INSTANCE.get(model);
            if(mesh!=null)result.add(new ImmortalMeshRenderer.Wearing(mesh,slim,slot.getName(),stack.hasFoil()));
        }
        return result;
    }
    private static ResourceLocation model(ArmorItem armor) {
        if(armor instanceof ImmortalArmorItem item)return item.definition().model();
        return armor instanceof EquipmentArmorItem item?item.definition().model():null;
    }
    static boolean effects(LivingEntity entity) {
        if(!ImmortalClientConfig.enabled())return false;
        var camera=Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double d=ImmortalClientConfig.distance();
        return entity.position().distanceToSqr(camera)<=d*d;
    }
    @Override public void render(PoseStack poses,MultiBufferSource buffers,int light,T entity,float limbSwing,
            float limbAmount,float partialTick,float age,float yaw,float pitch) {
        var pieces=wearing(entity);
        if(pieces.isEmpty() || entity instanceof net.minecraft.world.entity.player.Player player && player.isSpectator())return;
        ImmortalMeshRenderer.draw(pieces,new ImmortalHumanoidRig(getParentModel(),null),poses,buffers,light,ImmortalMeshRenderer.up(poses),
                new ImmortalMeshRenderer.Motion((entity.tickCount+partialTick)/20.0,effects(entity),ImmortalClientConfig.elements(),limbSwing,limbAmount));
    }
}
