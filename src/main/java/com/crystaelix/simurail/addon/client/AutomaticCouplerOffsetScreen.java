package com.crystaelix.simurail.addon.client;

import java.util.Locale;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;
import com.crystaelix.simurail.addon.CouplerEquipment;
import com.crystaelix.simurail.addon.CouplerBuffer;
import com.crystaelix.simurail.addon.CouplerLengths;
import com.crystaelix.simurail.addon.client.bbmodel.BbModelLibrary;
import com.crystaelix.simurail.addon.client.bbmodel.BbModelClientSync;
import org.joml.Vector3d;
import net.minecraft.world.level.block.entity.BlockEntity;
import java.nio.file.Path;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import com.crystaelix.simurail.addon.AutomaticCouplerOffset;
import com.crystaelix.simurail.addon.network.AutomaticCouplerOffsetPacket;
import com.crystaelix.simurail.gui.SLabel;
import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.widget.IconButton;
import com.simibubi.create.foundation.gui.widget.ScrollInput;

import foundry.veil.api.network.VeilPacketManager;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import com.crystaelix.simurail.addon.CouplerSettings;
import com.crystaelix.simurail.addon.network.CouplerGangwayMenuPacket;
import com.crystaelix.simurail.api.coupler.CouplerType;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerBlockEntity;
import com.simibubi.create.foundation.gui.widget.SelectionScrollInput;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.components.Button;

/**
 * 车钩 XYZ 偏移编辑界面。
 * Coupler XYZ offset editor.
 */
public final class AutomaticCouplerOffsetScreen extends OffsetEditorScreen {

	private static final int WINDOW_WIDTH = 190;
private static final int WINDOW_HEIGHT = 214;
	private static final int MIN_STATE = (int)-Math.round(AutomaticCouplerOffset.MAX_OFFSET * 16);
	private static final int MAX_STATE = (int)Math.round(AutomaticCouplerOffset.MAX_OFFSET * 16) + 1;


	private final List<CouplerType> types = CouplerSettings.appearances();
	private int appearance, length;
	private final boolean coupled;
	private final AutomaticCouplerBlockEntity target;
	private final CouplerEquipment original;
	private CouplerEquipment equipment;
	private boolean editingModel, saved, editingBuffer, bufferEnabled;
	private int travel, frequency, damping;
	private long previewStart = Long.MIN_VALUE;
	private final double[] mount = new double[3];

	public AutomaticCouplerOffsetScreen(BlockPos pos, AutomaticCouplerOffset offset) {
		super(Component.translatable("simurail_brake_weakener.gui.coupler_offset"), pos);
		var be = (AutomaticCouplerBlockEntity)offset;
		target = be;
		var buffer = offset.simurail$buffer();
		bufferEnabled = buffer.travel() > 0;
		travel = bufferEnabled ? buffer.travel() : 100;
		frequency = buffer.frequency();
		damping = buffer.damping();
		equipment = original = offset.simurail$equipment();
		appearance = offset.simurail$dual() ? types.size() : Math.max(0, types.indexOf(be.getCouplerType()));
		length = offset.simurail$lengthMode();
		coupled = be.hasCouplerPartner();
		this.offset[0] = offset.simurail$getCouplerOffsetX();
		this.offset[1] = offset.simurail$getCouplerOffsetY();
		this.offset[2] = offset.simurail$getCouplerOffsetZ();
		System.arraycopy(this.offset,0,mount,0,3);
	}

	@Override
	protected void init() {
		setWindowSize(WINDOW_WIDTH, WINDOW_HEIGHT);
		super.init();
		guiLeft = 6;
		int x = guiLeft;
		int y = guiTop;

		if (editingBuffer) {
			button(x+8, y+28, 174, bufferEnabled ? "buffer_on" : "buffer_off", () -> {
				bufferEnabled = !bufferEnabled;
				rebuildWidgets();
			});
			bufferInput(y+65, "travel", travel, 20, 200, v -> travel=v, v -> v + " mm");
			bufferInput(y+101, "frequency", frequency, 100, 600, v -> frequency=v,
					v -> String.format(Locale.ROOT, "%.2f Hz", v / 100.0));
			bufferInput(y+137, "damping", damping, 20, 150, v -> damping=v, v -> v + "%");
			button(x+8, y+191, 130, "buffer_back", this::toggleBufferPage);
			addConfirm(x, y);
			return;
		}

		addAxisInput(x + 45, y + 23, "simurail_brake_weakener.gui.coupler_offset.x", 0);
		addAxisInput(x + 45, y + 45, "simurail_brake_weakener.gui.coupler_offset.y", 1);
		addAxisInput(x + 45, y + 67, "simurail_brake_weakener.gui.coupler_offset.z", 2);

		var labels = new ArrayList<Component>();
		for(var type : types) labels.add(type.displayName());
		labels.add(Component.translatable("simurail_brake_weakener.gui.dual_head"));
		option(x, y+90, labels, appearance, i -> appearance=i, "appearance");
		List<Integer> modes = new ArrayList<>();
		var lengths = new ArrayList<Component>();
		List<String> keys = List.of("long", "short", "extra");
		for (int mode = 0; mode < keys.size(); mode++) {
			if (coupled && ((target.getCouplerLength() == CouplerLengths.EXTRA_LONG) != (mode == 2))) continue;
			modes.add(mode);
			lengths.add(Component.translatable("simurail_brake_weakener.gui.length." + keys.get(mode)));
		}
		if (CouplerLengths.mode(target.getCouplerLength()) == CouplerLengths.CUSTOM || length == CouplerLengths.CUSTOM) {
			modes.add(CouplerLengths.CUSTOM);
			lengths.add(Component.literal(Double.toString(target.getCouplerLength() + 1 / 16d)));
		}
		option(x, y+113, lengths, Math.max(0, modes.indexOf(length)), i -> length=modes.get(i), "length");
		button(x+6,y+130,88, "import_skin", this::importSkin);
		button(x+98,y+130,85, equipment.electric()?"electric":"mechanical", () -> {
			update(new CouplerEquipment(equipment.model(),equipment.animation(),equipment.x(),equipment.y(),equipment.z(),!equipment.electric()));
			rebuildWidgets();
		});
		if (!equipment.model().isEmpty()) {
			button(x+6,y+150,88,editingModel?"model_axes":"mount_axes", () -> selectAxes(!editingModel));
			button(x+98,y+150,85,"clear_skin", () -> {
				update(new CouplerEquipment("","",0,0,0,equipment.electric()));
				selectAxes(false);
			});
			String clip = equipment.animation();
			addRenderableWidget(Button.builder(Component.translatable("simurail_brake_weakener.gui.clip",clip.isEmpty()?"—":clip),
					b -> cycleClip()).bounds(x+6,y+170,116,18).build());
			button(x+124,y+170,59,"preview_clip", () -> previewStart=target.getLevel().getGameTime());
		}
		var gangway = Button.builder(
				Component.translatable("block.simurail.gangway_frame"), b -> {
					onClose();
					VeilPacketManager.server().sendPacket(new CouplerGangwayMenuPacket(pos));
}).bounds(x+6, y+191, 71, 18).build();
		button(x+79, y+191, 73, "buffer", this::toggleBufferPage);
		addRenderableWidget(gangway);
		addConfirm(x, y);
	}

	private void toggleBufferPage() {
		editingBuffer = !editingBuffer;
		rebuildWidgets();
	}

	private void bufferInput(int y, String key, int value, int min, int max, IntConsumer change,
			java.util.function.IntFunction<String> format) {
		var title = Component.translatable("simurail_brake_weakener.gui.buffer_" + key);
		var label = new SLabel(guiLeft+8, y, 174, 18);
		var input = new ScrollInput(guiLeft+8, y, 174, 18);
		input.withRange(min, max+1);
		input.withShiftStep(10);
		input.titled(title);
		input.format(v -> Component.literal(format.apply(v)));
		input.writingTo(label);
		input.setState(value);
		input.calling(change::accept);
		input.active = bufferEnabled;
		addRenderableWidget(input);
		addRenderableWidget(label);
	}

	private void addConfirm(int x, int y) {
		IconButton confirm = new IconButton(x + 155, y + 191, AllIcons.I_CONFIRM);
		confirm.setToolTip(Component.translatable("create.action.confirm"));
		confirm.withCallback(this::confirm);
		addRenderableWidget(confirm);
	}

	private void option(int x, int y, List<Component> labels, int selected, IntConsumer change, String key) {
		SLabel label = new SLabel(x+45, y, 138, 18);
		var input = new SelectionScrollInput(x+45, y, 138, 18);
		input.forOptions(labels);
		input.titled(Component.translatable("simurail_brake_weakener.gui.coupler."+key));
		input.writingTo(label);
		input.setState(selected);
		input.calling(change::accept);
		addRenderableWidget(input);
		addRenderableWidget(label);
	}

	private void addAxisInput(int x, int y, String title, int axis) {
		SLabel label = new SLabel(x, y, 109, 18);
		label.withMargin(5);
		label.withShadow();

		ScrollInput input = new ScrollInput(x, y, 109, 18);
		input.withRange(MIN_STATE, MAX_STATE);
		input.withShiftStep(8);
		input.titled(Component.translatable(title));
		input.format(value -> Component.literal(String.format(Locale.ROOT, "%.4f", fromState(value))));
		input.writingTo(label);
		input.setState(toState(offset[axis]));
		axes[axis] = input;
		input.calling(value -> change(axis, fromState(value)));

		addRenderableWidget(input);
		addRenderableWidget(label);
	}

	@Override
	protected void renderWindow(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		graphics.fill(guiLeft, guiTop, guiLeft + WINDOW_WIDTH, guiTop + WINDOW_HEIGHT, 0xEE1B1B1B);
		graphics.fill(guiLeft, guiTop, guiLeft + WINDOW_WIDTH, guiTop + 2, 0xFF8F8F8F);
		graphics.fill(guiLeft, guiTop + WINDOW_HEIGHT - 2, guiLeft + WINDOW_WIDTH, guiTop + WINDOW_HEIGHT, 0xFF4A4A4A);
		graphics.fill(guiLeft, guiTop, guiLeft + 2, guiTop + WINDOW_HEIGHT, 0xFF8F8F8F);
		graphics.fill(guiLeft + WINDOW_WIDTH - 2, guiTop, guiLeft + WINDOW_WIDTH, guiTop + WINDOW_HEIGHT, 0xFF4A4A4A);
		if (editingBuffer) {
			String prefix = "simurail_brake_weakener.gui.buffer";
			graphics.drawString(font, Component.translatable(prefix), guiLeft+8, guiTop+9, 0xffeeeeee);
			String[] fields = {"travel", "frequency", "damping"};
			for (int i = 0; i < fields.length; i++)
				graphics.drawString(font, Component.translatable(prefix+"_"+fields[i]), guiLeft+9, guiTop+52+36*i,
						bufferEnabled ? 0xffeeeeee : 0xffaaaaaa);
			return;
		}
		graphics.drawString(font, Component.translatable("simurail_brake_weakener.gui.coupler.appearance"),guiLeft+8,guiTop+93,0xffeeeeee);
		graphics.drawString(font, Component.translatable("simurail_brake_weakener.gui.coupler.length"),guiLeft+8,guiTop+116,0xffeeeeee);
		for(int i = 0; i < 3; i++) graphics.drawString(font, "XYZ".substring(i,i+1), guiLeft+16, guiTop+28+22*i, 0xffeeeeee);
        if (hasImportedModel()) graphics.drawString(font, Component.translatable("simurail_brake_weakener.gui.coupler.camera"),
                6, height - 11, 0xffffff, true);
		graphics.drawString(font, title, guiLeft + 14, guiTop + 8, 0xFFF3F3F3, false);
	}

	private void button(int x,int y,int width,String key,Runnable action) {
		addRenderableWidget(Button.builder(Component.translatable("simurail_brake_weakener.gui."+key),
				b -> action.run()).bounds(x,y,width,18).build());
	}
	private void update(CouplerEquipment value) {
		equipment = value;
		((AutomaticCouplerOffset)target).simurail$equipment(value);
		com.crystaelix.simurail.addon.OffsetRenderUtil.markClientRenderDirty(target,
				com.crystaelix.simurail.addon.OffsetRenderState.hasCouplerOffset((AutomaticCouplerOffset)target));
	}
	private void selectAxes(boolean model) {
		editingModel = model;
		if (model) { offset[0]=equipment.x(); offset[1]=equipment.y(); offset[2]=equipment.z(); }
		else System.arraycopy(mount,0,offset,0,3);
		rebuildWidgets();
	}
	@Override protected Vector3d handleOrigin(BlockEntity be) {
		if (!editingModel) return super.handleOrigin(be);
		return target.getCouplerEndPos(new Vector3d()).add(equipment.x(),equipment.y(),equipment.z());
	}
	@Override protected void change(int axis,double value) {
		if (!editingModel) { super.change(axis,value); mount[axis]=value; return; }
		offset[axis]=value;
		update(new CouplerEquipment(equipment.model(),equipment.animation(),offset[0],offset[1],offset[2],equipment.electric()));
	}
    private Vec3 cameraOffset = Vec3.ZERO;
    private float cameraYaw, cameraPitch;
    private long cameraTime;
    private boolean looking;
    private final java.util.Set<Integer> cameraKeys = new java.util.HashSet<>();

    public boolean hasImportedModel() { return !equipment.model().isEmpty(); }

    public float previewYaw(Camera camera) { return camera.getYRot() + cameraYaw; }
    public float previewPitch(Camera camera) {
        return net.minecraft.util.Mth.clamp(camera.getXRot() + cameraPitch, -89f, 89f);
    }

    public Vec3 previewPosition(Camera camera) {
        long now = Util.getMillis();
        double step = cameraTime == 0 ? 0 : Math.clamp((now - cameraTime) * .003, 0, .15);
        cameraTime = now;
        if (!minecraft.isWindowActive()) cameraKeys.clear();
        if (!cameraKeys.isEmpty()) {
            int forward = down(GLFW.GLFW_KEY_W) - down(GLFW.GLFW_KEY_S);
            int right = down(GLFW.GLFW_KEY_D) - down(GLFW.GLFW_KEY_A);
            int up = down(GLFW.GLFW_KEY_SPACE) - Math.max(down(GLFW.GLFW_KEY_LEFT_SHIFT), down(GLFW.GLFW_KEY_RIGHT_SHIFT));
            float yaw = previewYaw(camera);
            Vec3 motion = Vec3.directionFromRotation(previewPitch(camera), yaw).scale(forward)
                    .add(Vec3.directionFromRotation(0, yaw + 90).scale(right)).add(0, up, 0);
            cameraOffset = cameraOffset.add(motion.normalize().scale(step));
        }
        return camera.getPosition().add(cameraOffset);
    }

    private int down(int key) {
        return cameraKeys.contains(key) ? 1 : 0;
    }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (hasImportedModel()) {
            switch (key) {
                case GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_S, GLFW.GLFW_KEY_D,
                        GLFW.GLFW_KEY_SPACE, GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT -> {
                    cameraKeys.add(key);
                    return true;
                }
                case GLFW.GLFW_KEY_R -> {
                    cameraOffset = Vec3.ZERO;
                    cameraYaw = cameraPitch = 0;
                    return true;
                }
            }
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override public boolean keyReleased(int key, int scan, int mods) {
        return cameraKeys.remove(key) || super.keyReleased(key, scan, mods);
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT && hasImportedModel()
                && !(x >= guiLeft && x < guiLeft + WINDOW_WIDTH && y >= guiTop && y < guiTop + WINDOW_HEIGHT)) {
            looking = true;
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (looking && button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            cameraYaw += (float) dx * .4f;
            cameraPitch = net.minecraft.util.Mth.clamp(cameraPitch + (float) dy * .4f,
                    -89f - minecraft.player.getXRot(), 89f - minecraft.player.getXRot());
            return true;
        }
        return super.mouseDragged(x, y, button, dx, dy);
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        if (looking && button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            looking = false;
            return true;
        }
        return super.mouseReleased(x, y, button);
    }

	private void importSkin() {
		try (var stack = MemoryStack.stackPush()) {
			var filters = stack.mallocPointer(1);
			filters.put(stack.UTF8("*.bbmodel")).flip();
			String selected = TinyFileDialogs.tinyfd_openFileDialog(Component.translatable("simurail_brake_weakener.gui.import_skin").getString(),
					"",filters,"Blockbench (*.bbmodel)",false);
			if (selected==null) return;
			String id = BbModelLibrary.importPersistentFile(Path.of(selected));
			var clips = BbModelLibrary.animationNames(id);
			update(new CouplerEquipment(id,clips.isEmpty()?"":clips.getFirst(),0,0,0,equipment.electric()));
			selectAxes(true);
		} catch (java.io.IOException | RuntimeException failure) {
			minecraft.player.displayClientMessage(Component.translatable("simurail_brake_weakener.gui.import_failed", failure.getMessage()),false);
		}
	}
	double previewPose(AutomaticCouplerBlockEntity be,double length,double actual,float tick) {
		if (be!=target || previewStart==Long.MIN_VALUE || length<=0) return actual;
		double t=(be.getLevel().getGameTime()-previewStart+tick)/(20*length);
		return t<1 ? t : t<2 ? 2-t : actual;
	}
	private void cycleClip() {
		var clips = BbModelLibrary.animationNames(equipment.model());
		if (clips.isEmpty()) return;
		var next = clips.get((clips.indexOf(equipment.animation())+1)%clips.size());
		update(new CouplerEquipment(equipment.model(),next,equipment.x(),equipment.y(),equipment.z(),equipment.electric()));
		rebuildWidgets();
	}
	@Override public void removed() {
		super.removed();
		if (!saved && !target.isRemoved() && ((AutomaticCouplerOffset)target).simurail$equipment() == equipment && equipment != original)
			update(original);
	}
	private void confirm() {
		if(minecraft.level != null && minecraft.level.getBlockEntity(pos) instanceof AutomaticCouplerOffset offset) {
offset.simurail$setCouplerOffset(mount[0], mount[1], mount[2]);
		}
		saved = true;
		BbModelClientSync.offer(equipment.model());
		VeilPacketManager.server().sendPacket(new AutomaticCouplerOffsetPacket(pos, mount[0], mount[1], mount[2],
				appearance == types.size() ? CouplerSettings.DUAL : types.get(appearance).id(), length,equipment,
				bufferEnabled ? new CouplerBuffer(travel, frequency, damping) : CouplerBuffer.NATIVE));
		finish();
	}

	private static int toState(double value) {
		return Math.clamp((int)Math.round(AutomaticCouplerOffset.clamp(value) * 16), MIN_STATE, MAX_STATE - 1);
	}

	private static double fromState(int value) {
		return value * 0.0625D;
	}
}
