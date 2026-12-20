package com.celularcraft.client;

import com.celularcraft.looks.PhoneLooks;
import com.celularcraft.looks.PhoneLooks.Cat;
import com.celularcraft.looks.PhoneLooks.Look;
import com.celularcraft.looks.PhoneLooks.Model;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 3.3.0: catalogo de looks, desbloqueios, sessao, tela 3D, modelo 3D v2 e posicao da mao (codigo puro, sem o jogo). */
public class LookHarness {
	static void check(String n, boolean ok) {
		Harness.check(n, ok);
	}

	static boolean near(double a, double b, double eps) {
		return Math.abs(a - b) <= eps;
	}

	public static void run() throws Exception {
		System.out.println("== 3.3.0: looks / sessao / tela 3D / modelo v2 / off hand ==");
		Path repo = Path.of(System.getProperty("repo"));
		Path tmp = Files.createTempDirectory("cc33");

		// ---------------------------------------------------------------- cosmeticos no modo local (FxEngine.emitPlayer, usado pelo LocalFx)
		com.celularcraft.cosmetics.Catalog ccat = com.celularcraft.cosmetics.Catalog.get();
		int itemsOk = 0, itemsAll = 0, creatorItems = 0;
		boolean[] fin = {true, true};
		for (com.celularcraft.cosmetics.Catalog.Item it : ccat.items()) {
			itemsAll++;
			boolean creator = ccat.collection(it.collection) != null && ccat.collection(it.collection).fanMade();
			if (creator) creatorItems++;
			int[] n = {0};
			java.util.Map<String, String> eq = new java.util.LinkedHashMap<>();
			eq.put(it.slot.key(), it.id);
			int used = com.celularcraft.cosmetics.FxEngine.emitPlayer(eq, 100, 64, -50, 37f, 1.8, 40, item -> (x, y, z) -> {
				n[0]++;
				fin[0] &= !Double.isNaN(x + y + z) && !Double.isInfinite(x + y + z);
				fin[1] &= Math.abs(x - 100) < 4 && Math.abs(y - 64) < 5 && Math.abs(z + 50) < 4;
			}, 32, 300);
			if (used == com.celularcraft.cosmetics.Shapes.cost(it.slot) && n[0] == used) itemsOk++;
		}
		check("cosmeticos locais: todos os " + itemsAll + " itens (" + creatorItems + " de criadores fan-made) geram exatamente o custo da posicao", itemsOk == itemsAll && creatorItems >= 18);
		check("cosmeticos locais: pontos finitos e perto do jogador", fin[0] && fin[1]);
		java.util.Map<String, String> lfxAll = new java.util.LinkedHashMap<>();
		for (com.celularcraft.cosmetics.Slot sl : com.celularcraft.cosmetics.Slot.values()) {
			for (com.celularcraft.cosmetics.Catalog.Item it : ccat.items(sl)) {
				lfxAll.put(sl.key(), it.id);
				break;
			}
		}
		int usedAll = com.celularcraft.cosmetics.FxEngine.emitPlayer(lfxAll, 0, 0, 0, 0f, 1.8, 8, item -> (x, y, z) -> { }, 20, 300);
		check("cosmeticos locais: respeita o teto por jogador (20) e conta os itens pulados", usedAll <= 20 && com.celularcraft.cosmetics.FxEngine.skippedLast > 0);
		check("cosmeticos locais: id invalido/posicao errada nao gera nada", com.celularcraft.cosmetics.FxEngine.emitPlayer(java.util.Map.of("halo", "nao_existe", "wings", lfxAll.get("trail")), 0, 0, 0, 0f, 1.8, 8, item -> (x, y, z) -> { }, 32, 300) == 0);

		// ---------------------------------------------------------------- catalogo
		List<Look> all = PhoneLooks.all();
		check("catalogo carrega (>= 40 looks)", all.size() >= 40);
		Set<String> ids = new HashSet<>();
		boolean uniq = true;
		for (Look l : all) uniq &= ids.add(l.id());
		check("ids unicos", uniq);
		check("colecoes: classico + judelow + wemmbu + sharpness", PhoneLooks.collection("judelow") != null && PhoneLooks.collection("wemmbu") != null
			&& PhoneLooks.collection("sharpness") != null && PhoneLooks.collection("classico") != null);
		boolean fan = true, orig = !PhoneLooks.collection("classico").fanMade();
		for (String c : new String[]{"judelow", "wemmbu", "sharpness"}) {
			fan &= PhoneLooks.collection(c).fanMade() && PhoneLooks.collection(c).origin().contains("Fan-made") && !PhoneLooks.collection(c).origin().contains("Oficial - verificado");
		}
		check("colecoes de criadores sao fan-made/nao oficiais e a base e original", fan && orig);
		for (String c : new String[]{"judelow", "wemmbu", "sharpness"}) {
			boolean allCats = true;
			for (Cat cat : Cat.values()) allCats &= !PhoneLooks.list(cat, c).isEmpty();
			check("colecao " + c + " tem todas as categorias (capa, papel de parede, icones, moldura, adesivo, tema, efeito)", allCats);
		}
		boolean special = true;
		for (String c : new String[]{"judelow", "wemmbu", "sharpness"}) special &= PhoneLooks.get(c + "_case_special").model() != Model.STANDARD;
		check("cada colecao de criador tem um modelo 3D especial (formato diferente)", special);
		boolean tex = true, dims = true;
		for (Look l : PhoneLooks.list(Cat.CASE)) {
			Path p = repo.resolve("src/main/resources/assets/celularcraft/" + l.texturePath());
			tex &= Files.exists(p);
			if (Files.exists(p)) {
				BufferedImage im = javax.imageio.ImageIO.read(p.toFile());
				dims &= im.getWidth() == 256 && im.getHeight() == 256;
			}
		}
		check("toda capa tem textura 256x256 em assets/celularcraft/textures/entity/phone/", tex && dims);
		check("capa padrao existe e e gratis", PhoneLooks.get(PhoneLooks.DEFAULT_CASE) != null && PhoneLooks.get(PhoneLooks.DEFAULT_CASE).unlock().rule() == PhoneLooks.Rule.FREE);
		check("validCase aceita capa e rejeita papel de parede, lixo e null", PhoneLooks.validCase("judelow_case_1") && !PhoneLooks.validCase("judelow_wall_1")
			&& !PhoneLooks.validCase("../../x") && !PhoneLooks.validCase(null) && !PhoneLooks.validCase(""));
		check("caseOrDefault cai na capa padrao", PhoneLooks.caseOrDefault("nada").id().equals(PhoneLooks.DEFAULT_CASE));
		check("Unlock.parse tolera lixo (vira gratis) e limita n", PhoneLooks.Unlock.parse("???").rule() == PhoneLooks.Rule.FREE
			&& PhoneLooks.Unlock.parse("photos:abc").rule() == PhoneLooks.Rule.FREE && PhoneLooks.Unlock.parse("photos:999999999").n() == 100000
			&& PhoneLooks.Unlock.parse("photos:10").text().contains("10"));
		check("adesivo em mensagem: token valido/invalido", PhoneLooks.stickerOf(PhoneLooks.stickerToken("classico_st_coracao")) != null
			&& PhoneLooks.stickerOf("[[st:judelow_case_1]]") == null && PhoneLooks.stickerOf("oi [[st:classico_st_coracao]]") == null && PhoneLooks.stickerOf(null) == null);
		com.google.gson.JsonObject bad = com.google.gson.JsonParser.parseString("{\"collections\":[{\"id\":\"a\",\"name\":\"A\"},{\"id\":\"Z Z\"}],\"looks\":[{\"id\":\"x1\",\"cat\":\"case\",\"coll\":\"a\",\"name\":\"X\"},{\"id\":\"x1\",\"cat\":\"case\",\"coll\":\"a\"},{\"id\":\"y\",\"cat\":\"nope\",\"coll\":\"a\"},{\"id\":\"z\",\"cat\":\"case\",\"coll\":\"zzz\"}]}").getAsJsonObject();
		PhoneLooks.parse(bad);
		check("JSON com entradas invalidas/duplicadas: so a valida entra", PhoneLooks.all().size() == 1 && PhoneLooks.get("x1") != null);
		PhoneLooks.parse(com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(PhoneLooks.class.getResourceAsStream(PhoneLooks.RESOURCE), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject());
		check("catalogo recarregado do recurso", PhoneLooks.all().size() >= 40);

		// ---------------------------------------------------------------- capa sincronizada (servidor real + protocolo)
		com.celularcraft.Protocol.held("a", true);
		Object[] old = com.celularcraft.Protocol.parseHeld(com.celularcraft.Protocol.held("id9", true, "judelow_case_1"));
		check("protocolo HELD: capa vai no fim e e lida", old[0].equals("id9") && (Boolean) old[1] && old[2].equals("judelow_case_1"));
		check("protocolo HELD: quadro 3.2 (sem capa) continua valido", com.celularcraft.Protocol.parseHeld(com.celularcraft.Protocol.held("id9", false))[2].equals(""));
		net.minecraft.server.MinecraftServer srv = new net.minecraft.server.MinecraftServer(Files.createTempDirectory("cclk"));
		net.minecraft.server.level.ServerPlayer A = new net.minecraft.server.level.ServerPlayer(java.util.UUID.randomUUID(), "Alice", true);
		net.minecraft.server.level.ServerPlayer B = new net.minecraft.server.level.ServerPlayer(java.util.UUID.randomUUID(), "Bob", true);
		H.start(srv);
		for (var pl : List.of(A, B)) { srv.getPlayerList().players.add(pl); H.join(pl); }
		H.handle(A, "{\"a\":\"hold\",\"v\":true,\"look\":\"wemmbu_case_special\"}");
		check("servidor repassa a capa valida aos outros jogadores", B.heldLooks.size() == 1 && B.heldLooks.get(0).equals("wemmbu_case_special"));
		H.handle(A, "{\"a\":\"hold\",\"v\":true,\"look\":\"sharpness_case_1\"}");
		check("trocar de capa com o celular na mao avisa de novo", B.heldLooks.size() == 2 && B.heldLooks.get(1).equals("sharpness_case_1"));
		H.handle(A, "{\"a\":\"hold\",\"v\":true,\"look\":\"sharpness_case_1\"}");
		check("mesma capa nao repete o aviso", B.heldLooks.size() == 2);
		H.handle(A, "{\"a\":\"hold\",\"v\":true,\"look\":\"../../evil\"}");
		check("capa invalida e trocada pela padrao (nunca repassada)", B.heldLooks.size() == 3 && B.heldLooks.get(2).isEmpty());
		H.handle(A, "{\"a\":\"hold\",\"v\":true,\"look\":{\"x\":1}}");
		H.handle(A, "{\"a\":\"hold\",\"v\":true,\"look\":\"" + "x".repeat(5000) + "\"}");
		check("capa com tipo errado ou enorme nao quebra nem e repassada", B.heldLooks.stream().allMatch(s -> s.isEmpty() || PhoneLooks.validCase(s)));
		H.handle(A, "{\"a\":\"hold\",\"v\":true,\"look\":\"judelow_case_1\"}");
		net.minecraft.server.level.ServerPlayer Cn = new net.minecraft.server.level.ServerPlayer(java.util.UUID.randomUUID(), "Carol", true);
		srv.getPlayerList().players.add(Cn);
		H.join(Cn);
		check("quem entra depois recebe quem esta com o celular E a capa", Cn.heldLooks.size() == 1 && Cn.heldLooks.get(0).equals("judelow_case_1"));
		H.stop();

		// ---------------------------------------------------------------- desbloqueio e persistencia
		Path lf = tmp.resolve("cfg/looks.json");
		LookState ls = new LookState(lf);
		ls.load();
		Look free = PhoneLooks.get("judelow_case_1"), photos10 = PhoneLooks.get("judelow_case_2");
		check("item gratis nasce desbloqueado; item de 10 fotos nasce bloqueado", ls.unlocked(free) && !ls.unlocked(photos10));
		check("equipar item bloqueado e recusado", !ls.select(Cat.CASE, "judelow_case_2") && ls.selectedId(Cat.CASE).isEmpty());
		check("equipar item de outra categoria e recusado", !ls.select(Cat.CASE, "judelow_wall_1"));
		check("equipar item gratis funciona", ls.select(Cat.CASE, "judelow_case_1") && ls.effectiveCase().id().equals("judelow_case_1"));
		List<Look> fresh = List.of();
		for (int i = 0; i < 10; i++) fresh = ls.record(LookState.Stat.PHOTOS, LocalDate.of(2026, 12, 1));
		check("10 fotos desbloqueiam a capa (e avisam uma unica vez)", ls.unlocked(photos10) && fresh.stream().anyMatch(l -> l.id().equals("judelow_case_2")));
		check("nao avisa de novo", ls.record(LookState.Stat.PHOTOS, LocalDate.of(2026, 12, 1)).isEmpty());
		check("progresso mostrado (3/10 etc.)", PhoneLooks.get("judelow_icons").unlock().n() == 5 && ls.progress(PhoneLooks.get("judelow_frame")).equals("0/10"));
		check("equipar item desbloqueado", ls.select(Cat.CASE, "judelow_case_2") && ls.selectedId(Cat.CASE).equals("judelow_case_2"));
		ls.touchDay(LocalDate.of(2026, 12, 2));
		ls.touchDay(LocalDate.of(2026, 12, 2));
		check("dias distintos contam uma vez por dia", ls.days() == 2);
		check("tema de 2 dias desbloqueia por uso em dias diferentes", ls.unlocked(PhoneLooks.get("judelow_theme")));
		LookState ls2 = new LookState(lf);
		ls2.load();
		check("persiste apos reiniciar (selecao, contadores, dias)", ls2.selectedId(Cat.CASE).equals("judelow_case_2") && ls2.count(LookState.Stat.PHOTOS) == 11 && ls2.days() == 2);
		ls2.select(Cat.CASE, "");
		check("desequipar volta ao padrao", ls2.effectiveCase().id().equals(PhoneLooks.DEFAULT_CASE));
		Files.writeString(lf, "{{{ lixo");
		LookState ls3 = new LookState(lf);
		ls3.load();
		check("arquivo corrompido nao derruba (estado inicial)", ls3.count(LookState.Stat.PHOTOS) == 0 && ls3.effectiveCase().id().equals(PhoneLooks.DEFAULT_CASE));
		Files.writeString(lf, "{\"photos\":-5,\"messages\":999999999999,\"selected\":{\"case\":\"../../etc\",\"wallpaper\":\"judelow_wall_2\"}}");
		LookState ls4 = new LookState(lf);
		ls4.load();
		check("valores absurdos sao limitados; id invalido/bloqueado e ignorado", ls4.count(LookState.Stat.PHOTOS) == 0 && ls4.count(LookState.Stat.MESSAGES) <= 1_000_000
			&& ls4.selectedId(Cat.CASE).isEmpty());
		ls4.setUnlockAll(true);
		check("liberar tudo (opcao de teste) desbloqueia", ls4.unlocked(PhoneLooks.get("sharpness_case_special")) && ls4.selectedId(Cat.WALLPAPER).equals("judelow_wall_2"));

		// ---------------------------------------------------------------- sessao
		Path sf = tmp.resolve("cfg/session.json");
		PhoneSession ps = new PhoneSession(sf);
		PhoneSession.Entry e = new PhoneSession.Entry();
		e.page = "CHAT"; e.convId = "c-123"; e.convTitle = "Bob"; e.scroll = 4; e.listScroll = 2; e.profileTab = 1; e.cosSlot = 3;
		ps.put("srv.example", e);
		ps.save();
		PhoneSession pr = new PhoneSession(sf);
		pr.load();
		PhoneSession.Entry g = pr.get("srv.example");
		check("sessao: pagina, conversa, rolagem, aba e posicao salvas e lidas", g.page.equals("CHAT") && g.convId.equals("c-123") && g.scroll == 4 && g.listScroll == 2 && g.profileTab == 1 && g.cosSlot == 3);
		check("sessao: outro servidor comeca na tela inicial", pr.get("outro").page.equals("HOME"));
		for (int i = 0; i < 80; i++) pr.put("s" + i, e);
		check("sessao: limite de servidores guardados", pr.get("s0").page.equals("HOME") && pr.get("s79").page.equals("CHAT"));
		PhoneSession.Entry big = new PhoneSession.Entry();
		big.page = "X".repeat(500); big.convId = "y".repeat(500);
		pr.put("big", big);
		check("sessao: textos enormes sao cortados", pr.get("big").page.length() <= 20 && pr.get("big").convId.length() <= 80);
		Files.writeString(sf, "nao e json");
		PhoneSession pc = new PhoneSession(sf);
		pc.load();
		check("sessao: arquivo corrompido vira tela inicial", pc.get("srv.example").page.equals("HOME"));
		check("sessao: pagina desconhecida e rejeitada por valid()", !PhoneSession.valid("HACK", Set.of("HOME", "CHAT")) && PhoneSession.valid("CHAT", Set.of("HOME", "CHAT")));

		// ---------------------------------------------------------------- fotos por jogador (migracao sem perda)
		Path srvDir = tmp.resolve("photos/srv"), plDir = srvDir.resolve(PhotoStore.playerKey("AB12-cd34"));
		Files.createDirectories(srvDir);
		byte[] fakePng = Harness.png(40, 30);
		Files.write(srvDir.resolve("20261201_101010_111.png"), fakePng);
		Files.write(srvDir.resolve("20261201_101011_222.png"), fakePng);
		Files.writeString(srvDir.resolve("favoritos.txt"), "20261201_101010_111.png\n");
		Files.writeString(srvDir.resolve("notas.txt"), "nao e foto");
		check("playerKey: uuid vira nome de pasta seguro", PhotoStore.playerKey("AB12-cd34").equals("ab12-cd34") && PhotoStore.playerKey("../x").equals("____") && PhotoStore.playerKey(null).equals("sem_jogador"));
		int mv = PhotoStore.migrateLegacy(srvDir, plDir);
		PhotoStore pst = new PhotoStore(plDir);
		check("migracao move as 2 fotos antigas para a pasta do jogador, com favoritos, sem perder nada", mv == 2 && pst.list().size() == 2 && pst.isFavorite("20261201_101010_111.png")
			&& !Files.exists(srvDir.resolve("20261201_101010_111.png")) && Files.exists(srvDir.resolve("notas.txt")));
		check("migracao e idempotente", PhotoStore.migrateLegacy(srvDir, plDir) == 0 && pst.list().size() == 2);
		Path other = srvDir.resolve("outro-jogador");
		check("segundo jogador nao ve as fotos do primeiro", new PhotoStore(other).list().isEmpty());
		Files.write(srvDir.resolve("20261201_101012_333.png"), fakePng);
		Files.write(plDir.resolve("20261201_101012_333.png"), fakePng);
		check("colisao de nome: nao sobrescreve a foto que ja esta na pasta nova", PhotoStore.migrateLegacy(srvDir, plDir) == 0 && Files.exists(srvDir.resolve("20261201_101012_333.png")));
		check("migracao com pasta inexistente nao falha", PhotoStore.migrateLegacy(tmp.resolve("nada"), tmp.resolve("nada/x")) == 0);

		// ---------------------------------------------------------------- fonte e tela
		Pix px = new Pix(60, 12);
		px.clear(0xFF000000);
		px.text("Olá ção", 1, 1, 0xFFFFFFFF);
		int lit = 0;
		for (int p : px.px) if (p == 0xFFFFFFFF) lit++;
		check("fonte desenha texto com acentos", lit > 60 && PixFont.has('ã') && PixFont.has('ç') && PixFont.has('é'));
		check("clip de texto cabe na largura", Pix.textWidth(Pix.clip("Mensagens muito longas", 30)) <= 30 && Pix.clip("ab", 100).equals("ab"));
		ScreenFace.Model m = new ScreenFace.Model();
		m.clock = "12:34"; m.dateLine = "SEX 18 dez";
		for (String ic : new String[]{"message", "user", "group", "phone", "camera", "image", "gear", "palette", "sparkle", "idcard", "share"})
			m.apps.add(new ScreenFace.App(ic, 0xFF3B82F6, ic.equals("message") ? 3 : 0));
		Pix scr = new Pix(ScreenFace.W, ScreenFace.H);
		ScreenFace.render(scr, m, 0);
		int colored = 0;
		for (int p : scr.px) if ((p >>> 24) == 255) colored++;
		check("tela inicial 96x171 totalmente opaca", scr.w == 96 && scr.h == 171 && colored == scr.px.length);
		String[] kinds = {"LIST", "CHAT", "CAMERA", "GALLERY", "PROFILE", "CALL", "TOGGLES", "TEXT"};
		boolean allKinds = true;
		for (String k : kinds) {
			ScreenFace.Model mk = new ScreenFace.Model();
			mk.kind = k; mk.title = "Teste"; mk.count = 5;
			mk.rows.add(new ScreenFace.Row("Alice", "ola tudo bem com voce hoje", 2, 0xFF3B82F6, 2, ""));
			mk.rows.add(new ScreenFace.Row("eu respondi uma mensagem bem longa para quebrar linha", "", 0, 0, 1, ""));
			mk.rows.add(new ScreenFace.Row("", "", 0, 0, 2, "classico_st_coracao"));
			mk.lines.add("Alice"); mk.lines.add("linha 2");
			Pix pk = new Pix(ScreenFace.W, ScreenFace.H);
			try {
				ScreenFace.render(pk, mk, 1000);
			} catch (RuntimeException ex) {
				allKinds = false;
			}
		}
		check("todas as paginas (lista, conversa, camera, galeria, perfil, chamada, ajustes, texto) renderizam sem erro", allKinds);
		check("quebra de linha respeita largura e limite de linhas", ScreenFace.wrap("aaa bbb ccc ddd eee fff ggg", 7, 2).size() == 2 && ScreenFace.wrap("x".repeat(40), 11, 2).get(0).length() == 11
			&& ScreenFace.wrap("", 11, 2).size() == 1);
		// papel de parede + efeito de look
		ScreenFace.Model mw = new ScreenFace.Model();
		mw.wallpaperLook = PhoneLooks.get("wemmbu_wall_2");
		mw.effectLook = PhoneLooks.get("wemmbu_fx");
		Pix pw1 = new Pix(96, 171), pw2 = new Pix(96, 171);
		ScreenFace.render(pw1, mw, 0);
		ScreenFace.render(pw2, mw, 1700);
		check("efeito animado muda os pixels com o tempo (e e deterministico)", !java.util.Arrays.equals(pw1.px, pw2.px));
		Pix pw3 = new Pix(96, 171);
		ScreenFace.render(pw3, mw, 0);
		check("mesmo instante = mesma imagem", java.util.Arrays.equals(pw1.px, pw3.px));
		boolean arts = true;
		for (Look l : all) {
			Pix sw = new Pix(24, 24);
			try {
				LookArt.swatch(sw, l);
			} catch (RuntimeException ex) {
				arts = false;
			}
		}
		check("miniatura de TODOS os looks desenha sem erro", arts);
		Pix st = new Pix(24, 24);
		LookArt.sticker(st, PhoneLooks.get("judelow_st_2"), 12, 12, 10);
		int stl = 0;
		for (int p : st.px) if ((p >>> 24) != 0) stl++;
		check("adesivo desenha pixels", stl > 40);

		// animacao: repouso mais escuro, abertura de app
		ScreenAnim an = new ScreenAnim();
		an.setTarget(ScreenAnim.REST);
		for (int i = 0; i < 30; i++) an.tick(0.05f, "HOME", false, i * 50L);
		check("tela em repouso fica mais escura que a ativa mas reconhecivel", near(an.brightness(), ScreenAnim.REST, 1e-4) && ScreenAnim.REST > 0.3f && ScreenAnim.REST < 0.8f);
		an.setTarget(ScreenAnim.ACTIVE);
		boolean ramp = an.tick(0.05f, "HOME", false, 2000) && an.brightness() > ScreenAnim.REST && an.brightness() < 1f;
		check("ligar a tela sobe o brilho aos poucos (animacao)", ramp);
		for (int i = 0; i < 20; i++) an.tick(0.05f, "HOME", false, 3000 + i);
		check("parado e sem efeito: nao pede redesenho", !an.tick(0.05f, "HOME", false, 5000));
		check("trocar de aplicativo reinicia a animacao de abertura", an.tick(0.016f, "CHAT:1", false, 5100) && an.openProgress() < 1f);
		for (int i = 0; i < 20; i++) an.tick(0.05f, "CHAT:1", false, 6000 + i);
		check("abertura termina", an.openProgress() >= 1f && !an.tick(0.05f, "CHAT:1", false, 8000));
		check("com efeito, redesenha no maximo ~8x/s", an.tick(0.016f, "CHAT:1", true, 9000) && !an.tick(0.016f, "CHAT:1", true, 9010) && an.tick(0.016f, "CHAT:1", true, 9200));
		Pix ap = new Pix(96, 171);
		ap.clear(0xFFFFFFFF);
		ScreenAnim off = new ScreenAnim();
		off.setTarget(0f);
		off.tick(0.1f, "HOME", false, 0);
		off.apply(ap, 0xFF000000);
		check("tela apagada = preta", (ap.px[500] & 0xFFFFFF) == 0);
		dump(scr, "home");

		// ---------------------------------------------------------------- modelo 3D v2
		boolean meshOk = true;
		for (Model md : Model.values()) {
			PhoneMesh.Built b = PhoneMesh.build(md);
			meshOk &= b.body().size() >= 30 && b.screen().length == 4;
			for (double[][] q : b.body()) {
				meshOk &= q.length == 4;
				for (double[] v : q) meshOk &= v[3] >= 0 && v[3] <= 256 && v[4] >= 0 && v[4] <= 256 && v[5] > 0 && v[5] <= 1.0001;
			}
			for (double[] v : b.screen()) meshOk &= v[3] >= 0 && v[3] <= 1 && v[4] >= 0 && v[4] <= 1;
		}
		check("4 formatos de corpo: quadros bem formados, UVs dentro do atlas, tela com UV 0..1", meshOk);
		PhoneMesh.Dim ds = PhoneMesh.dim(Model.STANDARD);
		check("tamanho: nao exagerado (largura < 0,2 bloco, altura < 0,35) e menor que o modelo antigo", ds.hx() * 2 < 0.2 && ds.hy() * 2 < 0.35 && ds.hx() < PhoneGeometry.HX && ds.hy() < PhoneGeometry.HY);
		check("modelos diferentes tem medidas diferentes", PhoneMesh.dim(Model.RUGGED).hz() > ds.hz() && PhoneMesh.dim(Model.SLIM).hz() < ds.hz() && PhoneMesh.dim(Model.BLADE).chamfer() > 0);
		PhoneMesh.Built std = PhoneMesh.build(Model.STANDARD);
		double zmin = 0, zmax = 0;
		for (double[][] q : std.body()) for (double[] v : q) { zmin = Math.min(zmin, v[2]); zmax = Math.max(zmax, v[2]); }
		check("camera traseira fica em relevo atras do corpo e a tela a frente do vidro", zmin < -ds.hz() - 0.004 && std.screen()[0][2] > ds.hz() && zmax >= ds.hz());
		check("corpo robusto tem mais quadros (protetores) e lamina tem chanfro", PhoneMesh.build(Model.RUGGED).body().size() > std.body().size() && PhoneMesh.build(Model.BLADE).body().size() > std.body().size());
		double[][] bas = PhoneMesh.basis(new double[]{0, 0, 1}, new double[]{0, 1, 0});
		check("base do celular ortonormal e destra", near(PhoneMesh.dot(bas[0], bas[1]), 0, 1e-9) && near(PhoneMesh.dot(bas[1], bas[2]), 0, 1e-9)
			&& near(bas[0][0], 1, 1e-9) && near(bas[1][1], 1, 1e-9));
		double[][] degen = PhoneMesh.basis(new double[]{0, 1, 0}, new double[]{0, 1, 0});
		check("base nao quebra olhando reto para cima", !Double.isNaN(degen[0][0]) && near(Math.sqrt(PhoneMesh.dot(degen[0], degen[0])), 1, 1e-9));
		List<double[][]> arm = PhoneMesh.arm(new double[]{-0.3, -0.5, 0.1}, new double[]{-0.15, -0.2, 0.4}, 0.05, false, new double[]{0, 1, 0});
		boolean armOk = arm.size() == 6;
		for (double[][] q : arm) for (double[] v : q) armOk &= v[3] >= 32 && v[3] <= 48 && v[4] >= 48 && v[4] <= 64;
		check("braco de primeira pessoa: 6 faces usando a regiao do braco esquerdo da pele (32,48)", armOk);

		// ---------------------------------------------------------------- off hand
		for (int yaw : new int[]{0, 90, 180, 270, 37}) {
			OffHandPose.Result r = OffHandPose.third(0, 0, 0, yaw, false, false, 1f);
			double[] f = OffHandPose.front(yaw);
			double[] eye = {f[0] * 0.10, 1.62, f[2] * 0.10};
			double[] toEye = PhoneMesh.norm(eye[0] - r.center()[0], eye[1] - r.center()[1], eye[2] - r.center()[2]);
			boolean left = true;
			// a mao esquerda do jogador fica do lado esquerdo (esquerda = frente x cima... : -(f x up))
			double[] leftDir = {f[2], 0, -f[0]};      // x positivo quando yaw = 0 (leste, esquerda de quem olha para o sul)
			left = PhoneMesh.dot(new double[]{r.hand()[0], 0, r.hand()[2]}, leftDir) > -0.01;
			double dh = Math.sqrt(Math.pow(r.hand()[0] - r.center()[0], 2) + Math.pow(r.hand()[1] - r.center()[1], 2) + Math.pow(r.hand()[2] - r.center()[2], 2));
			check("off hand (guinada " + yaw + "): celular perto da mao (<12 cm), tela voltada para os olhos (cos>0,95), mao na frente do peito, lado esquerdo",
				dh < 0.12 && PhoneMesh.dot(r.normal(), toEye) > 0.95 && PhoneMesh.dot(new double[]{r.hand()[0], 0, r.hand()[2]}, f) > 0.2 && left && r.hand()[1] > 0.8 && r.hand()[1] < 1.35);
		}
		OffHandPose.Result r0 = OffHandPose.third(0, 0, 0, 0, false, false, 0f), r1 = OffHandPose.third(0, 0, 0, 0, false, false, 1f), rh = OffHandPose.third(0, 0, 0, 0, false, false, 0.5f);
		check("animacao de levantar: mao sobe e avanca de forma continua (e=0 -> 0,5 -> 1)", r0.hand()[1] < rh.hand()[1] + 0.3 && r0.hand()[2] < rh.hand()[2] && rh.hand()[2] < r1.hand()[2]
			&& r0.hand()[1] < 0.9 && near(r0.hand()[0], 0.293, 0.02));
		OffHandPose.Result rc = OffHandPose.third(0, 0, 0, 0, true, false, 1f);
		check("agachado: mao mais baixa", rc.hand()[1] < r1.hand()[1] - 0.05);
		OffHandPose.Result ro = OffHandPose.third(10, 64, -5, 0, false, false, 1f);
		check("posicao respeita o deslocamento da entidade (relativo a camera)", near(ro.hand()[0] - 10, r1.hand()[0], 1e-9) && near(ro.hand()[1] - 64, r1.hand()[1], 1e-9));
		double[] f = {0, 0, 1}, r = {-1, 0, 0}, u = {0, 1, 0};
		OffHandPose.First fp = OffHandPose.first(f, r, u, 1f, 0, false), fp0 = OffHandPose.first(f, r, u, 0f, 0, false);
		boolean leftSide = fp.center()[0] > 0.05;   // camera olhando para +z com direita = -x: esquerda = +x
		check("1a pessoa: celular embaixo a esquerda da visao, a ~40 cm da camera, e guardado sai da tela (mais baixo)", leftSide && fp.center()[2] > 0.3 && fp.center()[2] < 0.6
			&& fp.center()[1] < 0 && fp0.center()[1] < fp.center()[1] - 0.3);
		double[] toCam = PhoneMesh.norm(-fp.center()[0], -fp.center()[1], -fp.center()[2]);
		check("1a pessoa: tela voltada para a camera", PhoneMesh.dot(fp.basis()[2], toCam) > 0.9);
		check("1a pessoa: o braco liga o ombro (fora da tela) a mao", fp.shoulder()[1] < fp.hand()[1] - 0.2 && fp.shoulder()[0] > fp.hand()[0]);
		// o braco NAO pode atravessar o corpo do celular (reclamacao do jogo: mao aparecendo dentro do aparelho)
		int worstInside = 0, samples = 0;
		for (com.celularcraft.looks.PhoneLooks.Model mm : com.celularcraft.looks.PhoneLooks.Model.values()) {
			PhoneMesh.Dim dm = PhoneMesh.dim(mm);
			for (float ee : new float[]{1f, 0.8f, 0.5f}) {
				for (double tt = 0; tt < 6; tt += 1.3) {
					for (int yawDeg = 0; yawDeg < 360; yawDeg += 60) {
						for (int pitchDeg = -60; pitchDeg <= 60; pitchDeg += 30) {
							double yw = Math.toRadians(yawDeg), pt = Math.toRadians(pitchDeg);
							double[] ff = {-Math.sin(yw) * Math.cos(pt), -Math.sin(pt), Math.cos(yw) * Math.cos(pt)};
							double[] rr = {-Math.cos(yw), 0, -Math.sin(yw)};
							double[] uu = {rr[1] * ff[2] - rr[2] * ff[1], rr[2] * ff[0] - rr[0] * ff[2], rr[0] * ff[1] - rr[1] * ff[0]};
							OffHandPose.First q = OffHandPose.first(ff, rr, uu, ee, tt, false);
							double[] upH = {uu[0] + rr[0] * 0.2, uu[1] + rr[1] * 0.2, uu[2] + rr[2] * 0.2};
							for (double[][] quad : PhoneMesh.arm(q.shoulder(), q.hand(), OffHandPose.ARM_HALF, false, upH)) {
								for (int k = 0; k < 4; k++) {
									double[] a = quad[k], b = quad[(k + 1) % 4];
									for (double w = 0; w < 1.0; w += 0.25) {
										double[] pnt = {a[0] + (b[0] - a[0]) * w - q.center()[0], a[1] + (b[1] - a[1]) * w - q.center()[1], a[2] + (b[2] - a[2]) * w - q.center()[2]};
										double lx = PhoneMesh.dot(pnt, q.basis()[0]), ly = PhoneMesh.dot(pnt, q.basis()[1]), lz = PhoneMesh.dot(pnt, q.basis()[2]);
										samples++;
										if (Math.abs(lx) < dm.hx() && Math.abs(ly) < dm.hy() && Math.abs(lz) < dm.hz() + 0.003) worstInside++;
									}
								}
							}
						}
					}
				}
			}
		}
		check("1a pessoa: nenhum ponto do braco dentro do corpo do celular (" + samples + " amostras, 4 modelos, varias poses)", worstInside == 0);
	}

	private static void dump(Pix p, String name) {
		String d = System.getProperty("dumpdir");
		if (d == null) return;
		try {
			BufferedImage bi = new BufferedImage(p.w * 4, p.h * 4, BufferedImage.TYPE_INT_ARGB);
			for (int y = 0; y < p.h * 4; y++) for (int x = 0; x < p.w * 4; x++) bi.setRGB(x, y, p.px[(y / 4) * p.w + x / 4]);
			javax.imageio.ImageIO.write(bi, "png", Path.of(d, name + ".png").toFile());
		} catch (Exception ignored) {
		}
	}
}
