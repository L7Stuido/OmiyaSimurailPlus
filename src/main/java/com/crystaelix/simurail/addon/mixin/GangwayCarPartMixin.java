package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.client.GangwayAssembly;
import com.google.gson.annotations.SerializedName;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.*;

@Pseudo
@Mixin(targets = "jp.omiyalab.trainlighting.assembly.CarLayout$Part", remap = false)
public abstract class GangwayCarPartMixin implements GangwayAssembly.Part {
    @Unique @SerializedName("gangway") private GangwayAssembly osp$gangway;

    @Shadow abstract BlockPos pos();
    @Shadow abstract Direction facing();

    @Override public BlockPos osp$hook() { return pos(); }
    @Override public Direction osp$facing() { return facing(); }
    @Override public GangwayAssembly osp$getGangway() { return osp$gangway; }
    @Override public void osp$setGangway(GangwayAssembly value) { osp$gangway = value; }
}
