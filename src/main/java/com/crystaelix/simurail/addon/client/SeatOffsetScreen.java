package com.crystaelix.simurail.addon.client;

import com.crystaelix.simurail.addon.*;
import com.crystaelix.simurail.addon.network.SeatOffsetPacket;
import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.widget.IconButton;
import foundry.veil.api.network.VeilPacketManager;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Direction.Axis;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

public final class SeatOffsetScreen extends Screen {
    final SeatOffsetBlockEntity seat;
    final SeatDragHandles handles = new SeatDragHandles();
    private Vec3 draft;
    private static final int LEFT = 5, TOP = 5, WIDTH = 105, HEIGHT = 95;

    SeatOffsetScreen(SeatOffsetBlockEntity seat) {
        super(Component.translatable("simurail_brake_weakener.gui.seat_offset"));
        this.seat = seat;
        draft = new Vec3(seat.simurail$getSeatOffsetX(), seat.simurail$getSeatOffsetY(), seat.simurail$getSeatOffsetZ());
    }

    Vec3 draft() { return draft; }
    void setAxis(int axis, double value) { draft = draft.with(Axis.values()[axis], SeatOffset.clamp(value)); }

    @Override protected void init() {
        handles.release();
        OffsetRenderState.setPreviewSeat(seat.getBlockPos());
        OffsetRenderUtil.markClientRenderDirty(seat,seat.simurail$hasSeatOffset());
        IconButton confirm = new IconButton(LEFT+WIDTH-23, TOP+HEIGHT-22, AllIcons.I_CONFIRM);
        confirm.setToolTip(Component.translatable("create.action.confirm"));
        confirm.withCallback(() -> {
            VeilPacketManager.server().sendPacket(new SeatOffsetPacket(seat.getBlockPos(), draft.x,draft.y,draft.z));
            onClose();
        });
        addRenderableWidget(confirm);
    }
    @Override public void removed() {
        OffsetRenderState.setPreviewSeat(null);
        if (!seat.isRemoved()) OffsetRenderUtil.markClientRenderDirty(seat,seat.simurail$hasSeatOffset());
        super.removed();
    }
    @Override public void tick() {
        if (minecraft.level != seat.getLevel() || seat.isRemoved() || seat.getLevel().getBlockEntity(seat.getBlockPos()) != seat) onClose();
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g,int x,int y,float partial) { }
    private boolean onPanel(double x,double y) { return x>=LEFT && x<LEFT+WIDTH && y>=TOP && y<TOP+HEIGHT; }
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        handles.draw(g, onPanel(mx,my) ? -10000 : mx, my);
        g.fill(LEFT,TOP,LEFT+WIDTH,TOP+HEIGHT,0xde252932);
        g.drawString(font,title,LEFT+6,TOP+5,0xffffffff);
        for (int i=0; i<3; i++) {
            int y=TOP+20+i*16;
            g.drawString(font, "XYZ".substring(i,i+1), LEFT+8,y,SeatDragHandles.COLORS[i]);
            g.drawString(font,String.format(Locale.ROOT,"%+.4f",draft.get(Axis.values()[i])),LEFT+24,y,0xffeeeeee);
        }
        g.drawCenteredString(font,Component.translatable("simurail_brake_weakener.gui.seat_offset.drag"),width/2,height-14,0xffffffff);
        super.render(g,mx,my,partial);
    }
    @Override public boolean mouseClicked(double x,double y,int button) {
        if (button==0 && !onPanel(x,y) && handles.press(x,y)) return true;
        return super.mouseClicked(x,y,button);
    }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        return button==0 && handles.drag(this::setAxis,x,y,hasShiftDown()) || super.mouseDragged(x,y,button,dx,dy);
    }
    @Override public boolean mouseReleased(double x,double y,int button) {
        return button==0 && handles.release() || super.mouseReleased(x,y,button);
    }
    @Override public boolean mouseScrolled(double x,double y,double sx,double sy) {
        if (onPanel(x,y) && y>=TOP+16 && y<TOP+64 && sy!=0) {
            int axis=(int)(y-TOP-16)/16;
            setAxis(axis,draft.get(Axis.values()[axis])+Math.signum(sy)*(hasShiftDown() ? .5 : 1./16));
            return true;
        }
        return super.mouseScrolled(x,y,sx,sy);
    }
}
