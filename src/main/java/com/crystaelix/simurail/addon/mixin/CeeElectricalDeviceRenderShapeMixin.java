package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.PantographAppearance;
import com.george_vi.electroenergetics.content.railway_electrification.pantograph.PantographBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets = "com.george_vi.electroenergetics.foundation.base.SimpleElectricalDeviceBlock", remap = false)
public abstract class CeeElectricalDeviceRenderShapeMixin extends Block {
    private CeeElectricalDeviceRenderShapeMixin(Properties properties) { super(properties); }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        if (state.hasProperty(PantographAppearance.CUSTOM) && state.getValue(PantographAppearance.CUSTOM) && !state.getValue(PantographBlock.DOUBLE))
            return RenderShape.ENTITYBLOCK_ANIMATED;
        return super.getRenderShape(state);
    }
}
