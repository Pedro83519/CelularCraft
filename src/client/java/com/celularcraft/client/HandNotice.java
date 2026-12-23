package com.celularcraft.client;

/**
 * Aviso de mensagem nova mostrado NA TELA do celular da mao (3D): remetente + previa do texto por alguns segundos.
 * Codigo puro (sem Minecraft), testado no harness.
 */
public final class HandNotice {
	private HandNotice() {}

	public static final long LIFE_MS = 5000;

	private static String title = "", body = "";
	private static long at = 0;
	private static int version = 0;

	public static synchronized void set(String t, String b, long nowMs) {
		title = t == null ? "" : t;
		body = b == null ? "" : b;
		at = nowMs;
		version++;
	}

	public static synchronized boolean active(long nowMs) {
		return !title.isEmpty() && nowMs - at < LIFE_MS;
	}

	public static synchronized String title(long nowMs) {
		return active(nowMs) ? title : "";
	}

	public static synchronized String body(long nowMs) {
		return active(nowMs) ? body : "";
	}

	/** Muda quando um aviso chega OU expira: usado para redesenhar a tela 3D so quando preciso. */
	public static synchronized int stamp(long nowMs) {
		return version * 2 + (active(nowMs) ? 1 : 0);
	}

	public static synchronized void clear() {
		title = "";
		body = "";
		version++;
	}
}
