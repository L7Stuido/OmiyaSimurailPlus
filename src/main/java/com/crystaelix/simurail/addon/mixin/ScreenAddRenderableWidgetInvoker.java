package com.crystaelix.simurail.addon.mixin;

import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * 向原版 Screen 添加控件。
 * Invoke Screen.addRenderableWidget.
 */
@Mixin(Screen.class)
public interface ScreenAddRenderableWidgetInvoker {

	@Invoker("addRenderableWidget")
	<T extends GuiEventListener & Renderable & NarratableEntry> T simurail$invokeAddRenderableWidget(T widget);
}
