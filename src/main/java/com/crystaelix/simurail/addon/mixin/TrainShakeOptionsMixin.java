package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.client.TrainPassShake;
import net.minecraft.client.gui.screens.options.AccessibilityOptionsScreen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.Options;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AccessibilityOptionsScreen.class)
public abstract class TrainShakeOptionsMixin extends OptionsSubScreen {
    private TrainShakeOptionsMixin(Screen parent, Options options, Component title) { super(parent, options, title); }

    @Inject(method = "addOptions", at = @At("TAIL"), require = 1)
    private void simurail$addShakeSlider(CallbackInfo ci) { list.addBig(TrainPassShake.option()); }
}
