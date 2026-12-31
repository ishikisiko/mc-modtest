package com.example.yuanxian.mixin;

import com.example.yuanxian.resources.SharedResourcePack.Artwork;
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

/** 仅在首次发现某一包时选中它。以后的顺序和开关完全交给原版资源包列表。 */
@Mixin(Options.class)
public abstract class ArtworkOptionsMixin {
    @Shadow public List<String> resourcePacks;
    @Unique private boolean yuanxian$treePackSeen;
    @Unique private boolean yuanxian$groundPackSeen;
    @Unique private boolean yuanxian$workPackSeen;

    @Inject(method = "processOptions", at = @At("TAIL"))
    private void yuanxian$rememberArtwork(Options.FieldAccess fields, CallbackInfo ci) {
        yuanxian$treePackSeen = fields.process("yuanxianTreePackSeen", yuanxian$treePackSeen);
        yuanxian$groundPackSeen = fields.process("yuanxianGroundPackSeen", yuanxian$groundPackSeen);
        yuanxian$workPackSeen = fields.process("yuanxianWorkPackSeen", yuanxian$workPackSeen);
    }

    @Inject(method = "loadSelectedResourcePacks", at = @At("HEAD"))
    private void yuanxian$selectArtwork(PackRepository repository, CallbackInfo ci) {
        if (!yuanxian$workPackSeen) yuanxian$workPackSeen = yuanxian$selectPack(repository, Artwork.WORKBLOCKS);
        if (!yuanxian$groundPackSeen) yuanxian$groundPackSeen = yuanxian$selectPack(repository, Artwork.GROUND);
        if (!yuanxian$treePackSeen) yuanxian$treePackSeen = yuanxian$selectPack(repository, Artwork.TREES);
    }

    @Unique
    private boolean yuanxian$selectPack(PackRepository repository, Artwork pack) {
        String id = pack.id();
        if (repository.getPack(id) == null) return false;
        if (resourcePacks.contains(id)) return true;

        // 新配置尚未记录必选的模组资源。先放好这一层，避免它事后被补到自选包上面。
        int index = resourcePacks.indexOf("vanilla") + 1;
        String mods = ResourcePackLoader.MOD_RESOURCES_ID;
        int current = resourcePacks.indexOf(mods);
        if (current < 0 && repository.getPack(mods) != null) {
            resourcePacks.add(index, mods);
            index++;
        } else if (current == index) {
            index++;
        }
        resourcePacks.add(index, id);
        return true;
    }
}
