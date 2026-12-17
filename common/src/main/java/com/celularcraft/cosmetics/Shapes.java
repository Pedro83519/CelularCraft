package com.celularcraft.cosmetics;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Geometria dos cosmeticos (sem nenhuma dependencia do Minecraft, entao e testavel isoladamente).
 * Cada chamada gera os pontos de UM passo de animacao; o servidor chama a cada poucos ticks.
 *
 * Cada posicao (slot) tem varios DESENHOS ("shape"): o item escolhe um pelo nome, no catalogo ou em um pacote, sem
 * recompilar. Todo desenho de uma posicao gera exatamente {@link #cost(Slot)} pontos por passo (o custo e o que o
 * limite de desempenho conta). O primeiro nome de cada lista e o desenho padrao ("classic").
 */
public final class Shapes {
	private Shapes() {}

	public interface Sink {
		void at(double x, double y, double z);
	}

	/** Maximo de pontos que um unico cosmetico gera por passo. */
	public static final int MAX_POINTS = 12;

	public static final String DEFAULT = "classic";

	private static final Map<Slot, List<String>> SHAPES = new LinkedHashMap<>();

	static {
		SHAPES.put(Slot.TRAIL, List.of("classic", "spiral", "zigzag", "stars", "ribbon"));
		SHAPES.put(Slot.AURA, List.of("classic", "pillar", "pulse", "embers", "cocoon"));
		SHAPES.put(Slot.HALO, List.of("classic", "crown", "double", "star", "tilted"));
		SHAPES.put(Slot.WINGS, List.of("classic", "bat", "angel", "butterfly", "shard", "flame"));
		SHAPES.put(Slot.ORBIT, List.of("classic", "helix", "tilted", "comet", "figure8"));
		SHAPES.put(Slot.SPECIAL, List.of("helix", "nova", "rain", "portal", "vortex", "meteor"));
	}

	/** Desenhos validos de uma posicao (o primeiro e o padrao). */
	public static List<String> shapes(Slot slot) {
		return SHAPES.get(slot);
	}

	/** O nome e um desenho valido dessa posicao? ("" e tratado como o padrao pelo catalogo.) */
	public static boolean has(Slot slot, String shape) {
		return shape != null && SHAPES.get(slot).contains(shape);
	}

	public static String defaultShape(Slot slot) {
		return SHAPES.get(slot).get(0);
	}

	/** Quantos pontos cada posicao gera por passo (emit devolve sempre exatamente isso). */
	public static int cost(Slot slot) {
		return switch (slot) {
			case TRAIL -> 2;
			case AURA -> 3;
			case HALO -> 6;
			case WINGS -> 12;
			case ORBIT -> 3;
			case SPECIAL -> 6;
		};
	}

	/** Compatibilidade: desenho padrao da posicao. */
	public static int emit(Slot slot, double x, double y, double z, float yaw, double h, long tick, Random r, Sink out) {
		return emit(slot, defaultShape(slot), x, y, z, yaw, h, tick, r, out);
	}

	/**
	 * @param slot  posicao do cosmetico
	 * @param shape desenho (ver {@link #shapes}); desconhecido cai no padrao da posicao
	 * @param yaw   rotacao do jogador em graus (convencao do Minecraft: 0 = olhando para +Z)
	 * @param h     altura do jogador
	 * @return quantidade de pontos gerados (sempre {@link #cost})
	 */
	public static int emit(Slot slot, String shape, double x, double y, double z, float yaw, double h, long tick, Random r, Sink out) {
		if (!has(slot, shape)) shape = defaultShape(slot);
		double rad = Math.toRadians(yaw);
		double fx = -Math.sin(rad), fz = Math.cos(rad);     // frente
		double rx = -Math.cos(rad), rz = -Math.sin(rad);    // direita
		int[] n = {0};
		Sink o = (px, py, pz) -> {
			out.at(px, py, pz);
			n[0]++;
		};
		switch (slot) {
			case TRAIL -> trail(shape, x, y, z, fx, fz, rx, rz, h, tick, r, o);
			case AURA -> aura(shape, x, y, z, h, tick, r, o);
			case HALO -> halo(shape, x, y, z, fx, fz, rx, rz, h, tick, o);
			case WINGS -> wings(shape, x, y, z, fx, fz, rx, rz, h, tick, r, o);
			case ORBIT -> orbit(shape, x, y, z, fx, fz, rx, rz, h, tick, o);
			case SPECIAL -> special(shape, x, y, z, fx, fz, rx, rz, h, tick, r, o);
		}
		return n[0];
	}

	// ------------------------------------------------------------------ rastros (2 pontos)
	private static void trail(String shape, double x, double y, double z, double fx, double fz, double rx, double rz, double h, long tick, Random r, Sink o) {
		switch (shape) {
			case "spiral" -> {       // dois pontos girando em volta dos pes, em lados opostos
				for (int i = 0; i < 2; i++) {
					double a = tick * 0.6 + i * Math.PI;
					o.at(x + Math.cos(a) * 0.35, y + 0.1 + 0.12 * i, z + Math.sin(a) * 0.35);
				}
			}
			case "zigzag" -> {       // vai e volta atras do jogador
				double side = (tick / 2 % 2 == 0 ? 1 : -1) * 0.3;
				for (int i = 0; i < 2; i++) {
					double back = 0.3 + 0.35 * i;
					o.at(x - fx * back + rx * side * (i == 0 ? 1 : -1), y + 0.12, z - fz * back + rz * side * (i == 0 ? 1 : -1));
				}
			}
			case "stars" -> {        // faiscas que sobem dos pes
				for (int i = 0; i < 2; i++) o.at(x + (r.nextDouble() - 0.5) * 0.5, y + 0.1 + r.nextDouble() * 0.9, z + (r.nextDouble() - 0.5) * 0.5);
			}
			case "ribbon" -> {       // fita ondulada atras do jogador
				for (int i = 0; i < 2; i++) {
					double back = 0.35 + 0.4 * i;
					o.at(x - fx * back + rx * Math.sin(tick * 0.5 + i) * 0.25, y + 0.2 + 0.2 * Math.sin(tick * 0.3 + i * 2), z - fz * back + rz * Math.sin(tick * 0.5 + i) * 0.25);
				}
			}
			default -> {
				for (int i = 0; i < 2; i++) o.at(x + (r.nextDouble() - 0.5) * 0.4, y + 0.1 + r.nextDouble() * 0.2, z + (r.nextDouble() - 0.5) * 0.4);
			}
		}
	}

	// ------------------------------------------------------------------ auras (3 pontos)
	private static void aura(String shape, double x, double y, double z, double h, long tick, Random r, Sink o) {
		switch (shape) {
			case "pillar" -> {       // coluna de luz subindo
				for (int i = 0; i < 3; i++) {
					double t = ((tick * 0.08 + i / 3.0) % 1.0);
					double a = t * Math.PI * 4 + i * 2.1;
					o.at(x + Math.cos(a) * 0.35, y + t * h, z + Math.sin(a) * 0.35);
				}
			}
			case "pulse" -> {        // anel que se expande na altura da cintura
				double rr = 0.25 + ((tick % 24) / 24.0) * 0.9;
				for (int i = 0; i < 3; i++) {
					double a = i * Math.PI * 2 / 3 + tick * 0.05;
					o.at(x + Math.cos(a) * rr, y + h * 0.5, z + Math.sin(a) * rr);
				}
			}
			case "embers" -> {       // brasas flutuando para cima ao redor
				for (int i = 0; i < 3; i++) {
					double a = r.nextDouble() * Math.PI * 2, rr = 0.3 + r.nextDouble() * 0.5;
					o.at(x + Math.cos(a) * rr, y + 0.2 + r.nextDouble() * (h + 0.3), z + Math.sin(a) * rr);
				}
			}
			case "cocoon" -> {       // casulo: pontos em tres alturas fixas, girando devagar
				for (int i = 0; i < 3; i++) {
					double a = tick * 0.12 * (i % 2 == 0 ? 1 : -1) + i * 2.0;
					double hh = h * (0.2 + 0.3 * i);
					double rr = 0.5 - 0.18 * Math.abs(hh / h - 0.5) * 2;
					o.at(x + Math.cos(a) * (rr + 0.12), y + hh, z + Math.sin(a) * (rr + 0.12));
				}
			}
			default -> {
				for (int i = 0; i < 3; i++) {
					double a = r.nextDouble() * Math.PI * 2, rr = 0.45 + r.nextDouble() * 0.2;
					o.at(x + Math.cos(a) * rr, y + r.nextDouble() * h, z + Math.sin(a) * rr);
				}
			}
		}
	}

	// ------------------------------------------------------------------ halos (6 pontos)
	private static void halo(String shape, double x, double y, double z, double fx, double fz, double rx, double rz, double h, long tick, Sink o) {
		switch (shape) {
			case "crown" -> {        // coroa: pontas altas e baixas alternadas
				for (int i = 0; i < 6; i++) {
					double a = tick * 0.05 + i * Math.PI * 2 / 6;
					o.at(x + Math.cos(a) * 0.3, y + h + (i % 2 == 0 ? 0.42 : 0.18), z + Math.sin(a) * 0.3);
				}
			}
			case "double" -> {       // dois aneis girando em sentidos opostos
				for (int i = 0; i < 6; i++) {
					boolean inner = i < 3;
					double a = (inner ? 1 : -1) * tick * 0.15 + i * Math.PI * 2 / 3;
					double rr = inner ? 0.28 : 0.48;
					o.at(x + Math.cos(a) * rr, y + h + (inner ? 0.35 : 0.2), z + Math.sin(a) * rr);
				}
			}
			case "star" -> {         // estrela de seis pontas (raio alternado)
				for (int i = 0; i < 6; i++) {
					double a = tick * 0.04 + i * Math.PI * 2 / 6;
					double rr = i % 2 == 0 ? 0.5 : 0.22;
					o.at(x + Math.cos(a) * rr, y + h + 0.3, z + Math.sin(a) * rr);
				}
			}
			case "tilted" -> {       // anel inclinado, como um planeta atras da cabeca
				for (int i = 0; i < 6; i++) {
					double a = tick * 0.15 + i * Math.PI * 2 / 6;
					double lat = Math.cos(a) * 0.38, up = Math.sin(a) * 0.14;
					o.at(x + rx * lat - fx * 0.12 * Math.sin(a), y + h + 0.3 + up, z + rz * lat - fz * 0.12 * Math.sin(a));
				}
			}
			default -> {
				for (int i = 0; i < 6; i++) {
					double a = tick * 0.15 + i * Math.PI * 2 / 6;
					o.at(x + Math.cos(a) * 0.3, y + h + 0.25, z + Math.sin(a) * 0.3);
				}
			}
		}
	}

	// ------------------------------------------------------------------ asas (12 pontos)
	private static void wings(String shape, double x, double y, double z, double fx, double fz, double rx, double rz, double h, long tick, Random r, Sink o) {
		double flap = Math.sin(tick * 0.1) * 0.15;
		double phase = ((tick / 4) % 2) * 0.5;
		for (int side = -1; side <= 1; side += 2) {
			for (int k = 0; k < 6; k++) {
				double t = (k + phase) / 6.0;
				double lateral, back, up;
				switch (shape) {
					case "bat" -> {    // membrana com tres "dedos": pontos nas pontas e nas reentrancias
						double[] tip = {0.25, 0.55, 0.85, 1.15, 0.95, 0.65};
						double[] hgt = {0.55, 0.85, 1.0, 0.8, 0.35, 0.1};
						lateral = tip[k] + 0.0;
						back = 0.2 + 0.1 * k * 0.3 + flap * lateral;
						up = h * 0.55 + hgt[k] * 0.7 - 0.05 * k;
					}
					case "angel" -> {  // asas grandes e altas, em arco para cima
						lateral = 0.18 + 0.75 * t;
						back = 0.2 + 0.1 * t + flap * t * 1.4;
						up = h * 0.7 + 1.0 * Math.sin(Math.PI * 0.5 * t + 0.2) - 0.1 * t * t;
					}
					case "butterfly" -> {  // dois lobos: tres pontos no lobo de cima e tres no de baixo
						boolean upper = k < 3;
						double a = (upper ? k : k - 3) / 2.0 * Math.PI;
						double lobe = Math.sin(a) * (upper ? 0.55 : 0.4);
						lateral = 0.2 + 0.45 * (upper ? 1 : 0.8) * (1 - Math.cos(a)) / 1.0;
						back = 0.22 + flap * lateral;
						up = h * 0.62 + (upper ? 0.15 + lobe : -0.15 - lobe * 0.8);
					}
					case "shard" -> {  // cristais retos: raios em leque com comprimentos alternados
						double len = (k % 2 == 0 ? 1.15 : 0.7);
						double ang = Math.toRadians(20 + k * 14);
						lateral = 0.2 + Math.cos(ang) * len * 0.9;
						back = 0.25 + flap * 0.4;
						up = h * 0.6 + Math.sin(ang) * len * 0.9;
					}
					case "flame" -> {  // asas de fogo: ponta tremulando
						lateral = 0.2 + 0.8 * t;
						back = 0.25 + 0.2 * t;
						up = h * 0.6 + 0.7 * Math.sin(Math.PI * t) + (r.nextDouble() - 0.5) * 0.18 * t;
					}
					default -> {
						lateral = 0.2 + 0.9 * t;
						back = 0.25 + 0.25 * t + flap * t;
						up = h * 0.62 + 0.6 * Math.sin(Math.PI * t) - 0.1 * t;
					}
				}
				o.at(x - fx * back + rx * side * lateral, y + up, z - fz * back + rz * side * lateral);
			}
		}
	}

	// ------------------------------------------------------------------ orbitas (3 pontos)
	private static void orbit(String shape, double x, double y, double z, double fx, double fz, double rx, double rz, double h, long tick, Sink o) {
		double cy = y + h * 0.55;
		switch (shape) {
			case "helix" -> {        // sobem e descem girando
				for (int i = 0; i < 3; i++) {
					double a = tick * 0.2 + i * Math.PI * 2 / 3;
					o.at(x + Math.cos(a) * 0.75, cy + 0.55 * Math.sin(tick * 0.12 + i * 2.1), z + Math.sin(a) * 0.75);
				}
			}
			case "tilted" -> {       // anel inclinado a 45 graus
				for (int i = 0; i < 3; i++) {
					double a = tick * 0.2 + i * Math.PI * 2 / 3;
					double c = Math.cos(a) * 0.85, s = Math.sin(a) * 0.85;
					o.at(x + rx * c + fx * s * 0.7, cy + s * 0.7, z + rz * c + fz * s * 0.7);
				}
			}
			case "comet" -> {        // um corpo com cauda de dois pontos
				for (int i = 0; i < 3; i++) {
					double a = tick * 0.25 - i * 0.32;
					o.at(x + Math.cos(a) * 0.9, cy + 0.15 * Math.sin(a * 2) - 0.05 * i, z + Math.sin(a) * 0.9);
				}
			}
			case "figure8" -> {      // lemniscata (oito deitado)
				for (int i = 0; i < 3; i++) {
					double a = tick * 0.18 + i * Math.PI * 2 / 3;
					double d = 1 + Math.sin(a) * Math.sin(a);
					o.at(x + rx * (0.95 * Math.cos(a) / d) + fx * (0.95 * Math.sin(a) * Math.cos(a) / d), cy, z + rz * (0.95 * Math.cos(a) / d) + fz * (0.95 * Math.sin(a) * Math.cos(a) / d));
				}
			}
			default -> {
				for (int i = 0; i < 3; i++) {
					double a = tick * 0.2 + i * Math.PI * 2 / 3;
					o.at(x + Math.cos(a) * 0.8, cy + 0.2 * Math.sin(a * 2), z + Math.sin(a) * 0.8);
				}
			}
		}
	}

	// ------------------------------------------------------------------ efeitos especiais (6 pontos)
	private static void special(String shape, double x, double y, double z, double fx, double fz, double rx, double rz, double h, long tick, Random r, Sink o) {
		switch (shape) {
			case "nova" -> {         // explosao de anel em loop
				double rr = 0.3 + ((tick % 30) / 30.0) * 1.3;
				for (int i = 0; i < 6; i++) {
					double a = i * Math.PI * 2 / 6 + tick * 0.02;
					o.at(x + Math.cos(a) * rr, y + 0.15 + h * 0.1, z + Math.sin(a) * rr);
				}
			}
			case "rain" -> {         // chuva caindo de uma nuvem sobre a cabeca
				for (int i = 0; i < 6; i++) {
					double a = r.nextDouble() * Math.PI * 2, rr = Math.sqrt(r.nextDouble()) * 0.6;
					o.at(x + Math.cos(a) * rr, y + h + 1.0 - r.nextDouble() * 1.0, z + Math.sin(a) * rr);
				}
			}
			case "portal" -> {       // anel vertical a frente, girando
				for (int i = 0; i < 6; i++) {
					double a = tick * 0.12 + i * Math.PI * 2 / 6;
					double lat = Math.cos(a) * 0.45, up = Math.sin(a) * 0.7;
					o.at(x + fx * 0.9 + rx * lat, y + h * 0.55 + up, z + fz * 0.9 + rz * lat);
				}
			}
			case "vortex" -> {       // funil descendo ao redor do jogador
				for (int i = 0; i < 6; i++) {
					double t = ((tick * 0.05 + i / 6.0) % 1.0);
					double a = t * Math.PI * 6 + i;
					double rr = 0.2 + 0.7 * t;
					o.at(x + Math.cos(a) * rr, y + h + 0.5 - t * (h + 0.4), z + Math.sin(a) * rr);
				}
			}
			case "meteor" -> {       // rastro diagonal de um meteoro passando sobre o jogador
				double t = (tick % 40) / 40.0;
				double hx = -1.6 + 3.2 * t;
				for (int i = 0; i < 6; i++) {
					double tail = i * 0.18;
					o.at(x + rx * (hx - tail), y + h + 1.6 - 1.4 * t + tail * 0.55 + (i == 0 ? 0 : (r.nextDouble() - 0.5) * 0.08), z + rz * (hx - tail) - fz * 0.3);
				}
			}
			default -> {             // helice dupla subindo
				for (int i = 0; i < 6; i++) {
					int strand = i % 2;
					double t = ((tick * 0.06 + (i / 2) / 3.0) % 1.0);
					double a = t * Math.PI * 4 + strand * Math.PI;
					o.at(x + Math.cos(a) * 0.5, y + t * (h + 0.3), z + Math.sin(a) * 0.5);
				}
			}
		}
	}
}
