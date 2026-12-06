package com.crystaelix.simurail.addon.mixin;
import com.crystaelix.simurail.addon.compat.*;
import com.crystaelix.simurail.content.physics_roller.PhysicsRollerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.*;
@Mixin(PhysicsRollerBlockEntity.class)
public abstract class RollerBlueprintLinksMixin implements BlueprintLinkAccess {
    @Shadow private BlockPos bogeyPos;
    @Override public void simurail$restoreBlueprintLinks(CompoundTag tag) {
        BlockPos offset = BlueprintLinkNbt.pos(tag, "bogey_offset");
        bogeyPos = offset == null ? null : ((BlockEntity)(Object)this).getBlockPos().offset(offset);
    }
}
