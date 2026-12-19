package com.celularcraft.client;

import com.celularcraft.looks.PhoneLooks;
import com.celularcraft.looks.PhoneLooks.Cat;
import com.celularcraft.looks.PhoneLooks.Look;
import net.fabricmc.loader.api.FabricLoader;

import java.time.LocalDate;
import java.util.List;

/** Acesso unico aos looks escolhidos deste jogador (config/celularcraft/looks.json) e aviso de itens desbloqueados. */
public final class Looks {
	private Looks() {}

	private static LookState state;
	/** Aumenta a cada mudanca (escolha ou desbloqueio): a tela 3D e os caches redesenham quando muda. */
	public static volatile int version = 0;

	public static LookState state() {
		if (state == null) {
			state = new LookState(FabricLoader.getInstance().getConfigDir().resolve("celularcraft").resolve("looks.json"));
			state.load();
		}
		return state;
	}

	public static void record(LookState.Stat s) {
		announce(state().record(s));
	}

	public static void touchDay() {
		announce(state().touchDay(LocalDate.now()));
	}

	private static void announce(List<Look> fresh) {
		if (fresh.isEmpty()) return;
		version++;
		Look f = fresh.get(0);
		Toasts.push("Desbloqueado: " + f.name(), fresh.size() > 1 ? "e mais " + (fresh.size() - 1) + " (veja em Looks)" : "Veja em Looks");
	}

	public static boolean select(Cat c, String id) {
		boolean ok = state().select(c, id);
		if (ok) version++;
		return ok;
	}

	public static Look selected(Cat c) {
		return state().selected(c);
	}

	public static Look currentCase() {
		return state().effectiveCase();
	}

	/** Id da capa para anunciar aos outros jogadores (vazio = padrao). */
	public static String caseIdForNetwork() {
		return state().selectedId(Cat.CASE);
	}

	/** Tema efetivo: o look de tema, se houver, ou o tema do servidor/local. */
	public static Theme theme() {
		Look l = selected(Cat.THEME);
		return l != null ? Theme.fromLook(l) : ClientState.theme();
	}

	public static String iconShape() {
		Look l = selected(Cat.ICONS);
		return l == null ? "round" : l.motif();
	}

	public static void reset() {
		state = null;
		version++;
	}

	static boolean has(String id) {
		return PhoneLooks.get(id) != null;
	}
}
