package com.celularcraft.cosmetics;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Efeitos dos cosmeticos, gerados no SERVIDOR com particulas comuns. Por isso todo jogador proximo os ve,
 * inclusive quem nao tem o mod. (Modelos 3D como capas e roupas exigiriam um renderizador no cliente; nao fazem parte da 3.0.)
 * O desempenho e controlado por {@link Limits}.
 */
public final class Fx {
	private Fx() {}

	private static final Random RND = new Random();
	/** Ordem de prioridade quando o teto por jogador nao comporta tudo. */
	private static final Slot[] PRIORITY = {Slot.WINGS, Slot.HALO, Slot.ORBIT, Slot.AURA, Slot.TRAIL};

	/** Estatisticas do ultimo passo (usadas nos testes e no log de diagnostico). */
	public static volatile int lastStepPoints, lastStepPlayers, lastStepSkipped;

	/** Particula do item. "dust" usa a cor (e o tamanho) do item; as demais particulas do jogo tem cor propria e nao podem ser tingidas. */
	static ParticleOptions particle(Catalog.Item it) {
		if (it.particle.equals("dust")) return new DustParticleOptions(it.color & 0xFFFFFF, it.size);
		return switch (it.particle) {
			case "heart" -> ParticleTypes.HEART;
			case "note" -> ParticleTypes.NOTE;
			case "flame" -> ParticleTypes.FLAME;
			case "soul_fire_flame" -> ParticleTypes.SOUL_FIRE_FLAME;
			case "end_rod" -> ParticleTypes.END_ROD;
			case "enchant" -> ParticleTypes.ENCHANT;
			case "happy_villager" -> ParticleTypes.HAPPY_VILLAGER;
			case "snowflake" -> ParticleTypes.SNOWFLAKE;
			case "electric_spark" -> ParticleTypes.ELECTRIC_SPARK;
			case "glow" -> ParticleTypes.GLOW;
			case "witch" -> ParticleTypes.WITCH;
			case "crit" -> ParticleTypes.CRIT;
			case "soul" -> ParticleTypes.SOUL;
			case "cherry_leaves" -> ParticleTypes.CHERRY_LEAVES;
			case "firework" -> ParticleTypes.FIREWORK;
			default -> null;
		};
	}

	/** Chamado a cada tick do servidor; so age a cada Limits.stepTicks ticks. */
	public static void tick(MinecraftServer server, long tick, Function<UUID, Map<String, String>> equipped, Predicate<UUID> fxOn) {
		int step = Math.max(1, Limits.stepTicks);
		if (tick % step != 0) return;
		Catalog cat = Catalog.get();

		List<ServerPlayer> active = new ArrayList<>();
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			if (p.isSpectator() || p.isInvisible() || p.isDeadOrDying()) continue;
			Map<String, String> eq = equipped.apply(p.getUUID());
			if (eq == null || eq.isEmpty() || !fxOn.test(p.getUUID())) continue;
			active.add(p);
		}
		int points = 0, skipped = 0;
		int n = active.size();
		int start = n == 0 ? 0 : (int) ((tick / step) % n);   // rodizio: quem fica sem verba num passo comeca o proximo
		for (int k = 0; k < n; k++) {
			ServerPlayer p = active.get((start + k) % n);
			if (!(p.level() instanceof ServerLevel sl)) continue;
			Map<String, String> eq = equipped.apply(p.getUUID());
			int mine = 0;
			for (Slot slot : PRIORITY) {
				String id = eq.get(slot.key());
				if (id == null) continue;
				Catalog.Item it = cat.item(id);
				if (it == null || it.slot != slot) continue;
				int cost = Shapes.cost(slot);
				if (mine + cost > Limits.maxPointsPerPlayer || points + cost > Limits.maxPointsPerStep) {
					skipped++;
					continue;
				}
				ParticleOptions po = particle(it);
				if (po == null) continue;
				Shapes.emit(slot, p.getX(), p.getY(), p.getZ(), p.yBodyRot, p.getBbHeight(), tick, RND,
					(x, y, z) -> sl.sendParticles(po, x, y, z, 1, 0.0, 0.0, 0.0, 0.0));
				mine += cost;
				points += cost;
			}
		}
		lastStepPoints = points;
		lastStepPlayers = n;
		lastStepSkipped = skipped;
	}
}
