package com.celularcraft.client;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;

/**
 * Leitura e ajuste de imagens escolhidas pelo jogador (foto de perfil e papel de parede). Codigo puro (so
 * {@code javax.imageio}, sem classes do Minecraft) para poder ser testado. Aceita PNG, JPG, GIF (1o quadro) e BMP,
 * com limites de tamanho de arquivo e de dimensao para nao estourar a memoria com um arquivo gigante.
 */
public final class ImageFit {
	private ImageFit() {}

	public static final long MAX_FILE_BYTES = 16L * 1024 * 1024;
	public static final int MAX_DIM = 8192;

	/** Pixels ARGB (alfa sempre 255 depois de {@link #read}). */
	public record Img(int w, int h, int[] argb) {}

	/** Erro com mensagem curta, em portugues, que pode ser mostrada ao jogador. */
	public static final class ImageException extends IOException {
		public ImageException(String msg) {
			super(msg);
		}
	}

	/** Le o arquivo (ate {@link #MAX_FILE_BYTES}, ate {@link #MAX_DIM} px de lado); transparencia vira fundo cinza escuro. */
	public static Img read(Path f) throws IOException {
		if (f == null || !Files.isRegularFile(f)) throw new ImageException("Arquivo nao encontrado");
		long size = Files.size(f);
		if (size <= 0) throw new ImageException("Arquivo vazio");
		if (size > MAX_FILE_BYTES) throw new ImageException("Arquivo grande demais (max 16 MB)");
		BufferedImage bi;
		try (ImageInputStream in = ImageIO.createImageInputStream(f.toFile())) {
			if (in == null) throw new ImageException("Nao foi possivel abrir o arquivo");
			Iterator<ImageReader> it = ImageIO.getImageReaders(in);
			if (!it.hasNext()) throw new ImageException("Formato nao suportado (use PNG, JPG, GIF ou BMP)");
			ImageReader r = it.next();
			try {
				r.setInput(in, true, true);
				int w = r.getWidth(0), h = r.getHeight(0);
				if (w <= 0 || h <= 0 || w > MAX_DIM || h > MAX_DIM) throw new ImageException("Imagem grande demais (max " + MAX_DIM + " px)");
				bi = r.read(0);
			} catch (ImageException e) {
				throw e;
			} catch (RuntimeException | IOException e) {
				throw new ImageException("Imagem invalida ou corrompida");
			} finally {
				r.dispose();
			}
		}
		if (bi == null) throw new ImageException("Imagem invalida ou corrompida");
		return flatten(bi);
	}

	private static Img flatten(BufferedImage bi) {
		int w = bi.getWidth(), h = bi.getHeight();
		int[] a = new int[w * h];
		bi.getRGB(0, 0, w, h, a, 0, w);
		for (int i = 0; i < a.length; i++) a[i] = over(a[i], 0xFF202020);
		return new Img(w, h, a);
	}

	/** Cor `src` (com alfa) sobre `bg` opaco. */
	static int over(int src, int bg) {
		int al = src >>> 24;
		if (al == 255) return src;
		int r = (((src >> 16) & 255) * al + ((bg >> 16) & 255) * (255 - al)) / 255;
		int g = (((src >> 8) & 255) * al + ((bg >> 8) & 255) * (255 - al)) / 255;
		int b = ((src & 255) * al + (bg & 255) * (255 - al)) / 255;
		return 0xFF000000 | r << 16 | g << 8 | b;
	}

	/**
	 * Maior reducao inteira k (k <= largura/alvo) que divide a largura E a altura da janela: o Screenshot do Minecraft recusa
	 * (IllegalArgumentException) reducoes que nao dividem o tamanho da imagem. Devolve 1 se nao houver outra.
	 */
	public static int captureDivisor(int w, int h, int targetW) {
		if (w <= 0 || h <= 0 || targetW <= 0) return 1;
		for (int k = Math.max(1, w / targetW); k > 1; k--) if (w % k == 0 && h % k == 0) return k;
		return 1;
	}

	/** Pixels ARGB brutos (de uma captura) -> imagem opaca reduzida para caber em maxW x maxH (nunca amplia). */
	public static Img shrink(int[] argb, int w, int h, int maxW, int maxH) {
		int[] a = new int[w * h];
		for (int i = 0; i < a.length; i++) a[i] = 0xFF000000 | argb[i];
		return fit(new Img(w, h, a), maxW, maxH);
	}

	/** Reduz mantendo a proporcao para caber em maxW x maxH (nunca amplia). */
	public static Img fit(Img s, int maxW, int maxH) {
		double k = Math.min(1.0, Math.min((double) maxW / s.w, (double) maxH / s.h));
		if (k >= 1.0) return s;
		int dw = Math.max(1, (int) Math.round(s.w * k)), dh = Math.max(1, (int) Math.round(s.h * k));
		return resample(s, 0, 0, s.w, s.h, dw, dh);
	}

	/** Preenche dw x dh (como "cover" do CSS): escala ate cobrir e corta o excesso, centralizado. */
	public static Img cover(Img s, int dw, int dh) {
		double k = Math.max((double) dw / s.w, (double) dh / s.h);
		double cw = dw / k, ch = dh / k;
		return resample(s, (s.w - cw) / 2, (s.h - ch) / 2, cw, ch, dw, dh);
	}

	/** Reamostra o retangulo (sx, sy, sw, sh) de `s` para dw x dh: media de area ao reduzir, bilinear ao ampliar. */
	static Img resample(Img s, double sx, double sy, double sw, double sh, int dw, int dh) {
		int[] out = new int[dw * dh];
		double fx = sw / dw, fy = sh / dh;
		for (int y = 0; y < dh; y++) {
			double y0 = sy + y * fy, y1 = y0 + fy;
			for (int x = 0; x < dw; x++) {
				double x0 = sx + x * fx, x1 = x0 + fx;
				out[y * dw + x] = (fx > 1.0 || fy > 1.0) ? area(s, x0, y0, x1, y1) : bilinear(s, (x0 + x1) / 2, (y0 + y1) / 2);
			}
		}
		return new Img(dw, dh, out);
	}

	/**
	 * Media de area com pesos fracionarios: cada pixel de origem entra proporcionalmente ao quanto da janela (x0..x1, y0..y1) ele
	 * cobre. Sem isso as bordas da janela ficam "tudo ou nada" e a reducao parece serrilhada (principalmente em fotos de perfil
	 * pequenas).
	 */
	private static int area(Img s, double x0, double y0, double x1, double y1) {
		int ix0 = clamp((int) Math.floor(x0), s.w), ix1 = clamp((int) Math.ceil(x1) - 1, s.w);
		int iy0 = clamp((int) Math.floor(y0), s.h), iy1 = clamp((int) Math.ceil(y1) - 1, s.h);
		double r = 0, g = 0, b = 0, n = 0;
		for (int y = iy0; y <= iy1; y++) {
			double wy = Math.min(y + 1, y1) - Math.max(y, y0);
			if (wy <= 0) continue;
			for (int x = ix0; x <= ix1; x++) {
				double wx = Math.min(x + 1, x1) - Math.max(x, x0);
				if (wx <= 0) continue;
				double wgt = wx * wy;
				int c = s.argb[y * s.w + x];
				r += ((c >> 16) & 255) * wgt;
				g += ((c >> 8) & 255) * wgt;
				b += (c & 255) * wgt;
				n += wgt;
			}
		}
		if (n <= 0) return px4(s, ix0, iy0);
		return 0xFF000000 | (int) Math.round(r / n) << 16 | (int) Math.round(g / n) << 8 | (int) Math.round(b / n);
	}

	private static int px4(Img s, int x, int y) {
		return 0xFF000000 | px(s, x, y);
	}

	/** Fator inteiro entre os pixels reais da janela e os pixels da interface do jogo (1 a 4): quanto a textura deve ser maior para ficar nitida. */
	public static int deviceScale(int framebufferW, int guiW) {
		if (framebufferW <= 0 || guiW <= 0) return 1;
		return Math.max(1, Math.min(4, Math.round(framebufferW / (float) guiW)));
	}

	private static int bilinear(Img s, double cx, double cy) {
		double x = cx - 0.5, y = cy - 0.5;
		int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
		double tx = x - x0, ty = y - y0;
		int a = px(s, x0, y0), b = px(s, x0 + 1, y0), c = px(s, x0, y0 + 1), d = px(s, x0 + 1, y0 + 1);
		int out = 0xFF000000;
		for (int sh = 16; sh >= 0; sh -= 8) {
			double top = ((a >> sh) & 255) * (1 - tx) + ((b >> sh) & 255) * tx;
			double bot = ((c >> sh) & 255) * (1 - tx) + ((d >> sh) & 255) * tx;
			out |= ((int) Math.round(top * (1 - ty) + bot * ty) & 255) << sh;
		}
		return out;
	}

	private static int px(Img s, int x, int y) {
		return s.argb[clamp(y, s.h) * s.w + clamp(x, s.w)];
	}

	private static int clamp(int v, int n) {
		return v < 0 ? 0 : Math.min(v, n - 1);
	}

	/** Recorta em circulo (diametro = lado), com borda suavizada; fora do circulo fica transparente. */
	public static Img circle(Img s) {
		int d = Math.min(s.w, s.h);
		int[] out = new int[s.w * s.h];
		double r = d / 2.0, cx = s.w / 2.0, cy = s.h / 2.0;
		for (int y = 0; y < s.h; y++) {
			for (int x = 0; x < s.w; x++) {
				double dist = Math.hypot(x + 0.5 - cx, y + 0.5 - cy);
				double cov = Math.max(0, Math.min(1, r - dist + 0.5));
				int c = s.argb[y * s.w + x];
				out[y * s.w + x] = ((int) Math.round(cov * 255) << 24) | (c & 0xFFFFFF);
			}
		}
		return new Img(s.w, s.h, out);
	}

	public static byte[] toPng(Img s) throws IOException {
		BufferedImage bi = new BufferedImage(s.w, s.h, BufferedImage.TYPE_INT_ARGB);
		bi.setRGB(0, 0, s.w, s.h, s.argb, 0, s.w);
		ByteArrayOutputStream bo = new ByteArrayOutputStream();
		if (!ImageIO.write(bi, "png", bo)) throw new IOException("sem escritor de PNG");
		return bo.toByteArray();
	}

	public static Img fromPng(byte[] data) throws IOException {
		BufferedImage bi = ImageIO.read(new ByteArrayInputStream(data));
		if (bi == null) throw new IOException("PNG invalido");
		return flatten(bi);
	}
}
