package com.celularcraft.client;

/** Paletas do celular e papeis de parede (gradientes). */
public record Theme(String name, boolean light, int bg, int surface, int surface2, int text, int sub, int accent) {
	public static final Theme[] ALL = {
		new Theme("Claro", true, 0xFFFFFFFF, 0xFFF2F2F7, 0xFFE9E9EB, 0xFF111111, 0xFF8E8E93, 0xFF0A84FF),
		new Theme("Escuro", false, 0xFF14151A, 0xFF1F2128, 0xFF2A2D36, 0xFFF2F3F5, 0xFF8E93A0, 0xFF0A84FF),
		new Theme("Oceano", false, 0xFF0B1F2A, 0xFF12303F, 0xFF1A4256, 0xFFEAF6FB, 0xFF86A9B8, 0xFF14B8A6),
		new Theme("Violeta", false, 0xFF17121F, 0xFF241B33, 0xFF33264A, 0xFFF3EEFB, 0xFFA595C2, 0xFF8B5CF6)
	};

	public static final String[] WALLPAPER_NAMES = {"Aurora", "Por do sol", "Floresta", "Noite"};
	public static final int[][] WALLPAPERS = {
		{0xFF2A8A93, 0xFF0A1A2F},
		{0xFFFF7E5F, 0xFF3A1C71},
		{0xFF2E7D4F, 0xFF0B1F14},
		{0xFF2B2E38, 0xFF08090C}
	};

	/** Cores do banner do perfil (indice 0..7, o mesmo valor que o servidor guarda). */
	public static final int[] BANNERS = {0xFF3B82F6, 0xFF34C759, 0xFFFF9F0A, 0xFFAF52DE, 0xFFFF2D55, 0xFF14B8A6, 0xFF6B7280, 0xFFFFB020};

	public static int banner(int i) {
		return BANNERS[Math.max(0, Math.min(BANNERS.length - 1, i))];
	}

	/** Versao mais escura de uma cor (para o degrade do banner). */
	public static int darker(int c) {
		int r = ((c >> 16) & 255) * 55 / 100, g = ((c >> 8) & 255) * 55 / 100, b = (c & 255) * 55 / 100;
		return 0xFF000000 | (r << 16) | (g << 8) | b;
	}

	public static Theme get(int i) {
		return ALL[Math.max(0, Math.min(ALL.length - 1, i))];
	}

	public static int[] wallpaper(int i) {
		return WALLPAPERS[Math.max(0, Math.min(WALLPAPERS.length - 1, i))];
	}

	/** Tema vindo de um look (colecoes): fundo escuro derivado de c1, destaque c2 (c3 quando c2 for muito escuro). */
	public static Theme fromLook(com.celularcraft.looks.PhoneLooks.Look l) {
		int c1 = l.c1() | 0xFF000000, c2 = l.c2() | 0xFF000000;
		int text = 0xFFF2F3F5;
		int lum = (((c2 >> 16) & 255) * 3 + ((c2 >> 8) & 255) * 6 + (c2 & 255)) / 10;
		int accent = lum < 70 ? (l.c3() | 0xFF000000) : c2;
		return new Theme(l.name(), false, mix(c1, 0xFF000000, .55f), mix(c1, c2, .12f), mix(c1, c2, .28f), text, mix(text, c2, .45f), accent);
	}

	private static int mix(int a, int b, float t) {
		return Pix.lerp(a, b, t) | 0xFF000000;
	}
}
