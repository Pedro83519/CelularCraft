package com.celularcraft.client;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Sessao viva do celular: onde o jogador parou neste servidor. A tela interativa grava aqui toda vez que muda de pagina e ao
 * fechar; a tela do modelo 3D le daqui para mostrar o ultimo aplicativo mesmo com a interface fechada. Persistido em disco
 * (config/celularcraft/session.json), entao vale tambem depois de sair e entrar no mundo.
 */
public final class LiveSession {
	private LiveSession() {}

	private static PhoneSession store;
	private static String key = "";
	private static PhoneSession.Entry cur = new PhoneSession.Entry();
	private static boolean dirty = false;
	/** Muda a cada atualizacao (a tela 3D redesenha quando muda). */
	public static volatile int version = 0;

	private static PhoneSession store() {
		if (store == null) {
			store = new PhoneSession(FabricLoader.getInstance().getConfigDir().resolve("celularcraft").resolve("session.json"));
			store.load();
		}
		return store;
	}

	/** Ao entrar no mundo/servidor: carrega onde o celular tinha parado. */
	public static void onJoin() {
		key = Gallery.serverKey();
		cur = store().get(key);
		dirty = false;
		version++;
	}

	public static void onDisconnect() {
		flush();
		key = "";
		cur = new PhoneSession.Entry();
		version++;
	}

	public static PhoneSession.Entry current() {
		return cur;
	}

	public static void update(PhoneSession.Entry e) {
		if (e.sameAs(cur)) return;
		cur = e.copy();
		dirty = true;
		version++;
		if (!key.isEmpty()) store().put(key, cur);
	}

	/** Grava em disco se houve mudanca (chamado ao fechar o celular e ao sair do mundo). */
	public static void flush() {
		if (!dirty || key.isEmpty()) return;
		dirty = false;
		store().put(key, cur);
		store().save();
	}
}
