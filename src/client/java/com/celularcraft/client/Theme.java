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

	public static Theme get(int i) {
		return ALL[Math.max(0, Math.min(ALL.length - 1, i))];
	}

	public static int[] wallpaper(int i) {
		return WALLPAPERS[Math.max(0, Math.min(WALLPAPERS.length - 1, i))];
	}
}
