package com.celularcraft.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Foto de perfil e papel de parede escolhidos pelo jogador no explorador de arquivos. Ficam so neste computador
 * (config/celularcraft/custom/profile.png e wallpaper.png, ja reduzidos): NAO sao enviados ao servidor, entao os outros
 * jogadores nao os veem. Codigo puro (sem classes do Minecraft), testado no harness.
 */
public final class CustomImages {
	private CustomImages() {}

	public static final int PROFILE_SIZE = 128;
	public static final int WALL_MAX_W = 360, WALL_MAX_H = 640;

	private static Path dir;
	private static boolean loaded;
	private static ImageFit.Img profile, wallpaper;
	private static int profileVer, wallVer;
	private static String wallKey = "", circleKey = "";
	private static Pix wallCache, circleCache;

	/** Define a pasta (o cliente usa config/celularcraft/custom; os testes usam uma pasta temporaria) e zera o estado. */
	public static synchronized void setDir(Path d) {
		dir = d;
		loaded = false;
		profile = null;
		wallpaper = null;
		wallCache = null;
		circleCache = null;
		profileVer++;
		wallVer++;
	}

	private static void load() {
		if (loaded || dir == null) return;
		loaded = true;
		profile = readSaved("profile.png");
		wallpaper = readSaved("wallpaper.png");
	}

	private static ImageFit.Img readSaved(String name) {
		try {
			Path f = dir.resolve(name);
			if (!Files.isRegularFile(f) || Files.size(f) > ImageFit.MAX_FILE_BYTES) return null;
			return ImageFit.fromPng(Files.readAllBytes(f));
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}

	private static void save(String name, ImageFit.Img img) throws IOException {
		Files.createDirectories(dir);
		Path tmp = dir.resolve(name + ".tmp");
		Files.write(tmp, ImageFit.toPng(img));
		Files.move(tmp, dir.resolve(name), StandardCopyOption.REPLACE_EXISTING);
	}

	/** Importa a foto de perfil (recorte quadrado central, 128x128). Pode demorar: chame fora da thread principal. */
	public static synchronized void importProfile(Path src) throws IOException {
		if (dir == null) throw new IOException("pasta nao definida");
		ImageFit.Img img = ImageFit.cover(ImageFit.read(src), PROFILE_SIZE, PROFILE_SIZE);
		save("profile.png", img);
		profile = img;
		profileVer++;
		circleCache = null;
		loaded = true;
	}

	/** Importa o papel de parede (reduzido para no maximo 360x640, mantendo a proporcao; o corte final e feito ao desenhar). */
	public static synchronized void importWallpaper(Path src) throws IOException {
		if (dir == null) throw new IOException("pasta nao definida");
		ImageFit.Img img = ImageFit.fit(ImageFit.read(src), WALL_MAX_W, WALL_MAX_H);
		save("wallpaper.png", img);
		wallpaper = img;
		wallVer++;
		wallCache = null;
		loaded = true;
	}

	public static synchronized boolean hasProfile() {
		load();
		return profile != null;
	}

	public static synchronized boolean hasWallpaper() {
		load();
		return wallpaper != null;
	}

	public static synchronized void clearProfile() {
		load();
		profile = null;
		profileVer++;
		circleCache = null;
		delete("profile.png");
	}

	public static synchronized void clearWallpaper() {
		load();
		if (wallpaper == null) return;
		wallpaper = null;
		wallVer++;
		wallCache = null;
		delete("wallpaper.png");
	}

	private static void delete(String name) {
		try {
			if (dir != null) Files.deleteIfExists(dir.resolve(name));
		} catch (IOException ignored) {
		}
	}

	/** Muda a cada troca/remocao (chave de cache das texturas). */
	public static synchronized int profileVersion() {
		return profileVer;
	}

	public static synchronized int wallpaperVersion() {
		return wallVer;
	}

	/** Papel de parede ja cortado para w x h (cover) e levemente escurecido para o texto branco continuar legivel; null se nao ha. */
	public static synchronized Pix wallpaperPix(int w, int h) {
		load();
		if (wallpaper == null || w <= 0 || h <= 0) return null;
		String key = wallVer + ":" + w + "x" + h;
		if (wallCache != null && key.equals(wallKey)) return wallCache;
		ImageFit.Img c = ImageFit.cover(wallpaper, w, h);
		Pix p = new Pix(w, h);
		System.arraycopy(c.argb(), 0, p.px, 0, w * h);
		p.dim(0.88f);
		wallCache = p;
		wallKey = key;
		return p;
	}

	/** Foto de perfil recortada em circulo com diametro d (alfa nas bordas); null se nao ha. */
	public static synchronized Pix profileCircle(int d) {
		load();
		if (profile == null || d <= 0) return null;
		String key = profileVer + ":" + d;
		if (circleCache != null && key.equals(circleKey)) return circleCache;
		ImageFit.Img c = ImageFit.circle(ImageFit.cover(profile, d, d));
		Pix p = new Pix(d, d);
		System.arraycopy(c.argb(), 0, p.px, 0, d * d);
		circleCache = p;
		circleKey = key;
		return p;
	}
}
