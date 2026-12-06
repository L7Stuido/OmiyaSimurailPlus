package com.crystaelix.simurail.addon.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.equipment.clipboard.ClipboardValueSettingsHandler;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClipboardValueSettingsHandler.class)
public abstract class SimurailClipboardMixin {
    @WrapOperation(method = {"interact", "clientTick"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/nbt/CompoundTag;getCompound(Ljava/lang/String;)Lnet/minecraft/nbt/CompoundTag;"), require = 1)
    private static CompoundTag simurail$readSavedClipboard(CompoundTag values, String key, Operation<CompoundTag> original) {
        String legacy = switch (key) {
            case "simurail:coupler_gangway" -> "gangway_frame";
            case "simurail:physics_bogey" -> "physics_bogey";
            case "simurail:inverted_physics_bogey" -> "inverted_physics_bogey";
            default -> null;
        };
        if (legacy != null && !values.contains(key, Tag.TAG_COMPOUND)) return original.call(values, legacy);
        return original.call(values, key);
    }
}
