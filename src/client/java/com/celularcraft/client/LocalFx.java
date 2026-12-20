package com.celularcraft.client;

import com.celularcraft.CelularCraft;
import com.celularcraft.FabricHost;
import com.celularcraft.cosmetics.FxEngine;
import com.celularcraft.cosmetics.Limits;
import com.celularcraft.cosmetics.Shapes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleOptions;

import java.util.Map;

/**
 * Cosmeticos no modo LOCAL (servidor sem o CelularCraft): o proprio cliente desenha as particulas dos cosmeticos que VOCE equipou,
 * com a mesma geometria do servidor ({@link FxEngine#emitPlayer}). So voce as ve: os outros jogadores nao tem como recebe-las sem o
 * plugin/mod no servidor. Com o CelularCraft no servidor (ou mundo local) quem gera os efeitos e o servidor e este codigo fica parado.
 */
public final class LocalFx {
	private LocalFx() {}

	private static long tick;
	private static boolean warned;

	/** Chamado a cada tick do cliente. */
	public static void tick(Minecraft mc) {
		LocalPlayer p = mc.player;
		if (p == null || mc.level == null || !ServerSupport.local() || mc.isPaused()) return;
		tick++;
		if (tick % Math.max(1, Limits.stepTicks) != 0) return;
		if (!ClientState.setBool("fx", true) || p.isSpectator() || p.isInvisible() || p.isDeadOrDying()) return;
		Map<String, String> eq = LocalPhone.equippedLocal();
		if (eq.isEmpty()) return;
		try {
			final net.minecraft.client.multiplayer.ClientLevel level = mc.level;
			FxEngine.emitPlayer(eq, p.getX(), p.getY(), p.getZ(), p.yBodyRot, p.getBbHeight(), tick, item -> {
				ParticleOptions po = FabricHost.particle(item);
				if (po == null) return null;
				Shapes.Sink s = (x, y, z) -> level.addParticle(po, x, y, z, 0.0, 0.0, 0.0);
				return s;
			}, Limits.maxPointsPerPlayer, Limits.maxPointsPerStep);
		} catch (Throwable t) {
			if (!warned) {
				warned = true;
				CelularCraft.LOGGER.warn("Falha ao desenhar cosmeticos locais (aviso unico)", t);
			}
		}
	}
}
