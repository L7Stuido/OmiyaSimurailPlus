package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.PantographAppearance;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.george_vi.electroenergetics.content.railway_electrification.pantograph.PantographBlock", remap = false)
public abstract class CeePantographBlockMixin extends Block {
    private CeePantographBlockMixin(Properties properties) { super(properties); }

    @Inject(method = "createBlockStateDefinition", at = @At("TAIL"), require = 1)
    private void simurail$addAppearance(StateDefinition.Builder<Block, BlockState> builder, CallbackInfo ci) {
        builder.add(PantographAppearance.CUSTOM);
    }

    @Inject(method = "<init>", at = @At("RETURN"), require = 1)
    private void simurail$defaultAppearance(Properties properties, CallbackInfo ci) {
        registerDefaultState(defaultBlockState().setValue(PantographAppearance.CUSTOM, false));
    }
}
