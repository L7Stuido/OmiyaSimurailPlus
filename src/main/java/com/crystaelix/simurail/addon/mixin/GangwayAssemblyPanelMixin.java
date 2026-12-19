package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.client.GangwayAssembly;
import com.crystaelix.simurail.addon.GangwaySettings;
import com.crystaelix.simurail.addon.client.CustomGangwayScreen;
import com.crystaelix.simurail.addon.client.bbmodel.BbModelLibrary;
import java.util.Arrays;
import java.util.function.Consumer;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.*;

@Pseudo
@Mixin(targets = "jp.omiyalab.trainlighting.assembly.AssemblyPanel", remap = false)
public abstract class GangwayAssemblyPanelMixin {
    @Shadow private void action(String name, Runnable run) { throw new AssertionError(); }
    @Shadow private void input(String caption, String value, Consumer<String> apply) { throw new AssertionError(); }
    @Shadow private void refresh() { throw new AssertionError(); }
    @Shadow private void error(Exception e) { throw new AssertionError(); }
    @Shadow private static double[] values(String s, int count) { throw new AssertionError(); }
    @Shadow private static String xyz(double x, double y, double z) { throw new AssertionError(); }

    @Inject(method = "details", at = @At("TAIL"))
    private void osp$details(@Coerce Object device, CallbackInfo ci) {
        if (!"COUPLER".equals(String.valueOf(GangwayAssembly.field(device, "kind")))) return;
        var part = (GangwayAssembly.Part) device;
        var g = part.osp$getGangway();
        action(g == null ? "添加绑定风挡" : "移除绑定风挡", () -> {
            part.osp$setGangway(g == null ? new GangwayAssembly() : null);
            refresh();
        });
        if (g == null) return;
        action(g.automatic ? "风挡  连挂后主动连接" : "风挡  连挂后空手右键连接", () -> {
            g.automatic = !g.automatic;
            refresh();
        });
        input("风挡安装格（相对车钩） X Y Z", g.x + " " + g.y + " " + g.z, s -> {
            var a = values(s, 3);
            double distance = a[0]*a[0] + a[1]*a[1] + a[2]*a[2];
            if (Arrays.stream(a).anyMatch(v -> !Double.isFinite(v) || v != Math.rint(v))
                    || distance == 0 || distance > GangwaySettings.SEARCH * GangwaySettings.SEARCH)
                throw new IllegalArgumentException("请选择车钩 8 格内的独立安装格，填写三个整数");
            g.x = (int)a[0];
            g.y = (int)a[1];
            g.z = (int)a[2];
        });
        input("风挡偏移（格） X Y Z", xyz(g.dx, g.dy, g.dz), s -> {
            var a = values(s, 3);
            if (Arrays.stream(a).anyMatch(v -> !Double.isFinite(v) || Math.abs(v) > 4))
                throw new IllegalArgumentException("风挡偏移每轴最多 4 格");
            g.dx = a[0];
            g.dy = a[1];
            g.dz = a[2];
        });
        String label = g.model == null || g.model.isBlank() ? "默认踏板" : g.model.replaceFirst("-[0-9a-f]{16}$", "");
        action("风挡模型  " + label, () -> {
            BbModelLibrary.loadConfiguredModels();
            var ids = BbModelLibrary.getModelIds();
            int next = g.model == null ? 0 : ids.indexOf(g.model) + 1;
            g.model = next < ids.size() ? ids.get(next) : "";
            refresh();
        });
        action("导入风挡模型", () -> {
            try {
                String imported = CustomGangwayScreen.importModel();
                if (imported != null) g.model = imported;
                refresh();
            } catch (Exception e) {
                error(e);
            }
        });
    }
}
