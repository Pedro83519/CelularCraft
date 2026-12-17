package com.celularcraft.client;

import com.celularcraft.CelularCraft;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * Desenha o celular 3D na mao: do proprio jogador (1a e 3a pessoa) e dos outros que o servidor informou que estao com ele
 * sacado. E um modelo desenhado pelo cliente (nao e um item registrado), por isso nao exige nada de clientes sem o mod.
 * Qualquer excecao desliga o desenho 3D e o HUD antigo assume (veja {@link #failed()}).
 */
public final class HeldPhoneRenderer {
	private HeldPhoneRenderer() {}

	private static final Identifier TEX = CelularCraft.id("textures/entity/phone.png");
	private static final int FULL_BRIGHT = 15728880;
	private static final double RANGE_SQ = 48.0 * 48.0;

	private static boolean failed = false;
	private static long lastNs = 0;

	public static boolean failed() {
		return failed;
	}

	public static void register() {
		WorldRenderEvents.AFTER_ENTITIES.register(HeldPhoneRenderer::onWorld);
	}

	public static void reset() {
		lastNs = 0;
	}

	private static void onWorld(WorldRenderContext ctx) {
		PhoneCamera.onWorldFrame();
		long now = System.nanoTime();
		float dt = lastNs == 0 ? 0f : Math.min(0.1f, (now - lastNs) / 1_000_000_000f);
		lastNs = now;
		HeldPhones.update(dt);
		if (failed) return;
		try {
			render(ctx);
		} catch (Throwable t) {
			failed = true;
			CelularCraft.LOGGER.error("Celular 3D na mao desativado por erro de renderizacao; usando o celular na tela", t);
		}
	}

	private static void render(WorldRenderContext ctx) {
		Minecraft mc = Minecraft.getInstance();
		if (!ClientConfig.hand3d || mc.player == null || mc.level == null || PhoneCamera.capturing) return;
		MultiBufferSource consumers = ctx.consumers();
		if (consumers == null) return;
		PoseStack matrices = ctx.matrices();
		Camera cam = ctx.gameRenderer().getMainCamera();
		Vec3 cp = cam.position();
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		boolean firstPerson = !cam.isDetached();

		VertexConsumer vc = null;
		PoseStack.Pose pose = null;

		// ---- o proprio jogador
		float selfP = HeldPhones.selfProgress();
		if (selfP > 0.01f && !mc.player.isSpectator()) {
			if (firstPerson) {
				if (!(mc.screen instanceof PhoneScreen)) {
					vc = consumers.getBuffer(phoneType());
					pose = matrices.last();
					drawFirstPerson(vc, pose, cam, HeldPhones.ease(selfP));
				}
			} else {
				vc = consumers.getBuffer(phoneType());
				pose = matrices.last();
				drawThirdPerson(vc, pose, mc.player, cp, pt, HeldPhones.ease(selfP));
			}
		}

		// ---- outros jogadores (so informados quando o servidor tem o CelularCraft)
		for (AbstractClientPlayer p : mc.level.players()) {
			if (p == mc.player) continue;
			String id = p.getUUID().toString();
			float prog = HeldPhones.progress(id);
			if (prog <= 0.01f) continue;
			if (p.isInvisible() || p.isSpectator() || p.isDeadOrDying() || p.distanceToSqr(mc.player) > RANGE_SQ) continue;
			if (vc == null) {
				vc = consumers.getBuffer(phoneType());
				pose = matrices.last();
			}
			drawThirdPerson(vc, pose, p, cp, pt, HeldPhones.ease(prog));
		}
	}

	private static RenderType phoneType() {
		return RenderTypes.entityCutoutNoCull(TEX);
	}

	// ------------------------------------------------------------------ posicionamento
	private static void drawThirdPerson(VertexConsumer vc, PoseStack.Pose pose, AbstractClientPlayer p, Vec3 cp, float pt, float e) {
		if (p.isSleeping() || p.isFallFlying() || p.isSwimming()) return;
		double x = lerp(pt, p.xo, p.getX()) - cp.x;
		double y = lerp(pt, p.yo, p.getY()) - cp.y;
		double z = lerp(pt, p.zo, p.getZ()) - cp.z;
		double yaw = Math.toRadians(lerpAngle(pt, p.yBodyRotO, p.yBodyRot));
		double fx = -Math.sin(yaw), fz = Math.cos(yaw);       // frente do corpo
		double rx = -Math.cos(yaw), rz = -Math.sin(yaw);      // direita do jogador
		boolean sneak = p.isShiftKeyDown();
		double hold = sneak ? 0.92 : 1.10;
		double drop = (1.0 - e) * 0.45;                       // sobe do quadril ao sacar
		double cx = x + rx * (0.30 - 0.10 * (1 - e)) + fx * (0.34 - 0.12 * (1 - e));
		double cy = y + hold - drop;
		double cz = z + rz * (0.30 - 0.10 * (1 - e)) + fz * (0.34 - 0.12 * (1 - e));
		double hx = x + fx * 0.05, hy = y + (sneak ? 1.27 : 1.55), hz = z + fz * 0.05;
		box(vc, pose, cx, cy, cz, hx - cx, hy - cy, hz - cz);
	}

	private static void drawFirstPerson(VertexConsumer vc, PoseStack.Pose pose, Camera cam, float e) {
		double yaw = Math.toRadians(cam.yRot()), pitch = Math.toRadians(cam.xRot());
		double cyw = Math.cos(yaw), syw = Math.sin(yaw), cp = Math.cos(pitch), sp = Math.sin(pitch);
		double fx = -syw * cp, fy = -sp, fz = cyw * cp;                 // para onde o jogador olha
		double rx = -cyw, ry = 0, rz = -syw;                            // direita da camera
		double ux = ry * fz - rz * fy, uy = rz * fx - rx * fz, uz = rx * fy - ry * fx;   // cima = direita x frente
		double t = System.nanoTime() / 1e9;
		double sway = Math.sin(t * 1.7) * 0.004;
		double out = 1.0 - e;
		double fwd = 0.46 - 0.06 * out, side = 0.19 + 0.12 * out, up = -0.21 - 0.42 * out + sway;
		double cx = fx * fwd + rx * side + ux * up;
		double cy = fy * fwd + ry * side + uy * up;
		double cz = fz * fwd + rz * side + uz * up;
		box(vc, pose, cx, cy, cz, -cx, -cy, -cz);   // camera = origem (coordenadas relativas a camera)
	}

	private static double lerp(float t, double a, double b) {
		return a + (b - a) * t;
	}

	private static double lerpAngle(float t, float a, float b) {
		float d = ((b - a + 540f) % 360f) - 180f;
		return a + d * t;
	}

	// ------------------------------------------------------------------ geometria (PhoneGeometry e codigo puro e testado)
	private static void box(VertexConsumer vc, PoseStack.Pose pose, double cx, double cy, double cz, double tx, double ty, double tz) {
		double[][][] faces = PhoneGeometry.faces(cx, cy, cz, tx, ty, tz);
		if (faces == null) return;
		for (double[][] quad : faces) {
			for (double[] v : quad) {
				vc.addVertex(pose, (float) v[0], (float) v[1], (float) v[2])
					.setColor(255, 255, 255, 255)
					.setUv((float) (v[3] / PhoneGeometry.ATLAS), (float) (v[4] / PhoneGeometry.ATLAS))
					.setOverlay(OverlayTexture.NO_OVERLAY)
					.setLight(FULL_BRIGHT)
					.setNormal(pose, 0f, 1f, 0f);
			}
		}
	}
}
