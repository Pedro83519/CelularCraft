package com.celularcraft.client;

import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.*;
import java.util.*;

import static com.celularcraft.client.Harness.*;

/** Testes (com stubs) da logica pura do cliente 3.1: galeria em disco, geometria do celular 3D, perfil local, configuracao. */
public class ClientHarness31 {
	static byte[] png(int len, int seed) {
		byte[] d = PhotoHarness.fakePng(200, 120, len);
		d[30] = (byte) seed;
		return d;
	}

	static double dot(double[] a, double[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }
	static double[] sub(double[] a, double[] b) { return new double[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]}; }
	static double len(double[] a) { return Math.sqrt(dot(a, a)); }
	static double[] cross(double[] a, double[] b) { return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]}; }

	static void run() throws Exception {
		Path dir = Files.createTempDirectory("ccphotos").resolve("srv");
		PhotoStore st = new PhotoStore(dir);
		check("galeria vazia lista 0 fotos", st.list().isEmpty());
		check("serverKey normaliza e protege o nome da pasta",
			PhotoStore.serverKey("Play.Example.com:25566").equals("play.example.com_25566")
				&& PhotoStore.serverKey("../../etc").equals("_._.._etc")
				&& !PhotoStore.serverKey("../../etc").contains("/") && !PhotoStore.serverKey("..").startsWith(".")
				&& PhotoStore.serverKey("").equals("local"));
		String n1 = st.save(png(5000, 1));
		check("salva foto valida e devolve nome no formato esperado", n1 != null && PhotoStore.validName(n1) && Files.exists(dir.resolve(n1)));
		check("nao salva bytes que nao sao foto valida (PNG falso, grande demais)",
			st.save(new byte[100]) == null && st.save(png(200_001, 2)) == null && st.list().size() == 1);
		String n2 = st.save(png(6000, 3));
		String n3 = st.save(png(7000, 4));
		check("nomes unicos mesmo no mesmo milissegundo", n1 != null && n2 != null && n3 != null && !n1.equals(n2) && !n2.equals(n3) && st.list().size() == 3);
		List<PhotoStore.Entry> l = st.list();
		check("lista da mais nova para a mais antiga", l.get(0).name().compareTo(l.get(1).name()) > 0 && l.get(1).name().compareTo(l.get(2).name()) > 0);
		check("read devolve exatamente os bytes salvos", Arrays.equals(st.read(n1), png(5000, 1)));
		boolean bad = false;
		for (String evil : new String[]{"../x.png", "a/b.png", "..\\x.png", "x.png", "20260101_000000_000.png.tmp", null}) {
			try { st.read(evil); bad = true; } catch (java.io.IOException ok) { }
			if (st.delete(evil)) bad = true;
		}
		check("nomes invalidos / travessia de pasta sao recusados em read e delete", !bad);
		check("favorito alterna e persiste em novo objeto",
			st.toggleFavorite(n2) && st.isFavorite(n2) && new PhotoStore(dir).isFavorite(n2) && !st.toggleFavorite(n2) && !st.isFavorite(n2));
		check("favoritar foto inexistente e recusado", !st.toggleFavorite("20200101_000000_000.png"));
		st.toggleFavorite(n3);
		check("apagar remove o arquivo e o favorito", st.delete(n3) && !Files.exists(dir.resolve(n3)) && !st.isFavorite(n3) && st.list().size() == 2);
		check("apagar de novo devolve false", !st.delete(n3));
		check("nenhum .tmp sobra na pasta", Files.list(dir).noneMatch(p -> p.toString().endsWith(".tmp")));

		// limite de quantidade: as mais antigas nao favoritas saem, favoritas ficam
		Path d2 = Files.createTempDirectory("ccphotos2").resolve("srv");
		PhotoStore big = new PhotoStore(d2);
		Files.createDirectories(d2);
		String fav = "20200101_000000_001.png";
		Files.write(d2.resolve(fav), png(100, 9));
		big.toggleFavorite(fav);
		for (int i = 0; i < PhotoStore.MAX_PHOTOS + 5; i++) Files.write(d2.resolve(String.format("2021%04d_000000_000.png", i + 101)), png(100, i));
		String fresh = big.save(png(300, 7));
		List<PhotoStore.Entry> after = big.list();
		check("limite de " + PhotoStore.MAX_PHOTOS + " fotos respeitado", after.size() == PhotoStore.MAX_PHOTOS);
		check("a foto favorita antiga sobrevive ao limite", after.stream().anyMatch(e -> e.name().equals(fav)));
		check("a foto recem-salva nunca e apagada", after.stream().anyMatch(e -> e.name().equals(fresh)));
		check("as mais antigas nao favoritas foram apagadas", !Files.exists(d2.resolve("20210101_000000_000.png")));

		// ---- geometria do celular 3D
		double[][][] f = PhoneGeometry.faces(0, 0, 0, 0, 0, 5);   // tela voltada para +Z
		check("geometria: 6 faces de 4 vertices com 5 valores", f != null && f.length == 6 && Arrays.stream(f).allMatch(q -> q.length == 4 && Arrays.stream(q).allMatch(v -> v.length == 5)));
		check("geometria: direcao nula e invalida", PhoneGeometry.faces(0, 0, 0, 0, 0, 0) == null && PhoneGeometry.faces(0, 0, 0, Double.NaN, 1, 1) == null);
		double[] w = sub(f[0][3], f[0][0]), h = sub(f[0][1], f[0][0]);
		check("geometria: frente com 0,19 x 0,34 m", Math.abs(len(w) - 2 * PhoneGeometry.HX) < 1e-9 && Math.abs(len(h) - 2 * PhoneGeometry.HY) < 1e-9);
		double[] nrm = cross(h, w);
		check("geometria: a frente aponta para o rosto (+Z) e fica a 1 cm do centro",
			Math.abs(f[0][0][2] - PhoneGeometry.HZ) < 1e-9 && nrm[2] != 0 && Math.abs(len(nrm)) > 0);
		check("geometria: costas ficam do lado oposto", Math.abs(f[1][0][2] + PhoneGeometry.HZ) < 1e-9);
		// Visto de +Z olhando para -Z, a direita do observador e +X: o canto superior esquerdo da tela (u=0,v=0) tem x menor
		double[] tl = f[0][0], bl = f[0][1], br = f[0][2], tr = f[0][3];
		check("geometria: tela nao espelhada (u=0 a esquerda de quem olha, v=0 no topo)",
			tl[3] == 0 && tl[4] == 0 && tr[3] == 104 && br[4] == 186 && tl[0] < tr[0] && tl[1] > bl[1]);
		// costas: vistas por tras (de -Z), a esquerda e +X
		double[] btl = f[1][0], btr = f[1][3];
		check("geometria: costas nao espelhadas", btl[3] == 104 && btr[3] == 208 && btl[0] > btr[0] && btl[1] > f[1][1][1]);
		// orientacao qualquer: eixos continuam ortogonais e a frente olha para o alvo
		double[][][] g = PhoneGeometry.faces(1, 2, 3, -0.3, 0.5, 0.4);
		double[] ax = sub(g[0][3], g[0][0]), ay = sub(g[0][0], g[0][1]);
		double[] nn = {-0.3, 0.5, 0.4};
		check("geometria inclinada: largura, altura e normal ortogonais", Math.abs(dot(ax, ay)) < 1e-9 && Math.abs(dot(ax, nn)) < 1e-9 && Math.abs(dot(ay, nn)) < 1e-9);
		double[] center = {(g[0][0][0] + g[0][2][0]) / 2, (g[0][0][1] + g[0][2][1]) / 2, (g[0][0][2] + g[0][2][2]) / 2};
		check("geometria inclinada: a frente fica no lado do alvo", dot(sub(center, new double[]{1, 2, 3}), nn) > 0);
		check("geometria: olhando reto para cima nao produz NaN",
			Arrays.stream(PhoneGeometry.faces(0, 0, 0, 0, 1, 0)).flatMap(Arrays::stream).allMatch(v -> !Double.isNaN(v[0]) && !Double.isNaN(v[1]) && !Double.isNaN(v[2])));
		boolean uvOk = true;
		for (double[][] q : f) for (double[] v : q) if (v[3] < 0 || v[3] > PhoneGeometry.ATLAS || v[4] < 0 || v[4] > PhoneGeometry.ATLAS) uvOk = false;
		check("geometria: todos os UVs dentro do atlas 256x256", uvOk);

		// ---- configuracao do cliente
		FabricLoader.CONFIG = Files.createTempDirectory("ccconf31");
		ClientConfig.hand3d = false;
		ClientConfig.cameraTimer = 5;
		ClientConfig.save();
		String cfg = Files.readString(FabricLoader.CONFIG.resolve("celularcraft").resolve("client.json"));
		check("client.json salvo com hand3d e cameraTimer", cfg.contains("\"hand3d\":false") && cfg.contains("\"cameraTimer\":5"));

		// ---- perfil no modo local (sem mod)
		Harness.newConnection("vanilla31.example.com", "Alice");
		ServerSupport.onJoin(); Harness.ticks(110);
		check("modo local ativo para o teste de perfil", ClientState.isLocal());
		JsonObject pr = new JsonObject();
		pr.addProperty("a", "profile");
		pr.addProperty("bio", "  oi§c   mundo\n  ");
		pr.addProperty("banner", 99);
		LocalPhone.handle(pr);
		check("perfil local: frase limpa (sem codigos de cor, espacos colapsados)", ClientState.setStr("bio").equals("oi c mundo"));
		check("perfil local: cor do banner limitada a 0..7", ClientState.setInt("banner") == 7);
		pr.addProperty("bio", "x".repeat(100));
		pr.addProperty("banner", -3);
		LocalPhone.handle(pr);
		check("perfil local: frase de no maximo 40 letras e banner minimo 0", ClientState.setStr("bio").length() == 40 && ClientState.setInt("banner") == 0);
		check("LocalPhone.cleanBio igual a limpeza do servidor", LocalPhone.cleanBio("a\u0001b § c").equals(com.celularcraft.PhoneManager.cleanBio("a\u0001b § c")));
	}
}
