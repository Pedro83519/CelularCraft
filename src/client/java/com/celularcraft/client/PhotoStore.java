package com.celularcraft.client;

import com.celularcraft.Protocol;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Galeria em disco (um diretorio por servidor). Codigo puro (sem classes do Minecraft) para poder ser testado.
 * Guarda somente PNGs que {@link Protocol#validPhoto} aceita, entao toda foto da galeria tambem pode ser compartilhada.
 * Limites: {@link #MAX_PHOTOS} fotos e {@link #MAX_BYTES} no total por servidor; ao passar, as fotos mais antigas que
 * nao sao favoritas sao apagadas.
 */
public final class PhotoStore {
	public static final int MAX_PHOTOS = 200;
	public static final long MAX_BYTES = 150L * 1024 * 1024;

	private static final Pattern NAME = Pattern.compile("\\d{8}_\\d{6}_\\d{3}(_\\d)?\\.png");
	private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS");

	public record Entry(String name, long size, boolean favorite) {}

	private final Path dir;
	private final Path favFile;

	public PhotoStore(Path dir) {
		this.dir = dir;
		this.favFile = dir.resolve("favoritos.txt");
	}

	public Path dir() {
		return dir;
	}

	/** Nome de pasta seguro a partir do endereco do servidor. */
	public static String serverKey(String raw) {
		String k = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < k.length() && sb.length() < 60; i++) {
			char c = k.charAt(i);
			sb.append((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '.' || c == '-' ? c : '_');
		}
		String s = sb.toString();
		while (s.startsWith(".")) s = "_" + s.substring(1);
		return s.isEmpty() ? "local" : s;
	}

	/** Nome de pasta seguro a partir do UUID do jogador (so letras minusculas, digitos e hifen). */
	public static String playerKey(String uuid) {
		String k = uuid == null ? "" : uuid.trim().toLowerCase(Locale.ROOT);
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < k.length() && sb.length() < 40; i++) {
			char c = k.charAt(i);
			sb.append((c >= 'a' && c <= 'f') || (c >= '0' && c <= '9') || c == '-' ? c : '_');
		}
		return sb.length() == 0 ? "sem_jogador" : sb.toString();
	}

	/**
	 * Move as fotos (e os favoritos) que estao direto em serverDir (formato 3.1/3.2) para playerDir, sem apagar nada e sem
	 * sobrescrever. Idempotente. Devolve quantas fotos foram movidas.
	 */
	public static int migrateLegacy(Path serverDir, Path playerDir) {
		int moved = 0;
		try {
			if (!Files.isDirectory(serverDir)) return 0;
			List<Path> legacy = new ArrayList<>();
			try (DirectoryStream<Path> ds = Files.newDirectoryStream(serverDir, "*.png")) {
				for (Path p : ds) if (validName(p.getFileName().toString()) && Files.isRegularFile(p)) legacy.add(p);
			}
			Path legacyFav = serverDir.resolve("favoritos.txt");
			if (legacy.isEmpty() && !Files.isRegularFile(legacyFav)) return 0;
			Files.createDirectories(playerDir);
			for (Path p : legacy) {
				Path to = playerDir.resolve(p.getFileName());
				if (Files.exists(to)) continue;
				Files.move(p, to);
				moved++;
			}
			if (Files.isRegularFile(legacyFav)) {
				Path toFav = playerDir.resolve("favoritos.txt");
				if (!Files.exists(toFav)) Files.move(legacyFav, toFav);
			}
		} catch (IOException e) {
			// falha ao mover: as fotos continuam onde estavam (nada se perde)
		}
		return moved;
	}

	public static boolean validName(String n) {
		return n != null && NAME.matcher(n).matches();
	}

	private Set<String> loadFavs() {
		Set<String> s = new HashSet<>();
		try {
			if (Files.exists(favFile)) {
				for (String l : Files.readAllLines(favFile)) if (validName(l.trim())) s.add(l.trim());
			}
		} catch (IOException ignored) {
		}
		return s;
	}

	private void saveFavs(Set<String> s) {
		try {
			Files.createDirectories(dir);
			Files.write(favFile, new ArrayList<>(s));
		} catch (IOException ignored) {
		}
	}

	/** Fotos mais novas primeiro. */
	public List<Entry> list() {
		List<Entry> out = new ArrayList<>();
		if (!Files.isDirectory(dir)) return out;
		Set<String> favs = loadFavs();
		try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.png")) {
			for (Path p : ds) {
				String n = p.getFileName().toString();
				if (!validName(n)) continue;
				out.add(new Entry(n, Files.size(p), favs.contains(n)));
			}
		} catch (IOException ignored) {
		}
		out.sort((a, b) -> b.name().compareTo(a.name()));
		return out;
	}

	/** Salva uma foto; devolve o nome, ou null se os bytes nao forem uma foto valida. */
	public String save(byte[] png) throws IOException {
		if (!Protocol.validPhoto(png)) return null;
		Files.createDirectories(dir);
		String base = LocalDateTime.now().format(STAMP);
		String name = base + ".png";
		for (int i = 1; i <= 9 && Files.exists(dir.resolve(name)); i++) name = base + "_" + i + ".png";
		if (Files.exists(dir.resolve(name))) throw new IOException("nome de foto em uso");
		Path tmp = dir.resolve(name + ".tmp");
		Files.write(tmp, png);
		Files.move(tmp, dir.resolve(name), StandardCopyOption.REPLACE_EXISTING);
		trim(name);
		return name;
	}

	/** Respeita os limites apagando as mais antigas que nao sao favoritas (nunca a recem-salva). */
	private void trim(String keep) {
		List<Entry> all = list();   // mais novas primeiro
		long total = 0;
		for (Entry e : all) total += e.size();
		for (int i = all.size() - 1; i >= 0 && (all.size() - removed(all) > MAX_PHOTOS || total > MAX_BYTES); i--) {
			Entry e = all.get(i);
			if (e.favorite() || e.name().equals(keep) || e.size() < 0) continue;
			if (delete(e.name())) {
				total -= e.size();
				all.set(i, new Entry(e.name(), -1, false));
			}
		}
	}

	private static int removed(List<Entry> all) {
		int n = 0;
		for (Entry e : all) if (e.size() < 0) n++;
		return n;
	}

	public byte[] read(String name) throws IOException {
		if (!validName(name)) throw new IOException("nome invalido");
		return Files.readAllBytes(dir.resolve(name));
	}

	public boolean delete(String name) {
		if (!validName(name)) return false;
		try {
			boolean ok = Files.deleteIfExists(dir.resolve(name));
			Set<String> f = loadFavs();
			if (f.remove(name)) saveFavs(f);
			return ok;
		} catch (IOException e) {
			return false;
		}
	}

	public boolean isFavorite(String name) {
		return loadFavs().contains(name);
	}

	/** Alterna o favorito; devolve o novo estado (false se a foto nao existe). */
	public boolean toggleFavorite(String name) {
		if (!validName(name) || !Files.exists(dir.resolve(name))) return false;
		Set<String> f = loadFavs();
		boolean now = f.add(name);
		if (!now) f.remove(name);
		saveFavs(f);
		return now;
	}
}
