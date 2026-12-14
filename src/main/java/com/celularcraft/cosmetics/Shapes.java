package com.celularcraft.cosmetics;

import java.util.Random;

/**
 * Geometria dos cosmeticos (sem nenhuma dependencia do Minecraft, entao e testavel isoladamente).
 * Cada chamada gera os pontos de UM passo de animacao; o servidor chama a cada poucos ticks.
 */
public final class Shapes {
	private Shapes() {}

	public interface Sink {
		void at(double x, double y, double z);
	}

	/** Maximo de pontos que um unico cosmetico gera por passo. */
	public static final int MAX_POINTS = 12;

	/** Quantos pontos cada posicao gera por passo (emit devolve sempre exatamente isso). */
	public static int cost(Slot slot) {
		return switch (slot) {
			case TRAIL -> 2;
			case AURA -> 3;
			case HALO -> 6;
			case WINGS -> 12;
			case ORBIT -> 3;
		};
	}

	/**
	 * @param slot  rastro, aura, halo, asas ou orbita
	 * @param yaw   rotacao do jogador em graus (convencao do Minecraft: 0 = olhando para +Z)
	 * @param h     altura do jogador
	 * @return quantidade de pontos gerados
	 */
	public static int emit(Slot slot, double x, double y, double z, float yaw, double h, long tick, Random r, Sink out) {
		double rad = Math.toRadians(yaw);
		double fx = -Math.sin(rad), fz = Math.cos(rad);     // frente
		double rx = -Math.cos(rad), rz = -Math.sin(rad);    // direita
		int n = 0;
		switch (slot) {
			case TRAIL -> {
				for (int i = 0; i < 2; i++) {
					out.at(x + (r.nextDouble() - 0.5) * 0.4, y + 0.1 + r.nextDouble() * 0.2, z + (r.nextDouble() - 0.5) * 0.4);
					n++;
				}
			}
			case AURA -> {
				for (int i = 0; i < 3; i++) {
					double a = r.nextDouble() * Math.PI * 2, rr = 0.45 + r.nextDouble() * 0.2;
					out.at(x + Math.cos(a) * rr, y + r.nextDouble() * h, z + Math.sin(a) * rr);
					n++;
				}
			}
			case HALO -> {
				for (int i = 0; i < 6; i++) {
					double a = tick * 0.15 + i * Math.PI * 2 / 6;
					out.at(x + Math.cos(a) * 0.3, y + h + 0.25, z + Math.sin(a) * 0.3);
					n++;
				}
			}
			case WINGS -> {
				double flap = Math.sin(tick * 0.1) * 0.15;
				double phase = ((tick / 4) % 2) * 0.5;
				for (int side = -1; side <= 1; side += 2) {
					for (int k = 0; k < 6; k++) {
						double t = (k + phase) / 6.0;
						double lateral = 0.2 + 0.9 * t;
						double back = 0.25 + 0.25 * t + flap * t;
						double up = h * 0.62 + 0.6 * Math.sin(Math.PI * t) - 0.1 * t;
						out.at(x - fx * back + rx * side * lateral, y + up, z - fz * back + rz * side * lateral);
						n++;
					}
				}
			}
			case ORBIT -> {
				for (int i = 0; i < 3; i++) {
					double a = tick * 0.2 + i * Math.PI * 2 / 3;
					out.at(x + Math.cos(a) * 0.8, y + h * 0.55 + 0.2 * Math.sin(a * 2), z + Math.sin(a) * 0.8);
					n++;
				}
			}
		}
		return n;
	}
}
