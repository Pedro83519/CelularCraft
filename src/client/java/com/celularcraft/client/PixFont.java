package com.celularcraft.client;

/** Decodifica a fonte de pixels 6x9 (dados em {@link PixFontData}). */
final class PixFont {
	private PixFont() {}

	static final int ADV = 6, H = PixFontData.H;
	private static final int[] INDEX = new int[256];
	private static final byte[][] ROWS;

	static {
		String[] codes = PixFontData.CHARS.split(",");
		ROWS = new byte[codes.length][];
		java.util.Arrays.fill(INDEX, -1);
		for (int i = 0; i < codes.length; i++) {
			int code = Integer.parseInt(codes[i]);
			INDEX[code] = i;
			byte[] r = new byte[H];
			for (int y = 0; y < H; y++) r[y] = (byte) Integer.parseInt(PixFontData.BITS.substring((i * H + y) * 2, (i * H + y) * 2 + 2), 16);
			ROWS[i] = r;
		}
	}

	static boolean has(char ch) {
		return ch < 256 && INDEX[ch] >= 0;
	}

	static void draw(Pix p, char ch, int x, int y, int color) {
		int i = ch < 256 ? INDEX[ch] : -1;
		if (i < 0) i = INDEX['?'];
		byte[] r = ROWS[i];
		for (int yy = 0; yy < H; yy++) {
			int bits = r[yy] & 0x3F;
			if (bits == 0) continue;
			for (int xx = 0; xx < PixFontData.W; xx++) if ((bits & (1 << (PixFontData.W - 1 - xx))) != 0) p.set(x + xx, y + yy, color);
		}
	}
}
