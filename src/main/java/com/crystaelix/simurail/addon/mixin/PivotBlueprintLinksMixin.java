package com.crystaelix.simurail.addon.mixin;
import java.util.UUID;
import com.crystaelix.simurail.addon.compat.*;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyPivotBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.*;
@Mixin(PhysicsBogeyPivotBlockEntity.class)
public abstract class PivotBlueprintLinksMixin implements BlueprintLinkAccess {
    @Shadow protected BlockPos parent;
    @Shadow protected UUID parentID;
    @Override public void simurail$restoreBlueprintLinks(CompoundTag tag) {
        parent = BlueprintLinkNbt.pos(tag, "parent");
        parentID = BlueprintLinkNbt.id(tag, "parent_id");
    }
}
