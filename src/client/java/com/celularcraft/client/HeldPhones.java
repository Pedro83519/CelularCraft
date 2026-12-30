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

	private static final Map<String, String> LOOKS = new HashMap<>();

	public static void set(String id, boolean on) {
		set(id, on, "");
	}

	/** `look` = id da capa anunciada pelo outro jogador (vazia = padrao); so ids do catalogo sao aceitos. */
	public static void set(String id, boolean on, String look) {
		if (id == null || id.isEmpty()) return;
		if (on) {
			if (HOLDERS.size() < MAX_HOLDERS || HOLDERS.contains(id)) {
				HOLDERS.add(id);
				if (look != null && com.celularcraft.looks.PhoneLooks.validCase(look)) LOOKS.put(id, look);
				else LOOKS.remove(id);
			}
		} else {
			HOLDERS.remove(id);
			LOOKS.remove(id);
		}
	}

	/** Capa de quem esta com o celular (a propria, ou a anunciada pelo outro jogador). */
	public static com.celularcraft.looks.PhoneLooks.Look lookOf(String id, boolean self) {
		if (self) return Looks.currentCase();
		return com.celularcraft.looks.PhoneLooks.caseOrDefault(LOOKS.get(id));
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

	/**
	 * Quanto o braco esquerdo deve estar na pose de uso (0..1, suavizado) para este jogador. 0 quando o celular nao esta na
	 * mao, quando o 3D esta desligado ou quando o jogador nao pode "usar" o celular na off hand (usando item, nadando, planando,
	 * dormindo, montado). Nesses casos o celular aparece flutuando a frente do corpo (modo antigo). Item na off hand NAO impede:
	 * o item e escondido (so o desenho) enquanto o celular esta a mostra; se o gancho que esconde nao esta ativo, vale a regra antiga.
	 */
	public static float armBlend(net.minecraft.client.player.AbstractClientPlayer p) {
		if (!offHandEligible(p)) return 0f;
		net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
		float prog = p == mc.player ? self : progress(p.getUUID().toString());
		return ease(prog);
	}

	public static boolean offHandEligible(net.minecraft.client.player.AbstractClientPlayer p) {
		if (!PhoneHud.hand3dActive()) return false;
		return !(p.isSpectator() || p.isInvisible() || p.isSleeping() || p.isFallFlying() || p.isSwimming() || p.isPassenger()
			|| p.isUsingItem() || !OffhandRule.thirdPersonItemOk(p.getOffhandItem().isEmpty(), OffhandHide.thirdHooked()));
	}

	public static void reset() {
		LOOKS.clear();
		HOLDERS.clear();
		PROG.clear();
		self = 0f;
	}
}
