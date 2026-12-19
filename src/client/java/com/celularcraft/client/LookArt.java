package com.celularcraft.client;

import com.celularcraft.looks.PhoneLooks.Cat;
import com.celularcraft.looks.PhoneLooks.Look;

import java.util.Random;

/**
 * Arte procedural (original) dos looks, desenhada em {@link Pix}: papeis de parede, adesivos, molduras, formas de icone e
 * efeitos de tela. Codigo puro e deterministico (mesma arte em todas as telas). Nada aqui copia logos, fotos, skins ou
 * artes de criadores: sao formas geometricas e paletas genericas (ceu estrelado, brasas, aco e cristal).
 */
public final class LookArt {
	private LookArt() {}

	// ------------------------------------------------------------------ cores
	private static int mix(int a, int b, float t) {
		return Pix.lerp(a | 0xFF000000, b | 0xFF000000, t);
	}

	// ------------------------------------------------------------------ poligonos (coordenadas -1..1)
	private static boolean inside(float[] poly, float x, float y) {
		boolean in = false;
		int n = poly.length / 2;
		for (int i = 0, j = n - 1; i < n; j = i++) {
			float xi = poly[i * 2], yi = poly[i * 2 + 1], xj = poly[j * 2], yj = poly[j * 2 + 1];
			if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) in = !in;
		}
		return in;
	}

	/** Preenche o poligono (coordenadas normalizadas -1..1) dentro do quadrado de lado 2r centrado em (cx, cy). */
	public static void polygon(Pix p, float[] poly, int cx, int cy, int r, int color) {
		for (int y = -r; y <= r; y++) {
			for (int x = -r; x <= r; x++) {
				if (inside(poly, (x + 0.5f) / r, (y + 0.5f) / r)) p.set(cx + x, cy + y, color);
			}
		}
	}

	private static final float[] STAR5 = star(5, 1f, 0.42f);
	private static final float[] STAR4 = star(4, 1f, 0.28f);

	private static float[] star(int points, float outer, float inner) {
		float[] a = new float[points * 4];
		for (int i = 0; i < points * 2; i++) {
			double ang = -Math.PI / 2 + i * Math.PI / points;
			float rad = i % 2 == 0 ? outer : inner;
			a[i * 2] = (float) (Math.cos(ang) * rad);
			a[i * 2 + 1] = (float) (Math.sin(ang) * rad);
		}
		return a;
	}

	// ------------------------------------------------------------------ adesivos
	/** Desenha o adesivo centrado em (cx, cy) com raio r (tamanho total 2r). */
	public static void sticker(Pix p, Look l, int cx, int cy, int r) {
		int c1 = l.c1() | 0xFF000000, c2 = l.c2() | 0xFF000000, c3 = l.c3() | 0xFF000000;
		String s = l.motif();
		switch (s) {
			case "heart" -> {
				for (int y = -r; y <= r; y++) {
					for (int x = -r; x <= r; x++) {
						float fx = (x + 0.5f) / r * 1.25f, fy = -(y + 0.5f) / r * 1.25f + 0.1f;
						double v = Math.pow(fx * fx + fy * fy - 1, 3) - fx * fx * fy * fy * fy;
						if (v <= 0) p.set(cx + x, cy + y, y < -r / 3 && x < 0 ? c2 : c1);
					}
				}
			}
			case "star" -> {
				polygon(p, STAR5, cx, cy + 1, r, mix(c2, 0xFF000000, .25f));
				polygon(p, STAR5, cx, cy, r, c1);
				polygon(p, STAR5, cx - r / 6, cy - r / 5, Math.max(2, r / 2), mix(c1, 0xFFFFFFFF, .45f));
			}
			case "smile" -> {
				p.circle(cx, cy, r, c1);
				p.circle(cx, cy, Math.max(1, r - 2), mix(c1, 0xFFFFFFFF, .18f));
				p.circle(cx, cy, Math.max(1, r - 3), c1);
				int ex = Math.max(2, r / 3), ey = cy - r / 4;
				p.rect(cx - ex - 1, ey - 1, 2, 3, c2);
				p.rect(cx + ex, ey - 1, 2, 3, c2);
				for (int x = -r / 2; x <= r / 2; x++) p.rect(cx + x, cy + r / 4 + (int) Math.round(Math.pow(x / (double) Math.max(1, r / 2), 2) * 1.5) - 1, 1, 2, c2);
			}
			case "moon" -> {
				p.circle(cx, cy, r, c3);
				p.circle(cx + r / 2 + 1, cy - r / 4, r - 1, c1);
				p.circle(cx - r / 3, cy + r / 4, Math.max(1, r / 6), mix(c3, 0xFF000000, .3f));
				p.sparkle(cx + r / 2, cy - r / 2, Math.max(1, r / 4), c3);
			}
			case "comet" -> {
				for (int i = 0; i < r * 2; i++) {
					float t = i / (r * 2f);
					int px = cx + r - 2 - i, py = cy - r + 2 + i;
					p.rect(px - 1, py, 2, 2, Pix.withAlpha(mix(c3, c2, t), (int) (255 * (1 - t))));
				}
				p.circle(cx + r / 2, cy - r / 2, Math.max(2, r / 2), c3);
				p.circle(cx + r / 2, cy - r / 2, Math.max(1, r / 4), 0xFFFFFFFF);
			}
			case "flame" -> {
				polygon(p, new float[]{0, -1, .55f, -.1f, .62f, .5f, .3f, .95f, -.3f, .95f, -.62f, .5f, -.5f, -.15f, -.2f, -.4f}, cx, cy, r, c2);
				polygon(p, new float[]{0, -.55f, .32f, .2f, .35f, .6f, .15f, .88f, -.15f, .88f, -.35f, .6f, -.28f, .1f}, cx, cy, r, c3);
				polygon(p, new float[]{0, 0, .15f, .45f, .08f, .85f, -.08f, .85f, -.15f, .45f}, cx, cy, r, 0xFFFFFFE0);
			}
			case "anvil" -> {
				polygon(p, new float[]{-.9f, -.5f, .9f, -.5f, .7f, -.1f, .25f, -.05f, .35f, .3f, .6f, .6f, .6f, .85f, -.6f, .85f, -.6f, .6f, -.35f, .3f, -.25f, -.05f, -.7f, -.1f}, cx, cy, r, mix(c1, c3, .15f));
				polygon(p, new float[]{-.9f, -.5f, .9f, -.5f, .8f, -.3f, -.8f, -.3f}, cx, cy, r, mix(c1, c2, .6f));
				p.sparkle(cx + r / 2, cy - r / 2, Math.max(1, r / 4), c3);
			}
			case "nugget" -> {
				polygon(p, new float[]{-.8f, .1f, -.5f, -.6f, .1f, -.8f, .75f, -.35f, .85f, .35f, .3f, .8f, -.4f, .7f}, cx, cy, r, mix(c3, 0xFF000000, .25f));
				polygon(p, new float[]{-.6f, .05f, -.4f, -.45f, .1f, -.6f, .5f, -.3f, .2f, 0, -.1f, .3f}, cx, cy, r, c3);
				polygon(p, new float[]{-.35f, -.3f, -.05f, -.45f, .05f, -.25f, -.2f, -.1f}, cx, cy, r, 0xFFFFF4C0);
			}
			case "crystal" -> {
				polygon(p, new float[]{0, -1, .6f, -.25f, .45f, .8f, 0, 1, -.45f, .8f, -.6f, -.25f}, cx, cy, r, mix(c2, 0xFF000000, .3f));
				polygon(p, new float[]{0, -1, .6f, -.25f, 0, 0}, cx, cy, r, mix(c2, 0xFFFFFFFF, .5f));
				polygon(p, new float[]{0, -1, -.6f, -.25f, 0, 0}, cx, cy, r, c2);
				polygon(p, new float[]{0, 0, .6f, -.25f, .45f, .8f, 0, 1}, cx, cy, r, mix(c2, 0xFF000000, .15f));
			}
			case "blade" -> {
				polygon(p, new float[]{.95f, -.95f, .95f, -.55f, -.35f, .75f, -.6f, .6f, -.75f, .35f}, cx, cy, r, mix(c2, 0xFFFFFFFF, .35f));
				polygon(p, new float[]{.95f, -.95f, .95f, -.55f, .6f, -.2f, .4f, -.4f}, cx, cy, r, 0xFFFFFFFF);
				polygon(p, new float[]{-.9f, .45f, -.45f, .9f, -.6f, 1f, -1f, .6f}, cx, cy, r, c3);
			}
			case "sparkle" -> {
				polygon(p, STAR4, cx, cy, r, mix(c2, 0xFFFFFFFF, .55f));
				polygon(p, STAR4, cx, cy, Math.max(2, r * 2 / 3), 0xFFFFFFFF);
				p.sparkle(cx + r / 2, cy + r / 2, Math.max(1, r / 4), c3);
			}
			default -> {   // "star" generico para motivos desconhecidos
				polygon(p, STAR5, cx, cy, r, c1);
			}
		}
	}

	// ------------------------------------------------------------------ molduras de perfil
	/** Anel/moldura ao redor de um avatar de raio ravatar centrado em (cx, cy). */
	public static void frame(Pix p, Look l, int cx, int cy, int ravatar) {
		int c1 = l.c1() | 0xFF000000, c2 = l.c2() | 0xFF000000, c3 = l.c3() | 0xFF000000;
		int ro = ravatar + 3;
		ring(p, cx, cy, ro, ro - 2, c2);
		switch (l.motif()) {
			case "double" -> {
				ring(p, cx, cy, ro + 2, ro + 1, c1);
				ring(p, cx, cy, ro, ro - 1, c2);
			}
			case "stars" -> {
				ring(p, cx, cy, ro, ro - 1, c2);
				for (int i = 0; i < 6; i++) {
					double a = i * Math.PI / 3 + 0.3;
					p.sparkle(cx + (int) Math.round(Math.cos(a) * (ro + 1)), cy + (int) Math.round(Math.sin(a) * (ro + 1)), 2, c3);
				}
			}
			case "embers" -> {
				ring(p, cx, cy, ro, ro - 1, mix(c1, c2, .5f));
				for (int i = 0; i < 8; i++) {
					double a = i * Math.PI / 4 + 0.2;
					p.rect(cx + (int) Math.round(Math.cos(a) * (ro + 1)) - 1, cy + (int) Math.round(Math.sin(a) * (ro + 1)) - 1, 2, 2, i % 2 == 0 ? c3 : c2);
				}
			}
			case "crystals" -> {
				ring(p, cx, cy, ro, ro - 1, mix(c2, 0xFF000000, .3f));
				for (int i = 0; i < 8; i++) {
					double a = i * Math.PI / 4;
					p.diamond(cx + (int) Math.round(Math.cos(a) * (ro + 1)), cy + (int) Math.round(Math.sin(a) * (ro + 1)), 2, i % 2 == 0 ? c2 : c3);
				}
			}
			default -> ring(p, cx, cy, ro, ro - 1, c2);
		}
	}

	public static void ring(Pix p, int cx, int cy, int rOut, int rIn, int c) {
		for (int y = -rOut; y <= rOut; y++) {
			for (int x = -rOut; x <= rOut; x++) {
				double d = Math.sqrt(x * x + y * y);
				if (d <= rOut + 0.3 && d >= rIn - 0.3) p.set(cx + x, cy + y, c);
			}
		}
	}

	// ------------------------------------------------------------------ icones de aplicativo
	/** Forma do fundo do icone: "round" (padrao), "circle", "diamond", "glass". */
	public static void iconShape(Pix p, String shape, int x, int y, int s, int color) {
		switch (shape == null ? "round" : shape) {
			case "circle" -> p.circle(x + s / 2, y + s / 2, s / 2, color);
			case "diamond" -> {
				p.rrect(x + s / 6, y + s / 6, s * 2 / 3 + 1, s * 2 / 3 + 1, 1, color);
				p.diamond(x + s / 2, y + s / 2, s / 2, color);
			}
			case "glass" -> {
				p.rrect(x, y, s, s, Math.max(2, s / 4), Pix.withAlpha(color, 0xC8));
				p.rect(x + 2, y + 1, s - 4, 1, 0x66FFFFFF);
				p.rect(x + 1, y + 2, 1, s / 3, 0x33FFFFFF);
			}
			default -> p.rrect(x, y, s, s, Math.max(2, s / 4), color);
		}
	}

	/** Pictogramas simples dos aplicativos (branco), dentro de um quadrado de lado s. */
	public static void glyph(Pix p, String name, int x, int y, int s, int c) {
		int m = x + s / 2, n = y + s / 2, u = Math.max(1, s / 8);
		switch (name) {
			case "message" -> {
				p.rrect(x + u * 2, y + u * 2, s - u * 4, s - u * 5, 2, c);
				polygon(p, new float[]{-.6f, .3f, -.1f, .3f, -.6f, 1f}, m, n + u, s / 2, c);
			}
			case "user" -> {
				p.circle(m, y + s * 3 / 8, Math.max(2, s / 5), c);
				p.rrect(x + u * 2, y + s * 5 / 8, s - u * 4, s * 3 / 8 - u, Math.max(2, s / 5), c);
			}
			case "group" -> {
				p.circle(m - u * 2, y + s * 3 / 8, Math.max(2, s / 7), c);
				p.circle(m + u * 2, y + s * 3 / 8, Math.max(2, s / 7), Pix.withAlpha(c, 0xBB));
				p.rrect(x + u, y + s * 5 / 8, s - u * 2, s * 3 / 8 - u, 2, c);
			}
			case "phone" -> {
				p.rrect(x + s / 4, y + u, s / 2, s - u * 2, 2, c);
				p.rect(x + s / 4 + 1, y + u + 2, s / 2 - 2, s - u * 2 - 5, 0x55000000);
			}
			case "camera" -> {
				p.rrect(x + u, y + s / 4, s - u * 2, s * 5 / 8, 2, c);
				p.rect(x + s / 3, y + s / 4 - 2, s / 3, 2, c);
				p.circle(m, n + u, Math.max(2, s / 5), 0xFF2B2E38);
				p.circle(m, n + u, Math.max(1, s / 9), c);
			}
			case "image" -> {
				p.rrect(x + u, y + u * 2, s - u * 2, s - u * 4, 2, c);
				polygon(p, new float[]{-.8f, .6f, -.2f, -.1f, .2f, .35f, .45f, .05f, .8f, .6f}, m, n, s / 2 - 1, 0xFF8B5CF6);
				p.circle(x + s * 2 / 3, y + s / 3, Math.max(1, s / 10), 0xFFFFC857);
			}
			case "gear" -> {
				p.circle(m, n, Math.max(3, s * 3 / 8), c);
				for (int i = 0; i < 8; i++) {
					double a = i * Math.PI / 4;
					p.rect(m + (int) Math.round(Math.cos(a) * s * 0.42) - 1, n + (int) Math.round(Math.sin(a) * s * 0.42) - 1, 3, 3, c);
				}
				p.circle(m, n, Math.max(1, s / 6), 0xFF6B6B70);
			}
			case "palette" -> {
				p.circle(m, n, s / 2 - 1, c);
				p.circle(m - s / 5, n - s / 8, Math.max(1, s / 10), 0xFFFF2D55);
				p.circle(m + s / 8, n - s / 4, Math.max(1, s / 10), 0xFF34C759);
				p.circle(m + s / 4, n + s / 10, Math.max(1, s / 10), 0xFF0A84FF);
			}
			case "sparkle" -> polygon(p, STAR4, m, n, s / 2, c);
			case "idcard" -> {
				p.rrect(x + u, y + u * 2, s - u * 2, s - u * 4, 2, c);
				p.circle(x + s / 3, n - 1, Math.max(1, s / 8), 0x66000000);
				p.rect(x + s / 2, n - 2, s / 3, 1, 0x66000000);
				p.rect(x + s / 2, n + 1, s / 3, 1, 0x66000000);
			}
			case "share" -> {
				p.circle(x + u * 2, n, Math.max(1, s / 8), c);
				p.circle(x + s - u * 2, y + u * 2, Math.max(1, s / 8), c);
				p.circle(x + s - u * 2, y + s - u * 2, Math.max(1, s / 8), c);
				p.rect(x + u * 2, n, s / 2, 1, c);
			}
			default -> p.circle(m, n, s / 4, c);
		}
	}

	// ------------------------------------------------------------------ papeis de parede
	/** Desenha o papel de parede do look na area (x, y, w, h). */
	public static void wallpaper(Pix p, Look l, int x, int y, int w, int h) {
		int c1 = l.c1() | 0xFF000000, c2 = l.c2() | 0xFF000000, c3 = l.c3() | 0xFF000000;
		boolean rich = l.motif().endsWith("+");
		String m = rich ? l.motif().substring(0, l.motif().length() - 1) : l.motif();
		p.gradient(x, y, w, h, mix(c1, c2, rich ? .35f : .1f), mix(c1, 0xFF000000, .45f));
		Random rnd = new Random(l.id().hashCode());
		switch (m) {
			case "stars" -> {
				for (int i = 0; i < (rich ? 44 : 30); i++) {
					int sx = x + rnd.nextInt(w), sy = y + rnd.nextInt(h);
					if (rnd.nextInt(5) == 0) p.sparkle(sx, sy, 1 + rnd.nextInt(2), c3);
					else p.rect(sx, sy, 1, 1, mix(c3, 0xFFFFFFFF, rnd.nextFloat() * .5f));
				}
				if (!rich) {
					int mx = x + w * 3 / 4, my = y + h / 5;
					p.circle(mx, my, w / 9, c3);
					p.circle(mx + w / 16, my - w / 28, w / 10, mix(c1, c2, .15f));
				} else {
					for (int i = 0; i < 4; i++) {   // meteoros
						int mx = x + rnd.nextInt(w), my = y + rnd.nextInt(h / 2);
						for (int k = 0; k < 14; k++) p.rect(mx - k, my + k, 1, 1, Pix.withAlpha(c3, 255 - k * 17));
					}
				}
			}
			case "embers" -> {
				p.gradient(x, y + h * 2 / 3, w, h - h * 2 / 3, Pix.withAlpha(c2, 0), mix(c2, c3, .5f));
				for (int i = 0; i < (rich ? 50 : 34); i++) {
					int ex = x + rnd.nextInt(w), ey = y + h / 4 + rnd.nextInt(h * 3 / 4);
					float heat = (ey - y) / (float) h;
					p.rect(ex, ey, 1 + rnd.nextInt(2), 1, mix(c2, c3, heat * rnd.nextFloat()));
				}
				if (rich) {
					for (int i = 0; i < 3; i++) p.diamond(x + w / 4 + i * w / 4, y + h - 8, 5 - i, Pix.withAlpha(c3, 0x50));
				}
			}
			case "crystals" -> {
				for (int i = 0; i < (rich ? 9 : 6); i++) {
					int cx = x + 8 + rnd.nextInt(Math.max(1, w - 16)), cy = y + h / 3 + rnd.nextInt(Math.max(1, h * 2 / 3 - 6));
					int r = 6 + rnd.nextInt(10);
					polygon(p, new float[]{0, -1, .5f, 0, 0, 1, -.5f, 0}, cx, cy, r, Pix.withAlpha(mix(c2, c1, .5f), 0xC0));
					polygon(p, new float[]{0, -1, .5f, 0, 0, 0}, cx, cy, r, Pix.withAlpha(0xFFFFFFFF, 0x38));
				}
				if (rich) for (int k = 0; k < w; k++) p.rect(x + k, y + h - 6 - k * h / (w * 2), 1, 1, c3);
			}
			default -> { }
		}
	}

	// ------------------------------------------------------------------ efeitos animados da tela
	/** Efeito discreto sobre o papel de parede (t em ms). Poucos pixels: barato de desenhar. */
	public static void effect(Pix p, Look l, int x, int y, int w, int h, long t) {
		if (l == null || l.cat() != Cat.EFFECT) return;
		int c2 = l.c2() | 0xFF000000, c3 = l.c3() | 0xFF000000;
		String m = l.motif();
		if (m.startsWith("stars")) {
			for (int i = 0; i < 7; i++) {
				double ph = (t / 1400.0 + i * 0.37) % 1.0;
				int a = (int) (Math.sin(ph * Math.PI) * 255);
				int sx = x + (int) ((i * 37L + 11) % Math.max(1, w)), sy = y + (int) ((i * 53L + 7) % Math.max(1, h / 2));
				p.sparkle(sx, sy, 1 + (i % 2), Pix.withAlpha(c3, a));
			}
			double q = (t / 3200.0) % 1.0;                        // estrela cadente
			int sx = x + (int) (w * (1 - q)), sy = y + (int) (h * q / 2);
			for (int k = 0; k < 10; k++) p.rect(sx + k, sy - k, 1, 1, Pix.withAlpha(0xFFFFFFFF, 220 - k * 22));
		} else if (m.startsWith("embers")) {
			for (int i = 0; i < 12; i++) {
				double q = ((t / (3000.0 + i * 90) + i * 0.173) % 1.0);
				int ex = x + (int) ((i * 29L + 5) % Math.max(1, w)) + (int) (Math.sin(q * 6 + i) * 3), ey = y + h - (int) (q * h * 0.8);
				p.rect(ex, ey, 1, 1, Pix.withAlpha(i % 2 == 0 ? c3 : c2, (int) (255 * (1 - q))));
			}
		} else {   // "crystals": brilho que cruza a tela
			double q = (t / 4200.0) % 1.0;
			int bx = x + (int) (q * (w + h)) - h;
			for (int yy = 0; yy < h; yy++) {
				int xx = bx + yy / 2;
				if (xx >= x && xx < x + w) p.set(xx, y + yy, Pix.withAlpha(0xFFFFFFFF, 46));
				if (xx + 1 >= x && xx + 1 < x + w) p.set(xx + 1, y + yy, Pix.withAlpha(c2, 30));
			}
		}
	}

	// ------------------------------------------------------------------ amostras para a interface
	/** Miniatura de um look (para a tela de personalizacao): desenha dentro de (0,0,w,h) de `p`. */
	public static void swatch(Pix p, Look l) {
		int w = p.w, h = p.h;
		p.clear(0);
		switch (l.cat()) {
			case WALLPAPER -> wallpaper(p, l, 0, 0, w, h);
			case CASE -> {
				int c1 = l.c1() | 0xFF000000, c2 = l.c2() | 0xFF000000;
				int bw = Math.max(8, h * 11 / 20), bx = (w - bw) / 2;
				p.rrect(bx, 1, bw, h - 2, 3, c2);
				p.rrect(bx + 1, 2, bw - 2, h - 4, 2, c1);
				p.rect(bx + 3, 4, bw / 3, 4, 0xFF15161A);
				p.circle(bx + 5, 6, 1, 0xFF455070);
				Look tmp = new Look(l.id(), Cat.WALLPAPER, l.collection(), l.name(), l.c1(), l.c2(), l.c3(), l.motif(), l.model(), l.unlock());
				Pix inner = new Pix(Math.max(1, bw - 4), Math.max(1, h - 14));
				wallpaper(inner, tmp, 0, 0, inner.w, inner.h);
				p.blit(inner, bx + 2, 11, 0);
			}
			case STICKER -> sticker(p, l, w / 2, h / 2, Math.max(3, Math.min(w, h) / 2 - 1));
			case FRAME -> {
				p.circle(w / 2, h / 2, Math.max(2, Math.min(w, h) / 2 - 6), 0xFF6B7280);
				frame(p, l, w / 2, h / 2, Math.max(2, Math.min(w, h) / 2 - 6));
			}
			case ICONS -> {
				int s = Math.max(6, Math.min(w, h) / 2 - 2);
				int[] cols = {0xFF3B82F6, 0xFF34C759, 0xFFFF9F0A, 0xFFAF52DE};
				for (int i = 0; i < 4; i++) {
					int ix = (w - 2 * s - 3) / 2 + (i % 2) * (s + 3), iy = (h - 2 * s - 3) / 2 + (i / 2) * (s + 3);
					iconShape(p, l.motif(), ix, iy, s, mix(cols[i], l.c1(), 0.0f));
				}
			}
			case THEME -> {
				int c1 = l.c1() | 0xFF000000, c2 = l.c2() | 0xFF000000;
				p.rrect(1, 1, w - 2, h - 2, 3, c1);
				p.rrect(4, 4, w - 8, Math.max(3, h / 4), 2, mix(c1, c2, .3f));
				p.rrect(4, h / 2, (w - 8) / 2, Math.max(3, h / 5), 2, c2);
				p.rect(w / 2 + 2, h / 2 + 2, w / 3, 1, 0xFFF2F3F5);
			}
			case EFFECT -> {
				Look base = new Look(l.id(), Cat.WALLPAPER, l.collection(), l.name(), l.c1(), l.c2(), l.c3(), l.motif(), l.model(), l.unlock());
				wallpaper(p, base, 0, 0, w, h);
				effect(p, l, 0, 0, w, h, 1500);
			}
		}
	}
}
