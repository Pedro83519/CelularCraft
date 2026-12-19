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
			Entity e = mc.level.getEntity(as.id);
			if (!(e instanceof AbstractClientPlayer p)) return;
			float k = HeldPhones.armBlend(p);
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
		HITS.clear();
		lastModel = null;
		lastState = null;
	}
}
