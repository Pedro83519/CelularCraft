package com.celularcraft.client;

/**
 * Animacao da tela do celular 3D: brilho (ligar/desligar/repouso), abertura de aplicativo e efeito animado. Codigo puro,
 * sem relogio proprio (recebe dt em segundos): o testador avanca o tempo. Diz quando a imagem precisa ser redesenhada,
 * para a GPU so receber textura nova quando algo realmente mudou.
 */
public final class ScreenAnim {
	/** Brilho da tela em repouso (celular na mao, interface fechada). */
	public static final float REST = 0.55f;
	public static final float ACTIVE = 1.0f;
	private static final float BRIGHT_SPEED = 3.0f;   // ~0,3 s
	private static final float OPEN_SPEED = 4.0f;     // ~0,25 s
	/** Taxa maxima de redesenho quando so ha efeito animado. */
	public static final long FX_INTERVAL_MS = 120;

	private float bright = 0f, target = 0f, open = 1f;
	private String key = "";
	private boolean dirty = true;
	private long lastFx = -1;

	public float brightness() {
		return bright;
	}

	public float openProgress() {
		return open;
	}

	/** 0..1 suavizado (rapido no inicio). */
	public static float ease(float t) {
		float i = 1f - Math.max(0f, Math.min(1f, t));
		return 1f - i * i * i;
	}

	public void setTarget(float t) {
		target = Math.max(0f, Math.min(1f, t));
	}

	/** Marca que o conteudo mudou (novos dados). */
	public void touch() {
		dirty = true;
	}

	/** Chama a cada quadro; devolve true se a textura precisa ser redesenhada. */
	public boolean tick(float dt, String pageKey, boolean hasFx, long nowMs) {
		boolean need = dirty;
		dirty = false;
		if (!pageKey.equals(key)) {
			if (!key.isEmpty()) open = 0f;
			key = pageKey;
			need = true;
		}
		if (open < 1f) {
			open = Math.min(1f, open + dt * OPEN_SPEED);
			need = true;
		}
		if (bright != target) {
			float step = dt * BRIGHT_SPEED;
			bright = bright < target ? Math.min(target, bright + step) : Math.max(target, bright - step);
			need = true;
		}
		if (hasFx && bright > 0.05f && (lastFx < 0 || nowMs - lastFx >= FX_INTERVAL_MS)) {
			lastFx = nowMs;
			need = true;
		}
		return need;
	}

	/** Quanto a tela esta visivel (0 = apagada). */
	public boolean visible() {
		return bright > 0.01f;
	}

	/** Pos-processa a imagem renderizada: transicao de abertura (fade + deslizamento sutil) e brilho. */
	public void apply(Pix img, int bgColor) {
		if (open < 1f) {
			float e = ease(open);
			Pix src = new Pix(img.w, img.h);
			System.arraycopy(img.px, 0, src.px, 0, img.px.length);
			int shift = Math.round((1f - e) * 10f);
			img.clear(bgColor);
			img.blit(src, 0, shift, 12);
			Pix bg = new Pix(img.w, img.h);
			bg.clear(bgColor);
			// o proprio cabecalho de status nao desliza: copia de volta as linhas da barra
			for (int y = 0; y < 12; y++) System.arraycopy(src.px, y * img.w, img.px, y * img.w, img.w);
			Pix faded = new Pix(img.w, img.h);
			System.arraycopy(img.px, 0, faded.px, 0, img.px.length);
			faded.mix(bg, (1f - e) * 0.6f);
			for (int y = 12; y < img.h; y++) System.arraycopy(faded.px, y * img.w, img.px, y * img.w, img.w);
		}
		img.dim(bright);
	}
}
