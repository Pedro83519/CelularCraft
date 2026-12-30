package com.celularcraft.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.Entity;

import java.util.HashMap;
import java.util.Map;

/**
 * Chamado pelo mixin ({@code HumanoidModelMixin}) no fim de HumanoidModel.setupAnim: leva o braco esquerdo do jogador que
 * esta com o celular na mao ate a pose de uso ({@link OffHandPose#ARM_X}/Y), misturando com a animacao normal conforme a
 * animacao de levantar/abaixar (HeldPhones.armBlend). Registra quais entidades foram posicionadas para o renderizador saber
 * que a posicao da mao e confiavel; se o mixin nao rodar (versao diferente do jogo), o celular volta ao modo flutuante.
 */
public final class ArmPoseHook {
	private ArmPoseHook() {}

	/** Quadro atual (incrementado pelo renderizador a cada quadro do mundo). */
	static int frame = 0;
	private static final Map<Integer, Integer> HITS = new HashMap<>();
	private static Object lastModel, lastState;
	private static int lastFrame = -1;

	/** Entidades desenhadas no GUI (janela da videochamada) com o braco esquerdo levantado: id -> instante (ms) ate quando vale. */
	private static final Map<Integer, Long> FORCED = new HashMap<>();

	/** Entidades desenhadas no GUI DE COSTAS (2a pessoa): id -> instante ate quando vale. */
	private static final Map<Integer, Long> BACK = new HashMap<>();

	/** Pede o braco levantado (pose de uso do celular) para a entidade com este id nos proximos ~300 ms (o desenho no GUI e adiado ate o fim do quadro). */
	public static void force(int entityId) {
		force(entityId, false);
	}

	/** Igual a {@link #force(int)}; com back=true o boneco tambem e girado 180 graus (visto de costas) so enquanto desenhado no GUI. */
	public static void force(int entityId, boolean back) {
		long until = System.currentTimeMillis() + 300;
		FORCED.put(entityId, until);
		if (back) BACK.put(entityId, until);
		else BACK.remove(entityId);
		if (FORCED.size() > 16) FORCED.entrySet().removeIf(en -> en.getValue() < System.currentTimeMillis());
		if (BACK.size() > 16) BACK.entrySet().removeIf(en -> en.getValue() < System.currentTimeMillis());
	}

	/** O boneco desta entidade deve ser girado 180 graus agora? */
	static boolean backForced(int entityId) {
		Long until = BACK.get(entityId);
		return until != null && until >= System.currentTimeMillis() && forced(entityId);
	}

	/** A entidade esta sendo desenhada agora na janela da videochamada (com o celular)? */
	public static boolean isForced(int entityId) {
		return forced(entityId);
	}

	private static boolean forced(int entityId) {
		Long until = FORCED.get(entityId);
		return until != null && until >= System.currentTimeMillis();
	}

	/** O braco desta entidade foi posicionado nos ultimos quadros? */
	public static boolean armPosed(int entityId) {
		Integer f = HITS.get(entityId);
		return f != null && frame - f <= 3;
	}

	public static void apply(Object model, HumanoidRenderState state, ModelPart leftArm) {
		try {
			if (!(state instanceof AvatarRenderState as)) return;
			Minecraft mc = Minecraft.getInstance();
			if (mc.level == null) return;
			// a mesma chamada pode chegar duas vezes (metodo e ponte): aplica uma unica vez por (modelo, estado, quadro)
			if (model == lastModel && state == lastState && frame == lastFrame) return;
			float k;
			if (forced(as.id)) {
				k = 1f;
				// 2a pessoa: gira o modelo inteiro (a raiz) 180 graus. A pose e refeita do zero a cada quadro, entao nao acumula.
				if (backForced(as.id) && model instanceof net.minecraft.client.model.Model m) m.root().yRot = (float) Math.PI;
			} else {
				Entity e = mc.level.getEntity(as.id);
				if (!(e instanceof AbstractClientPlayer p)) return;
				k = HeldPhones.armBlend(p);
			}
			if (k <= 0.001f) return;
			lastModel = model;
			lastState = state;
			lastFrame = frame;
			leftArm.xRot += (OffHandPose.ARM_X - leftArm.xRot) * k;
			leftArm.yRot += (OffHandPose.ARM_Y - leftArm.yRot) * k;
			leftArm.zRot += (OffHandPose.ARM_Z - leftArm.zRot) * k;
			HITS.put(as.id, frame);
			if (HITS.size() > 256) HITS.entrySet().removeIf(en -> frame - en.getValue() > 10);
		} catch (Throwable t) {
			// nunca derruba a renderizacao do jogador por causa do celular
		}
	}

	public static void reset() {
		FORCED.clear();
		BACK.clear();
		HITS.clear();
		lastModel = null;
		lastState = null;
	}
}
