package com.celularcraft.cosmetics;

import com.celularcraft.Host;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Efeitos dos cosmeticos, gerados no SERVIDOR com particulas comuns (por isso quem nao tem o mod tambem os ve).
 * A escolha dos pontos e o controle de desempenho (Limits) sao independentes de plataforma; cada Host so sabe
 * emitir UMA particula numa posicao ({@link Host#emitter}).
 */
public final class FxEngine {
	private FxEngine() {}

	private static final Random RND = new Random();
	/** Ordem de prioridade quando o teto por jogador nao comporta tudo. */
	private static final Slot[] PRIORITY = {Slot.WINGS, Slot.HALO, Slot.SPECIAL, Slot.ORBIT, Slot.AURA, Slot.TRAIL};

	/** Estatisticas do ultimo passo (usadas nos testes e no log de diagnostico). */
	public static volatile int lastStepPoints, lastStepPlayers, lastStepSkipped;

	/** Gerador do item; com "particle2" alterna as duas particulas ponto a ponto (efeito de duas cores/texturas). */
	static Shapes.Sink sinkFor(Host host, Host.Player p, Catalog.Item it) {
		Shapes.Sink a = host.emitter(p, it);
		if (a == null || it.particle2.isEmpty()) return a;
		Catalog.Item second = new Catalog.Item();
		second.id = it.id;
		second.slot = it.slot;
		second.particle = it.particle2;
		second.color = it.color2;
		second.size = it.size;
		Shapes.Sink b = host.emitter(p, second);
		if (b == null) return a;
		int[] k = {0};
		return (x, y, z) -> {
			if ((k[0]++ & 1) == 0) a.at(x, y, z);
			else b.at(x, y, z);
		};
	}

	/** Chamado a cada tick do servidor; so age a cada Limits.stepTicks ticks. */
	public static void tick(Host host, long tick, Function<UUID, Map<String, String>> equipped, Predicate<UUID> fxOn) {
		int step = Math.max(1, Limits.stepTicks);
		if (tick % step != 0) return;
		Catalog cat = Catalog.get();

		List<Host.Player> active = new ArrayList<>();
		for (Host.Player p : host.players()) {
			if (p.spectator() || p.invisible() || p.dead()) continue;
			Map<String, String> eq = equipped.apply(p.uuid());
			if (eq == null || eq.isEmpty() || !fxOn.test(p.uuid())) continue;
			active.add(p);
		}
		int points = 0, skipped = 0;
		int n = active.size();
		int start = n == 0 ? 0 : (int) ((tick / step) % n);   // rodizio: quem fica sem verba num passo comeca o proximo
		for (int k = 0; k < n; k++) {
			Host.Player p = active.get((start + k) % n);
			Map<String, String> eq = equipped.apply(p.uuid());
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
				Shapes.Sink sink = sinkFor(host, p, it);
				if (sink == null) continue;
				Shapes.emit(slot, it.shape, p.x(), p.y(), p.z(), p.bodyYaw(), p.height(), tick, RND, sink);
				mine += cost;
				points += cost;
			}
		}
		lastStepPoints = points;
		lastStepPlayers = n;
		lastStepSkipped = skipped;
	}
}
