package com.celularcraft.client;

/**
 * Regras (codigo puro, testado) de como o celular convive com o item da off hand: enquanto o celular esta a mostra o item
 * da off hand NAO e desenhado (continua no slot, so nao aparece) e o celular ocupa o lugar dele. Isso depende de dois ganchos
 * (mixins) tolerantes a falha; se um deles nao for aplicado nesta versao do jogo, o celular volta a evitar a mao ocupada
 * (primeira pessoa: aparece ao lado, sem braco; terceira: flutua a frente do corpo) em vez de se sobrepor ao item.
 */
public final class OffhandRule {
	private OffhandRule() {}

	/** Primeira pessoa: o celular usa o braco esquerdo (lugar da off hand)? */
	public static boolean firstPersonArm(boolean offhandEmpty, boolean firstHooked, boolean usingOffhandItem) {
		if (usingOffhandItem) return offhandEmpty;   // comendo/bloqueando com a off hand: o item fica visivel, o celular sai da frente
		return offhandEmpty || firstHooked;
	}

	/** O item da off hand deve ser escondido agora (primeira pessoa, proprio jogador)? */
	public static boolean hideFirstPerson(boolean hand3dActive, float selfProgress, boolean usingOffhandItem) {
		return hand3dActive && selfProgress > 0.01f && !usingOffhandItem;
	}

	/** Terceira pessoa: o jogador pode "usar" o celular na off hand mesmo com item nela (o item e escondido pelo gancho)? */
	public static boolean thirdPersonItemOk(boolean offhandEmpty, boolean thirdHooked) {
		return offhandEmpty || thirdHooked;
	}

	/** Terceira pessoa: esconder o item que esta na mao esquerda (o celular esta nela)? `armBlend` = quanto o braco esta na pose de uso. */
	public static boolean hideThirdPerson(boolean leftArm, float armBlend, boolean forcedInGui) {
		return leftArm && (armBlend > 0.001f || forcedInGui);
	}
}
