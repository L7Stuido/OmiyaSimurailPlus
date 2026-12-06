package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.client.PhysicsBogeyAddonOptionsScreen;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBaseScreen;
import com.crystaelix.simurail.gui.SLabel;
import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.widget.IconButton;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keep 1023 presets/force-load controls free of addon widgets. */
@Mixin(targets = "com.crystaelix.simurail.content.bogey.PhysicsBogeyOptionsScreen")
public abstract class PhysicsBogeyOptionsScreenMixin {
	@Unique private PhysicsBogeyAddonOptionsScreen simurail$addonScreen;

	@Inject(method = "init", at = @At("TAIL"), require = 1)
	private void simurail$addAddonOptionsButton(CallbackInfo ci) {
		AbstractSimiScreenAccessor screen = (AbstractSimiScreenAccessor)(Object)this;
		Component title = Component.translatable("simurail_brake_weakener.gui.addon_options");
		IconButton button = new IconButton(screen.simurail$getGuiLeft() + 31,
				screen.simurail$getGuiTop() + 181, AllIcons.I_CONFIG_OPEN);
		button.setToolTip(title);
		button.withCallback(this::simurail$openAddonOptions);
		SLabel label = new SLabel(screen.simurail$getGuiLeft() + 54,
				screen.simurail$getGuiTop() + 181, 196, 18);
		label.text = title;
		label.colored(0x555555);
		label.withOverflowTooltip();
		label.withClickSound();
		label.withCallback(this::simurail$openAddonOptions);
		ScreenAddRenderableWidgetInvoker widgets = (ScreenAddRenderableWidgetInvoker)(Object)this;
		widgets.simurail$invokeAddRenderableWidget(button);
		widgets.simurail$invokeAddRenderableWidget(label);
	}

	@Unique
	private void simurail$openAddonOptions() {
		if(simurail$addonScreen == null) {
			simurail$addonScreen = new PhysicsBogeyAddonOptionsScreen(
					(PhysicsBogeyBaseScreen)(Object)this);
		}
		Minecraft.getInstance().setScreen(simurail$addonScreen);
	}
}
