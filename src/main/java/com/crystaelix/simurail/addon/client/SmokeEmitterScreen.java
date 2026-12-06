package com.crystaelix.simurail.addon.client;

import com.crystaelix.simurail.addon.SimurailBrakeWeakenerMenus;
import com.crystaelix.simurail.addon.SmokeEmitterBlockEntity;
import com.crystaelix.simurail.addon.SmokeEmitterMenu;
import com.crystaelix.simurail.addon.network.SmokeEmitterSettingsPacket;
import com.crystaelix.simurail.gui.SLabel;
import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.widget.IconButton;
import com.simibubi.create.foundation.gui.widget.ScrollInput;

import foundry.veil.api.network.VeilPacketManager;
import net.createmod.catnip.gui.AbstractSimiScreen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/**
 * 烟雾发生器设置界面。
 * Smoke-emitter settings screen.
 */
public final class SmokeEmitterScreen extends AbstractSimiScreen implements MenuAccess<SmokeEmitterMenu> {

	private final SmokeEmitterMenu menu;
	private int maximumDistance;
	private int density;
	private int emissionSpeed;
	private int emissionAcceleration;

	public SmokeEmitterScreen(SmokeEmitterMenu menu, Inventory inventory, Component title) {
		super(title);
		this.menu = menu;
		maximumDistance = menu.maximumDistance;
		density = menu.density;
		emissionSpeed = menu.emissionSpeed;
		emissionAcceleration = menu.emissionAcceleration;
	}

	public static void register(RegisterMenuScreensEvent event) {
		event.register(SimurailBrakeWeakenerMenus.SMOKE_EMITTER.get(), SmokeEmitterScreen::new);
	}

	@Override
	public SmokeEmitterMenu getMenu() {
		return menu;
	}

	@Override
	protected void init() {
		setWindowSize(190, 148);
		super.init();
		int x = guiLeft;
		int y = guiTop;

		SLabel distanceLabel = new SLabel(x + 14, y + 31, 142, 18);
		distanceLabel.withMargin(5);
		distanceLabel.withShadow();
		ScrollInput distanceInput = new ScrollInput(x + 14, y + 31, 142, 18);
		distanceInput.withRange(SmokeEmitterBlockEntity.MIN_DISTANCE, SmokeEmitterBlockEntity.MAX_DISTANCE + 1);
		distanceInput.withShiftStep(2);
		distanceInput.titled(Component.translatable("simurail_brake_weakener.smoke_emitter.distance"));
		distanceInput.format(value -> Component.translatable("simurail_brake_weakener.gui.smoke_emitter.distance_value", value));
		distanceInput.writingTo(distanceLabel);
		distanceInput.setState(maximumDistance);
		distanceInput.calling(value -> maximumDistance = value);

		SLabel densityLabel = new SLabel(x + 14, y + 53, 142, 18);
		densityLabel.withMargin(5);
		densityLabel.withShadow();
		ScrollInput densityInput = new ScrollInput(x + 14, y + 53, 142, 18);
		densityInput.withRange(SmokeEmitterBlockEntity.MIN_DENSITY, SmokeEmitterBlockEntity.MAX_DENSITY + 1);
		densityInput.withShiftStep(2);
		densityInput.titled(Component.translatable("simurail_brake_weakener.smoke_emitter.density"));
		densityInput.format(value -> Component.translatable("simurail_brake_weakener.gui.smoke_emitter.density_value", value));
		densityInput.writingTo(densityLabel);
		densityInput.setState(density);
		densityInput.calling(value -> density = value);

		SLabel speedLabel = new SLabel(x + 14, y + 75, 142, 18);
		speedLabel.withMargin(5);
		speedLabel.withShadow();
		ScrollInput speedInput = new ScrollInput(x + 14, y + 75, 142, 18);
		speedInput.withRange(SmokeEmitterBlockEntity.MIN_EMISSION_SPEED,
				SmokeEmitterBlockEntity.MAX_EMISSION_SPEED + 1);
		speedInput.withShiftStep(5);
		speedInput.titled(Component.translatable("simurail_brake_weakener.smoke_emitter.speed"));
		speedInput.format(value -> Component.translatable("simurail_brake_weakener.gui.smoke_emitter.speed_value", value));
		speedInput.writingTo(speedLabel);
		speedInput.setState(emissionSpeed);
		speedInput.calling(value -> emissionSpeed = value);

		SLabel accelerationLabel = new SLabel(x + 14, y + 97, 142, 18);
		accelerationLabel.withMargin(5);
		accelerationLabel.withShadow();
		ScrollInput accelerationInput = new ScrollInput(x + 14, y + 97, 142, 18);
		accelerationInput.withRange(SmokeEmitterBlockEntity.MIN_EMISSION_ACCELERATION,
				SmokeEmitterBlockEntity.MAX_EMISSION_ACCELERATION + 1);
		accelerationInput.withShiftStep(2);
		accelerationInput.titled(Component.translatable("simurail_brake_weakener.smoke_emitter.acceleration"));
		accelerationInput.format(value -> Component.translatable(
				"simurail_brake_weakener.gui.smoke_emitter.acceleration_value", value));
		accelerationInput.writingTo(accelerationLabel);
		accelerationInput.setState(emissionAcceleration);
		accelerationInput.calling(value -> emissionAcceleration = value);

		IconButton confirm = new IconButton(x + 162, y + 119, AllIcons.I_CONFIRM);
		confirm.setToolTip(Component.translatable("create.action.confirm"));
		confirm.withCallback(this::confirm);

		addRenderableWidget(distanceInput);
		addRenderableWidget(densityInput);
		addRenderableWidget(speedInput);
		addRenderableWidget(accelerationInput);
		addRenderableWidget(distanceLabel);
		addRenderableWidget(densityLabel);
		addRenderableWidget(speedLabel);
		addRenderableWidget(accelerationLabel);
		addRenderableWidget(confirm);
	}

	@Override
	protected void renderWindow(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		int x = guiLeft;
		int y = guiTop;
		graphics.fill(x, y, x + 190, y + 148, 0xEE1B1B1B);
		graphics.fill(x, y, x + 190, y + 2, 0xFF8F8F8F);
		graphics.fill(x, y + 146, x + 190, y + 148, 0xFF4A4A4A);
		graphics.fill(x, y, x + 2, y + 148, 0xFF8F8F8F);
		graphics.fill(x + 188, y, x + 190, y + 148, 0xFF4A4A4A);
		graphics.drawString(font, title, x + 14, y + 12, 0xFFF3F3F3, false);
		Component mode = Component.translatable(menu.automatic
				? "simurail_brake_weakener.gui.smoke_emitter.automatic"
				: "simurail_brake_weakener.gui.smoke_emitter.manual");
		graphics.drawString(font, mode, x + 14, y + 21, 0xFFB8B8B8, false);
	}

	private void confirm() {
		VeilPacketManager.server().sendPacket(new SmokeEmitterSettingsPacket(menu.pos, maximumDistance, density,
				emissionSpeed, emissionAcceleration));
		onClose();
	}
}
