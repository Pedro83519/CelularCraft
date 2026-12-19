package com.celularcraft.client;

/**
 * Tela de pixels em CPU (ARGB) para a tela do celular 3D. Codigo puro (sem classes do Minecraft): e testado no harness
 * e o resultado so e enviado a uma textura dinamica em {@link ScreenTexture}. Fonte de pixels 6x9 gerada por tools/gen_font.py.
 */
public final class Pix {
	public final int w, h;
	public final int[] px;

	public Pix(int w, int h) {
		this.w = w;
		this.h = h;
		this.px = new int[w * h];
	}

	// ------------------------------------------------------------------ cores
	public static int argb(int a, int r, int g, int b) {
		return (a & 255) << 24 | (r & 255) << 16 | (g & 255) << 8 | (b & 255);
	}

	public static int alpha(int c) {
		return c >>> 24;
	}

	/** Mistura src (com o alfa dele) sobre dst opaco/qualquer. */
	public static int over(int dst, int src) {
		int a = src >>> 24;
		if (a == 255) return src;
		if (a == 0) return dst;
		int ia = 255 - a;
		int r = (((src >> 16) & 255) * a + ((dst >> 16) & 255) * ia) / 255;
		int g = (((src >> 8) & 255) * a + ((dst >> 8) & 255) * ia) / 255;
		int b = ((src & 255) * a + (dst & 255) * ia) / 255;
		int da = dst >>> 24;
		return Math.max(a, da) << 24 | r << 16 | g << 8 | b;
	}

	public static int lerp(int c1, int c2, float t) {
		t = Math.max(0f, Math.min(1f, t));
		int a = (int) (((c1 >>> 24)) + ((c2 >>> 24) - (c1 >>> 24)) * t);
		int r = (int) (((c1 >> 16) & 255) + (((c2 >> 16) & 255) - ((c1 >> 16) & 255)) * t);
		int g = (int) (((c1 >> 8) & 255) + (((c2 >> 8) & 255) - ((c1 >> 8) & 255)) * t);
		int b = (int) ((c1 & 255) + ((c2 & 255) - (c1 & 255)) * t);
		return argb(a, r, g, b);
	}

	/** Multiplica o brilho (0..1) mantendo o alfa. */
	public static int scale(int c, float k) {
		k = Math.max(0f, Math.min(1f, k));
		return (c & 0xFF000000) | ((int) (((c >> 16) & 255) * k) << 16) | ((int) (((c >> 8) & 255) * k) << 8) | (int) ((c & 255) * k);
	}

	public static int withAlpha(int c, int a) {
		return (a & 255) << 24 | (c & 0xFFFFFF);
	}

	// ------------------------------------------------------------------ primitivas
	public void clear(int c) {
		java.util.Arrays.fill(px, c);
	}

	public void set(int x, int y, int c) {
		if (x < 0 || y < 0 || x >= w || y >= h) return;
		int i = y * w + x;
		px[i] = over(px[i], c);
	}

	public int get(int x, int y) {
		return x < 0 || y < 0 || x >= w || y >= h ? 0 : px[y * w + x];
	}

	public void rect(int x, int y, int rw, int rh, int c) {
		int x0 = Math.max(0, x), y0 = Math.max(0, y), x1 = Math.min(w, x + rw), y1 = Math.min(h, y + rh);
		boolean opaque = (c >>> 24) == 255;
		for (int yy = y0; yy < y1; yy++) {
			int row = yy * w;
			for (int xx = x0; xx < x1; xx++) px[row + xx] = opaque ? c : over(px[row + xx], c);
		}
	}

	/** Retangulo com cantos arredondados (raio r, em pixels). */
	public void rrect(int x, int y, int rw, int rh, int r, int c) {
		r = Math.max(0, Math.min(r, Math.min(rw, rh) / 2));
		for (int yy = 0; yy < rh; yy++) {
			int inset = 0;
			if (yy < r) inset = r - (int) Math.round(Math.sqrt(Math.max(0, r * r - (r - yy - 0.5) * (r - yy - 0.5))));
			else if (yy >= rh - r) {
				double d = yy - (rh - r) + 0.5;
				inset = r - (int) Math.round(Math.sqrt(Math.max(0, r * r - d * d)));
			}
			rect(x + inset, y + yy, rw - 2 * inset, 1, c);
		}
	}

	public void circle(int cx, int cy, int r, int c) {
		for (int yy = -r; yy <= r; yy++) {
			int dx = (int) Math.round(Math.sqrt(Math.max(0, r * r + 0.25 - yy * yy)));
			rect(cx - dx, cy + yy, dx * 2 + (dx == 0 ? 1 : 0), 1, c);
		}
	}

	/** Degrade vertical. */
	public void gradient(int x, int y, int rw, int rh, int top, int bottom) {
		for (int yy = 0; yy < rh; yy++) rect(x, y + yy, rw, 1, lerp(top, bottom, rh <= 1 ? 0f : yy / (float) (rh - 1)));
	}

	public void hline(int x, int y, int len, int c) {
		rect(x, y, len, 1, c);
	}

	/** Losango (rombo) de raio r. */
	public void diamond(int cx, int cy, int r, int c) {
		for (int yy = -r; yy <= r; yy++) {
			int dx = r - Math.abs(yy);
			rect(cx - dx, cy + yy, dx * 2 + 1, 1, c);
		}
	}

	/** Estrela de 4 pontas simples (cruz fina com centro). */
	public void sparkle(int cx, int cy, int r, int c) {
		rect(cx - r, cy, r * 2 + 1, 1, c);
		rect(cx, cy - r, 1, r * 2 + 1, c);
		if (r >= 2) rect(cx - 1, cy - 1, 3, 3, c);
	}

	// ------------------------------------------------------------------ texto
	public static int textWidth(String s) {
		return s == null ? 0 : s.length() * PixFont.ADV;
	}

	/** Desenha texto; devolve o x final. Caracteres fora da fonte viram '?'. */
	public int text(String s, int x, int y, int c) {
		if (s == null) return x;
		for (int i = 0; i < s.length(); i++) {
			PixFont.draw(this, s.charAt(i), x, y, c);
			x += PixFont.ADV;
		}
		return x;
	}

	/** Texto cortado para caber em maxW pixels (sem reticencias que ocupam espaco: troca o ultimo caractere por '.'). */
	public static String clip(String s, int maxW) {
		if (s == null) return "";
		int max = Math.max(0, maxW / PixFont.ADV);
		if (s.length() <= max) return s;
		if (max <= 1) return max == 1 ? "." : "";
		return s.substring(0, max - 1) + ".";
	}

	public int textC(String s, int cx, int y, int c) {
		return text(s, cx - textWidth(s) / 2, y, c);
	}

	// ------------------------------------------------------------------ pos-processamento
	/** Escurece a imagem inteira (0 = preto, 1 = igual). */
	public void dim(float k) {
		if (k >= 0.999f) return;
		for (int i = 0; i < px.length; i++) px[i] = scale(px[i], k);
	}

	/** Brilho de vidro: faixa diagonal suave (reflexo discreto). */
	public void gloss(int strength) {
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int d = (x * 3 + y) - (w * 3 / 2);     // faixa diagonal perto do canto superior esquerdo
				if (d < -40 || d > 40) continue;
				int a = (int) (strength * (1.0 - Math.abs(d) / 40.0));
				if (a > 0) px[y * w + x] = over(px[y * w + x], argb(a, 255, 255, 255));
			}
		}
	}

	/** Mistura esta imagem com `other` (mesmo tamanho): t = 0 fica esta, 1 vira other. */
	public void mix(Pix other, float t) {
		if (other.w != w || other.h != h) return;
		for (int i = 0; i < px.length; i++) px[i] = lerp(px[i], other.px[i], t);
	}

	/** Copia `src` para esta imagem deslocada (dx, dy), sem mistura de alfa dentro da area (usado nas transicoes). */
	public void blit(Pix src, int dx, int dy, int clipY0) {
		for (int y = 0; y < src.h; y++) {
			int ty = y + dy;
			if (ty < clipY0 || ty >= h) continue;
			for (int x = 0; x < src.w; x++) {
				int tx = x + dx;
				if (tx < 0 || tx >= w) continue;
				px[ty * w + tx] = src.px[y * src.w + x];
			}
		}
	}
}
