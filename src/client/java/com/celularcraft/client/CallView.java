package com.celularcraft.client;

import com.google.gson.JsonObject;

/**
 * A vista da videochamada (1 = primeira pessoa: quadros do MUNDO de quem esta sendo mostrado; 2 = segunda: o personagem de costas;
 * 3 = terceira: o personagem de frente). E escolhida por QUEM ASSISTE e nao muda a camera de quem esta sendo mostrado.
 * Codigo puro (sem Minecraft), testado no harness.
 */
public final class CallView {
	private CallView() {}

	/** A vista efetiva: a 1a pessoa (quadros do mundo) so existe com o plugin no servidor; sem ele vale a 3a. */
	public static int effective(int pref, boolean serverFrames) {
		int v = Math.max(1, Math.min(3, pref));
		return v == 1 && !serverFrames ? 3 : v;
	}

	/** Proxima vista no botao da chamada (1 -> 2 -> 3 -> 1); sem plugin a 1a pessoa e pulada. */
	public static int next(int cur, boolean serverFrames) {
		int n = Math.max(1, Math.min(3, cur)) % 3 + 1;
		return n == 1 && !serverFrames ? 2 : n;
	}

	/** Como o OUTRO lado quer me ver (campo `pv` do estado; 3 se ausente). 1 = devo enviar quadros do meu mundo. */
	public static int theirs(JsonObject call) {
		return call != null && call.has("pv") && call.get("pv").isJsonPrimitive() ? Math.max(1, Math.min(3, call.get("pv").getAsInt())) : 3;
	}

	public static String name(int v) {
		return v == 1 ? "1a pessoa (mundo)" : v == 2 ? "2a pessoa (costas)" : "3a pessoa (frente)";
	}
}
