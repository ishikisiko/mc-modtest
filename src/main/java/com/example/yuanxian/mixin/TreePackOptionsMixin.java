package com.example.yuanxian.mixin;

import com.example.yuanxian.resources.SharedResourcePack;
import java.util.List;
import net.minecraft.client.Options;
import net.minecraft.server.packs.repository.PackRepository;
import net.neoforged.neoforge.resource.ResourcePackLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 第一次发现内置包时放在玩家资源包下方。之后完全沿用资源包界面保存的顺序和开关。 */
@Mixin(Options.class)
public abstract class TreePackOptionsMixin {
    @Shadow public List<String> resourcePacks;
    @Unique private boolean yuanxian$treePackSeen;

    @Inject(method = "processOptions", at = @At("TAIL"))
    private void yuanxian$rememberTreePack(Options.FieldAccess fields, CallbackInfo ci) {
        yuanxian$treePackSeen = fields.process("yuanxianTreePackSeen", yuanxian$treePackSeen);
    }

    @Inject(method = "loadSelectedResourcePacks", at = @At("HEAD"))
    private void yuanxian$selectTreePack(PackRepository repository, CallbackInfo ci) {
        String id = SharedResourcePack.TREE_PACK_ID;
        if (yuanxian$treePackSeen || repository.getPack(id) == null) return;
        yuanxian$treePackSeen = true;
        if (!resourcePacks.contains(id)) {
            resourcePacks.add(resourcePacks.indexOf(ResourcePackLoader.MOD_RESOURCES_ID) + 1, id);
        }
    }
}
