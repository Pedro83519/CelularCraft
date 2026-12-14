package com.celularcraft.cosmetics;

import com.celularcraft.CelularCraft;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Limites de desempenho dos efeitos (valem no servidor). Cada particula enviada vira um pacote para cada jogador
 * proximo, entao o custo cresce com (particulas x espectadores). Ajustaveis em config/celularcraft/cosmetics.json:
 * {"stepTicks":4,"maxPointsPerPlayer":26,"maxPointsPerStep":300}. Valores fora da faixa sao corrigidos.
 */
public final class Limits {
	private Limits() {}

	/** Intervalo entre passos de animacao (ticks). Maior = menos particulas por segundo. */
	public static volatile int stepTicks = 4;
	/** Teto de particulas por jogador em cada passo (itens inteiros: se um item nao cabe, e pulado). */
	public static volatile int maxPointsPerPlayer = 26;
	/** Teto de particulas de TODOS os jogadores em cada passo; o excedente e adiado (rodizio justo entre jogadores). */
	public static volatile int maxPointsPerStep = 300;

	public static void reset() {
		stepTicks = 4;
		maxPointsPerPlayer = 26;
		maxPointsPerStep = 300;
	}

	public static void load(Path file) {
		reset();
		if (file == null || !Files.isRegularFile(file)) return;
		try {
			JsonObject o = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
			stepTicks = clamp(o, "stepTicks", stepTicks, 2, 40);
			maxPointsPerPlayer = clamp(o, "maxPointsPerPlayer", maxPointsPerPlayer, 0, 60);
			maxPointsPerStep = clamp(o, "maxPointsPerStep", maxPointsPerStep, 0, 5000);
		} catch (Exception e) {
			CelularCraft.LOGGER.warn("cosmetics.json ilegivel ({}): usando os limites padrao", e.toString());
			reset();
		}
	}

	private static int clamp(JsonObject o, String k, int def, int lo, int hi) {
		if (!o.has(k) || !o.get(k).isJsonPrimitive()) return def;
		try {
			return Math.max(lo, Math.min(hi, o.get(k).getAsInt()));
		} catch (Exception e) {
			return def;
		}
	}
}
