package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.client.GangwayAssembly;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.*;

@Pseudo
@Mixin(targets = "jp.omiyalab.trainlighting.assembly.CarBlueprint", remap = false)
public abstract class GangwayCarBlueprintMixin implements GangwayAssembly.Blueprint {
    @Shadow @Final private Set<String> models;
    @Shadow abstract void add(BlockPos pos, BlockState state, CompoundTag data);

    @Override public Set<String> osp$models() { return models; }
    @Override public void osp$addGangway(BlockPos pos, BlockState state, CompoundTag tag) {
        add(pos, state, tag);
    }
}
