package com.crystaelix.simurail.addon.client;

import com.crystaelix.simurail.addon.DirectionalPuffSmokeParticleData;
import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import com.crystaelix.simurail.addon.SimurailBrakeWeakenerParticles;
import com.crystaelix.simurail.addon.SmokeEmitterBlockEntity;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.IOException;
import net.irisshaders.iris.api.v0.IrisApi;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** One moving layer of a plume. Layers share a nozzle and flow field, but age independently. */
public final class DirectionalPuffSmokeParticle extends TextureSheetParticle {
    private static final boolean IRIS = ModList.get().isLoaded("iris");
    private static ShaderInstance steamShader;
    private static boolean drawingAfterLevel;
    private static final ParticleRenderType STEAM = (tesselator, textures) -> {
        if (!drawingAfterLevel && shaderPackActive()) return null;
        var buffer = ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT.begin(tesselator, textures);
        // Test against the world, but let other wisps show through this batch.
        // ParticleEngine restores depth writes at the end of its render pass.
        RenderSystem.depthMask(false);
        if (steamShader != null) {
            setSteamLight(Minecraft.getInstance().level);
            RenderSystem.setShader(() -> steamShader);
        }
        return buffer;
    };

    // The late pass sees the vanilla lightmap, not the shader pack's sky lighting.
    // Estimate the sky contribution once per batch, independently of the camera.
    private static void setSteamLight(ClientLevel level) {
        var sky = steamShader.safeGetUniform("SteamSky");
        if (!drawingAfterLevel || level == null || !level.dimensionType().natural()
                || !level.dimensionType().hasSkyLight()) {
            sky.set(0f, 0f, 0f, 0f);
            return;
        }

        float sun = Mth.cos(level.getSunAngle(1));
        float daylight = Mth.clamp((sun + .24f) / .56f, 0, 1);
        daylight *= daylight * (3 - 2 * daylight);
        float rain = level.getRainLevel(1);
        float moon = .085f + .05f * level.getMoonBrightness();
        float light = Mth.lerp(daylight, moon, .93f) * (1 - .28f * rain - .18f * level.getThunderLevel(1));
        float[] horizon = level.effects().getSunriseColor(level.getTimeOfDay(1), 1);
        float warmth = horizon == null ? 0 : horizon[3] * (1 - rain);
        // Below the horizon the sky shifts from amber to cooler twilight.
        float directSun = Mth.clamp((sun + .08f) / .16f, 0, 1);
        float red = light * (1 + warmth * (.10f + .12f * directSun));
        float green = light * (1 - .025f * warmth);
        float blue = light * (1.02f - .26f * warmth * directSun) + .019f * (1 - daylight);
        sky.set(red, green, blue, 1f);
    }

    private static boolean shaderPackActive() {
        return IRIS && IrisApi.getInstance().isShaderPackInUse();
    }

    // REV stores only one translucent surface per pixel. Blend our layers against
    // the resolved scene with world depth testing and the original particle queue.
    public static void renderAfterLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || !shaderPackActive()) return;
        var mc = Minecraft.getInstance();
        var modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix().set(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        drawingAfterLevel = true;
        try {
            mc.particleEngine.render(mc.gameRenderer.lightTexture(), event.getCamera(),
                    event.getPartialTick().getGameTimeDeltaPartialTick(false), event.getFrustum(), type -> type == STEAM);
        } finally {
            drawingAfterLevel = false;
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    public static void registerShader(RegisterShadersEvent event) {
        steamShader = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), SimurailBrakeWeakener.id("steam"),
                    DefaultVertexFormat.PARTICLE), shader -> steamShader = shader);
        } catch (IOException e) {
            com.mojang.logging.LogUtils.getLogger().warn("Could not load steam shader, using the active particle shader", e);
        }
    }

    private enum Layer {
        CORE(17, .27f, .57f, .72f, .008f),
        BODY(78, .25f, 1.55f, .40f, .021f),
        WISP(98, .28f, 2.14f, .26f, .040f);

        final int ticks;
        final float startRadius, endRadius, opacity, spread;

        Layer(int ticks, float startRadius, float endRadius, float opacity, float spread) {
            this.ticks = ticks;
            this.startRadius = startRadius;
            this.endRadius = endRadius;
            this.opacity = opacity;
            this.spread = spread;
        }
    }

    private final Layer layer;
    private final Vec3 axis;
    private final double acceleration;
    private final double range;
    private final float spin;
    private final float scale;
    private final float opacity;
    private double jetSpeed;
    private double travel;
    private double carryX, carryY, carryZ;
    private float previousAlpha;
    private float previousRadius;
    private int cachedLight = -1;

    private DirectionalPuffSmokeParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites,
            DirectionalPuffSmokeParticleData data, Vec3 carrier, Vec3 axis, Layer layer, float coverage) {
        super(level, x, y, z);
        this.layer = layer;
        this.axis = axis;
        this.range = data.maximumDistance();
        acceleration = axis.dot(new Vec3(data.accelerationX(), data.accelerationY(), data.accelerationZ()));
        jetSpeed = axis.dot(new Vec3(data.velocityX(), data.velocityY(), data.velocityZ())) * (.9 + .2 * random.nextDouble());
        carryX = carrier.x;
        carryY = carrier.y;
        carryZ = carrier.z;

        // Scatter in the nozzle plane, including for side-mounted and downward steam jets.
        Vec3 offset = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian());
        offset = offset.subtract(axis.scale(axis.dot(offset)));
        setPos(x + offset.x * .048, y + offset.y * .048, z + offset.z * .048);
        xo = this.x;
        yo = this.y;
        zo = this.z;
        setParticleSpeed(offset.x * layer.spread, offset.y * layer.spread, offset.z * layer.spread);
        hasPhysics = false;
        lifetime = Math.round(layer.ticks * (.82f + .36f * random.nextFloat()));
        spin = (random.nextFloat() - .5f) * .066f;
        oRoll = roll = random.nextFloat() * Mth.TWO_PI;
        scale = .8f + .4f * random.nextFloat();
        float strength = 1;
        if (data.soot() > 0) {
            // Hot soot is dense near the nozzle. Outer wisps mix with clear air.
            float load = data.soot() / (float) DirectionalPuffSmokeParticleData.MAX_SOOT;
            float shade = switch (layer) {
                case CORE -> .052f;
                case BODY -> .105f;
                case WISP -> .225f;
            };
            shade += (1 - load) * .24f;
            setColor(shade, shade * .98f, shade * .95f);
            strength = .38f + .62f * load;
        }
        opacity = Math.min(.96f, layer.opacity * coverage * strength * (.84f + .25f * random.nextFloat()));
        previousRadius = quadSize = layer.startRadius * scale;
        previousAlpha = alpha = layer == Layer.CORE ? opacity * .65f : 0;
        pickSprite(sprites);
    }

    @Override
    public void tick() {
        xo = x;
        yo = y;
        zo = z;
        oRoll = roll;
        previousRadius = quadSize;
        previousAlpha = alpha;
        if (age >= lifetime || travel >= range) {
            remove();
            return;
        }
        age++;
        cachedLight = -1;
        double step = Math.min(range - travel, jetSpeed);
        travel += step;
        jetSpeed = (jetSpeed + acceleration * Math.max(0, 1 - age / 16.0)) * .988;
        // A fresh puff travels with the nozzle, then sheds that velocity to the surrounding air.
        double drag = .94 - .10 * Math.min(1, age / 12.0);
        float phase = (level.getGameTime() % 65536L) * .095f;
        float swirl = .0045f * Math.min(1, age / 12f);
        xd = xd * .966 + swirl * Mth.sin((float) (y * 1.7 + z * .7) + phase);
        yd = yd * .966 + .0022 + swirl * .6 * Mth.cos((float) (x * 1.3 - z) - phase);
        zd = zd * .966 + swirl * Mth.cos((float) (y * 1.4 + x * .7) - phase);
        move(axis.x * step + carryX + xd, axis.y * step + carryY + yd, axis.z * step + carryZ + zd);
        carryX *= drag;
        carryY *= drag;
        carryZ *= drag;

        float life = (float) age / lifetime;
        float progress = Math.max(life, (float) (travel / range));
        roll += spin;
        quadSize = scale * Mth.lerp(1 - (1 - progress) * (1 - progress), layer.startRadius, layer.endRadius);
        float fade = Mth.clamp((progress - .23f) / .77f, 0, 1);
        alpha = opacity * (layer == Layer.CORE ? 1 : Math.min(1, age / 2f)) * (1 - fade * fade * (3 - 2 * fade));
    }

    @Override
    protected int getLightColor(float partialTick) {
        if (cachedLight == -1) cachedLight = super.getLightColor(partialTick);
        return cachedLight;
    }

    @Override
    public float getQuadSize(float partialTick) {
        return Mth.lerp(partialTick, previousRadius, quadSize);
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partialTick) {
        float current = alpha;
        alpha = Mth.lerp(partialTick, previousAlpha, current);
        if (alpha >= .012f) super.render(buffer, camera, partialTick);
        alpha = current;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return STEAM;
    }

    private record Provider(SpriteSet sprites) implements ParticleProvider<DirectionalPuffSmokeParticleData> {
        @Override
        public Particle createParticle(DirectionalPuffSmokeParticleData data, ClientLevel level,
                double x, double y, double z, double velocityX, double velocityY, double velocityZ) {
            var mc = Minecraft.getInstance();
            Vec3 carrier = new Vec3(velocityX, velocityY, velocityZ);
            Vec3 axis = new Vec3(data.velocityX(), data.velocityY(), data.velocityZ()).normalize();
            double distance = mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(x, y, z);
            int count = Mth.clamp(data.density(), 1, SmokeEmitterBlockEntity.MAX_DENSITY);
            if (distance > 96 * 96) count = 1;
            else if (distance > 32 * 32) count = (count + 1) / 2;
            // Each pair shares one billboard. Stagger the short core and wide wisps
            // across ticks while keeping a continuous body even at minimum density.
            int samples = (count + 1) / 2;
            float coverage = 1 + .65f * (count - samples) / samples;
            int phase = (int) (level.getGameTime() & 1) * 2;
            for (int i = 1; i < samples; i++) {
                Layer layer = switch ((i + phase) % 4) {
                    case 1 -> Layer.CORE;
                    case 3 -> Layer.WISP;
                    default -> Layer.BODY;
                };
                mc.particleEngine.add(new DirectionalPuffSmokeParticle(
                        level, x, y, z, sprites, data, carrier, axis, layer, coverage));
            }
            return new DirectionalPuffSmokeParticle(level, x, y, z, sprites, data, carrier, axis, Layer.BODY, coverage);
        }
    }

    public static void registerParticleProvider(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(SimurailBrakeWeakenerParticles.DIRECTIONAL_PUFF_SMOKE.get(), Provider::new);
    }
}
