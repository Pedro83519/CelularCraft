package com.celularcraft.client;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Quem esta com o celular na mao (informado pelo servidor aos clientes com o mod) e o progresso da animacao de
 * sacar/guardar de cada um. O proprio jogador usa {@link PhoneHud#out}.
 */
public final class HeldPhones {
	private HeldPhones() {}

	private static final int MAX_HOLDERS = 512;
	private static final Set<String> HOLDERS = new HashSet<>();
	private static final Map<String, Float> PROG = new HashMap<>();
	private static float self = 0f;
	private static final float SPEED = 4.5f;   // ~0,22 s

	public static void set(String id, boolean on) {
		if (id == null || id.isEmpty()) return;
		if (on) {
			if (HOLDERS.size() < MAX_HOLDERS) HOLDERS.add(id);
		} else {
			HOLDERS.remove(id);
		}
	}

	public static boolean holds(String id) {
		return HOLDERS.contains(id);
	}

	/** Avanca as animacoes; dt em segundos. */
	public static void update(float dt) {
		float step = dt * SPEED;
		for (String id : HOLDERS) PROG.merge(id, step, (a, b) -> Math.min(1f, a + b));
		PROG.entrySet().removeIf(e -> {
			if (HOLDERS.contains(e.getKey())) return false;
			float v = e.getValue() - step;
			if (v <= 0f) return true;
			e.setValue(v);
			return false;
		});
		self = PhoneHud.out ? Math.min(1f, self + step) : Math.max(0f, self - step);
	}

	public static float progress(String id) {
		Float p = PROG.get(id);
		return p == null ? 0f : p;
	}

	public static float selfProgress() {
		return self;
	}

	/** Suaviza 0..1 (comeca rapido, termina devagar). */
	public static float ease(float p) {
		float inv = 1f - Math.max(0f, Math.min(1f, p));
		return 1f - inv * inv * inv;
	}

	public static void reset() {
		HOLDERS.clear();
		PROG.clear();
		self = 0f;
	}
}
