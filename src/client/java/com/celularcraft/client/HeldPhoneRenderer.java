package com.celularcraft.client;

import com.celularcraft.CelularCraft;
import com.celularcraft.looks.PhoneLooks;
import com.celularcraft.looks.PhoneLooks.Look;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Desenha o celular 3D na mao (3.3.0): na MAO ESQUERDA (off hand) do personagem.
 * <ul>
 * <li>1a pessoa: o proprio braco esquerdo (com a pele do jogador) sobe da parte de baixo da tela segurando o celular, com
 *     a tela virada para a camera; o celular fica "dormindo" (tela escura com o ultimo aplicativo) com a interface fechada.</li>
 * <li>3a pessoa (o proprio jogador e os outros que o servidor informou): o mixin leva o braco esquerdo a pose de uso e o
 *     celular e posto exatamente na mao ({@link OffHandPose}). Se o mixin nao rodar, ou se o jogador tem item na off hand /
 *     esta usando item / nadando etc., o celular aparece flutuando a frente do corpo (modo 3.1/3.2).</li>
 * </ul>
 * Nao e um item registrado (funciona em servidores sem Fabric) e nao mexe no item real da off hand: se ela tem um item, ele
 * apenas deixa de ser DESENHADO enquanto o celular esta a mostra ({@link OffhandHide}) e volta quando o celular e guardado. Qualquer excecao desliga o
 * desenho 3D (veja {@link #failed()}) e o celular do canto da tela assume.
 */
public final class HeldPhoneRenderer {
	private HeldPhoneRenderer() {}

	private static final int FULL_BRIGHT = 15728880;
	private static final double RANGE_SQ = 48.0 * 48.0;

	private static boolean failed = false;
	private static long lastNs = 0;
	private static float lastDt = 0f;
	private static final ScreenTexture SELF_SCREEN = new ScreenTexture("self", false);
	private static final ScreenTexture STANDBY_SCREEN = new ScreenTexture("standby", true);
	private static final Map<String, Identifier> CASE_TEX = new HashMap<>();
	private static final Map<PhoneLooks.Model, PhoneMesh.Built> MESH = new HashMap<>();

	public static boolean failed() {
		return failed;
	}

	public static void register() {
		WorldRenderEvents.AFTER_ENTITIES.register(HeldPhoneRenderer::onWorld);
	}

	public static void reset() {
		lastNs = 0;
		SELF_SCREEN.release();
		STANDBY_SCREEN.release();
		ArmPoseHook.reset();
	}

	private static void onWorld(WorldRenderContext ctx) {
		PhoneCamera.onWorldFrame();
		ArmPoseHook.frame++;
		long now = System.nanoTime();
		float dt = lastNs == 0 ? 0f : Math.min(0.1f, (now - lastNs) / 1_000_000_000f);
		lastNs = now;
		lastDt = dt;
		HeldPhones.update(dt);
		if (failed) return;
		try {
			render(ctx);
		} catch (Throwable t) {
			failed = true;
			SELF_SCREEN.release();
			STANDBY_SCREEN.release();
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

		// ---- o proprio jogador
		float selfP = HeldPhones.selfProgress();
		if (selfP > 0.01f && !mc.player.isSpectator()) {
			float e = HeldPhones.ease(selfP);
			// tela em brilho total quando a interface esta aberta, ha chamada ou chegou mensagem; apagada de leve no resto
			SELF_SCREEN.setTarget(mc.screen instanceof PhoneScreen || ClientState.call() != null || HandNotice.active(System.currentTimeMillis()) ? ScreenAnim.ACTIVE : ScreenAnim.REST);
			Look look = HeldPhones.lookOf("", true);
			if (firstPerson) {
				// quadro que vai ser capturado no modo Mundo da videochamada: sem braco/celular, o outro lado ve o mundo limpo
				if (!(mc.screen instanceof PhoneScreen) && !PhoneVideo.captureDue()) drawFirstPerson(consumers, matrices, cam, mc.player, look, e);
			} else {
				drawThirdPerson(consumers, matrices, mc.player, cp, pt, e, look, SELF_SCREEN);
			}
		} else {
			SELF_SCREEN.setTarget(0f);
		}

		// ---- outros jogadores (so informados quando o servidor tem o CelularCraft)
		for (AbstractClientPlayer p : mc.level.players()) {
			if (p == mc.player) continue;
			String id = p.getUUID().toString();
			float prog = HeldPhones.progress(id);
			if (prog <= 0.01f) continue;
			if (p.isInvisible() || p.isSpectator() || p.isDeadOrDying() || p.distanceToSqr(mc.player) > RANGE_SQ) continue;
			STANDBY_SCREEN.setTarget(ScreenAnim.REST);
			drawThirdPerson(consumers, matrices, p, cp, pt, HeldPhones.ease(prog), HeldPhones.lookOf(id, false), STANDBY_SCREEN);
		}
	}

	// ------------------------------------------------------------------ texturas e malhas
	private static Identifier caseTexture(Look l) {
		return CASE_TEX.computeIfAbsent(l.id(), k -> CelularCraft.id(l.texturePath()));
	}

	private static PhoneMesh.Built mesh(Look l) {
		return MESH.computeIfAbsent(l.model(), PhoneMesh::build);
	}

	// ------------------------------------------------------------------ 1a pessoa: braco esquerdo + celular
	private static void drawFirstPerson(MultiBufferSource consumers, PoseStack matrices, Camera cam, AbstractClientPlayer pl, Look look, float e) {
		double yaw = Math.toRadians(cam.yRot()), pitch = Math.toRadians(cam.xRot());
		double cyw = Math.cos(yaw), syw = Math.sin(yaw), cp = Math.cos(pitch), sp = Math.sin(pitch);
		double[] f = {-syw * cp, -sp, cyw * cp};
		double[] r = {-cyw, 0, -syw};
		double[] u = {r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0]};
		boolean slim = pl.getSkin().model() == PlayerModelType.SLIM;
		// o celular ocupa o lugar da off hand: o item dela e escondido so no desenho (OffhandHide), mas continua no slot
		boolean usingOff = pl.isUsingItem() && pl.getUsedItemHand() == net.minecraft.world.InteractionHand.OFF_HAND;
		boolean armFree = OffhandRule.firstPersonArm(pl.getOffhandItem().isEmpty(), OffhandHide.firstHooked(), usingOff);
		double t = System.nanoTime() / 1e9;
		PoseStack.Pose pose = matrices.last();
		double scale = ClientConfig.phoneScale / 100.0;
		double ox = ClientConfig.phoneOffX / 100.0, oy = ClientConfig.phoneOffY / 100.0;

		double[] center;
		double[][] base;
		double[] hand = null, shoulder = null;
		if (armFree) {
			OffHandPose.First fp = OffHandPose.first(f, r, u, e, t, slim);
			center = shift(fp.center(), r, u, ox, oy);
			hand = shift(fp.hand(), r, u, ox, oy);
			shoulder = shift(fp.shoulder(), r, u, ox, oy);
			base = fp.basis();
		} else {
			// off hand em uso (ou o gancho que esconde o item nao esta ativo): o item vanilla ocupa o canto esquerdo, entao o celular aparece a direita, sem braco (modo antigo)
			double out = 1.0 - e;
			double fwd = 0.46 - 0.06 * out, side = 0.19 + 0.12 * out, up = -0.21 - 0.42 * out;
			center = new double[]{f[0] * fwd + r[0] * side + u[0] * up, f[1] * fwd + r[1] * side + u[1] * up, f[2] * fwd + r[2] * side + u[2] * up};
			center = shift(center, r, u, ox, oy);
			double[] n = PhoneMesh.norm(-center[0], -center[1], -center[2]);
			base = PhoneMesh.basis(n, u);
		}
		if (hand != null) {
			Identifier skin = pl.getSkin().body().texturePath();
			double[] up0 = {u[0] + r[0] * 0.2, u[1] + r[1] * 0.2, u[2] + r[2] * 0.2};
			List<double[][]> arm = PhoneMesh.arm(shoulder, hand, OffHandPose.ARM_HALF, slim, up0);
			VertexConsumer vc = consumers.getBuffer(RenderTypes.entityCutoutNoCull(skin));
			for (double[][] q : arm) emitWorld(vc, pose, q, 64.0);
		}
		drawPhone(consumers, pose, center, base, scale, look, SELF_SCREEN);
	}

	private static double[] shift(double[] c, double[] r, double[] u, double ox, double oy) {
		return new double[]{c[0] + r[0] * ox + u[0] * oy, c[1] + r[1] * ox + u[1] * oy, c[2] + r[2] * ox + u[2] * oy};
	}

	// ------------------------------------------------------------------ 3a pessoa
	private static void drawThirdPerson(MultiBufferSource consumers, PoseStack matrices, AbstractClientPlayer p, Vec3 cp, float pt, float e, Look look, ScreenTexture screen) {
		if (p.isSleeping() || p.isFallFlying() || p.isSwimming()) return;
		PoseStack.Pose pose = matrices.last();
		double x = lerp(pt, p.xo, p.getX()) - cp.x;
		double y = lerp(pt, p.yo, p.getY()) - cp.y;
		double z = lerp(pt, p.zo, p.getZ()) - cp.z;
		double yawDeg = lerpAngle(pt, p.yBodyRotO, p.yBodyRot);
		double scale = ClientConfig.phoneScale / 100.0;
		boolean sneak = p.isShiftKeyDown();
		if (HeldPhones.armBlend(p) > 0.001f && ArmPoseHook.armPosed(p.getId())) {
			// modo off hand: o braco esquerdo esta na pose de uso; o celular fica na mao
			boolean slim = p.getSkin().model() == PlayerModelType.SLIM;
			OffHandPose.Result res = OffHandPose.third(x, y, z, yawDeg, sneak, slim, e);
			drawPhone(consumers, pose, res.center(), res.basis(), scale * Math.min(1.0, e * 1.6), look, screen);
			return;
		}
		// modo flutuante (antigo): a frente do corpo, do lado direito
		double yaw = Math.toRadians(yawDeg);
		double fx = -Math.sin(yaw), fz = Math.cos(yaw);       // frente do corpo
		double rx = -Math.cos(yaw), rz = -Math.sin(yaw);      // direita do jogador
		double hold = sneak ? 0.92 : 1.10;
		double drop = (1.0 - e) * 0.45;
		double cx = x + rx * (0.30 - 0.10 * (1 - e)) + fx * (0.34 - 0.12 * (1 - e));
		double cy = y + hold - drop;
		double cz = z + rz * (0.30 - 0.10 * (1 - e)) + fz * (0.34 - 0.12 * (1 - e));
		double hx = x + fx * 0.05, hy = y + (sneak ? 1.27 : 1.55), hz = z + fz * 0.05;
		double[] n = PhoneMesh.norm(hx - cx, hy - cy, hz - cz);
		drawPhone(consumers, pose, new double[]{cx, cy, cz}, PhoneMesh.basis(n, new double[]{0, 1, 0}), scale, look, screen);
	}

	// ------------------------------------------------------------------ desenho do aparelho
	private static void drawPhone(MultiBufferSource consumers, PoseStack.Pose pose, double[] c, double[][] bas, double scale, Look look, ScreenTexture screen) {
		PhoneMesh.Built m = mesh(look);
		VertexConsumer body = consumers.getBuffer(RenderTypes.entityCutoutNoCull(caseTexture(look)));
		for (double[][] q : m.body()) emitLocal(body, pose, q, c, bas, scale, PhoneMesh.ATLAS);
		Identifier scr = screen.update(lastDt);
		if (scr != null) {
			VertexConsumer sv = consumers.getBuffer(RenderTypes.entityCutoutNoCull(scr));
			emitLocal(sv, pose, m.screen(), c, bas, scale, 1.0);
		}
	}

	private static void emitLocal(VertexConsumer vc, PoseStack.Pose pose, double[][] q, double[] c, double[][] bas, double scale, double uvDiv) {
		for (double[] v : q) {
			double lx = v[0] * scale, ly = v[1] * scale, lz = v[2] * scale;
			float x = (float) (c[0] + bas[0][0] * lx + bas[1][0] * ly + bas[2][0] * lz);
			float y = (float) (c[1] + bas[0][1] * lx + bas[1][1] * ly + bas[2][1] * lz);
			float z = (float) (c[2] + bas[0][2] * lx + bas[1][2] * ly + bas[2][2] * lz);
			vertex(vc, pose, x, y, z, (float) (v[3] / uvDiv), (float) (v[4] / uvDiv), v[5]);
		}
	}

	/** Quadro ja em coordenadas de mundo (relativas a camera). */
	private static void emitWorld(VertexConsumer vc, PoseStack.Pose pose, double[][] q, double uvDiv) {
		for (double[] v : q) vertex(vc, pose, (float) v[0], (float) v[1], (float) v[2], (float) (v[3] / uvDiv), (float) (v[4] / uvDiv), v[5]);
	}

	private static void vertex(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float u, float v, double shade) {
		int s = (int) Math.max(0, Math.min(255, Math.round(255 * shade)));
		vc.addVertex(pose, x, y, z)
			.setColor(s, s, s, 255)
			.setUv(u, v)
			.setOverlay(OverlayTexture.NO_OVERLAY)
			.setLight(FULL_BRIGHT)
			.setNormal(pose, 0f, 1f, 0f);
	}

	private static double lerp(float t, double a, double b) {
		return a + (b - a) * t;
	}

	private static double lerpAngle(float t, float a, float b) {
		float d = ((b - a + 540f) % 360f) - 180f;
		return a + d * t;
	}
}
