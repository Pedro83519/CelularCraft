package com.celularcraft.client;

import com.celularcraft.PhoneManager;
import com.celularcraft.Protocol;
import com.celularcraft.cosmetics.Catalog;
import com.celularcraft.cosmetics.FxEngine;
import com.celularcraft.cosmetics.Limits;
import com.celularcraft.cosmetics.Shapes;
import com.celularcraft.cosmetics.Slot;
import com.google.gson.*;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.*;

import static com.celularcraft.client.Harness.*;

/** Testes (com stubs) de identidade, cosmeticos, pacotes assinados, limites e sincronizacao. Nada aqui roda no jogo real. */
public class CosHarness {
	static final Path REPO = Path.of(System.getProperty("repo", "."));
	static final PhoneManager pm = PhoneManager.I;

	static void write(Path p, String s) throws Exception {
		Files.createDirectories(p.getParent());
		Files.writeString(p, s);
	}

	static void ticks(int n) { for (int i = 0; i < n; i++) pm.tick(); }

	static JsonObject cos(ServerPlayer p) { return lastState(p).getAsJsonObject("cos"); }

	static MinecraftServer server(ServerPlayer... ps) throws Exception {
		MinecraftServer srv = new MinecraftServer(Files.createTempDirectory("ccw"));
		H.start(srv);
		for (ServerPlayer p : ps) { srv.getPlayerList().players.add(p); H.join(p); }
		return srv;
	}

	static ServerPlayer player(String name) { return new ServerPlayer(UUID.randomUUID(), name, true); }

	/** UUID de servidor offline-mode: derivado do nome, como o Minecraft faz. */
	static UUID offlineUuid(String name) { return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8)); }

	static KeyPair keys() throws Exception { return KeyPairGenerator.getInstance("Ed25519").generateKeyPair(); }

	static String sign(KeyPair k, byte[] data) throws Exception {
		Signature s = Signature.getInstance("Ed25519");
		s.initSign(k.getPrivate());
		s.update(data);
		return Base64.getEncoder().encodeToString(s.sign());
	}

	static String packJson(String signer, String colId, String itemId) {
		return "{\"signer\":\"" + signer + "\",\"collections\":[{\"id\":\"" + colId + "\",\"name\":\"Colecao " + colId + "\",\"color\":\"#112233\"}],"
			+ "\"items\":[{\"id\":\"" + itemId + "\",\"name\":\"Halo " + itemId + "\",\"collection\":\"" + colId + "\",\"slot\":\"halo\",\"particle\":\"dust\",\"color\":\"#AA5500\",\"size\":1.5}]}";
	}

	static void trust(Path file, String id, String name, KeyPair k) throws Exception {
		JsonObject c = new JsonObject();
		c.addProperty("id", id);
		c.addProperty("name", name);
		c.addProperty("publicKey", Base64.getEncoder().encodeToString(k.getPublic().getEncoded()));
		JsonArray a = new JsonArray();
		a.add(c);
		JsonObject root = new JsonObject();
		root.add("creators", a);
		write(file, root.toString());
	}

	static void run() throws Exception {
		System.out.println("== COSMETICOS / IDENTIDADE (stubs) ==");
		catalogo();
		trintaItens();
		cores();
		pacotes();
		openssl();
		limites();
		multiplayer();
		offline();
		validacao();
		geometria();
		Limits.reset();
		Catalog.set(Catalog.load(null));
	}

	// ------------------------------------------------------------------------------------------------
	static void catalogo() {
		System.out.println("-- catalogo embutido");
		Catalog base = Catalog.load(null);
		check("9 colecoes embutidas (6 genericas + 3 fan-made de criadores)", base.collections().size() == 9);
		check("48 itens (6 colecoes x 5 posicoes + 3 colecoes x 6 posicoes)", base.items().size() == 48);
		boolean icons = true, official = false, names = true, five = true;
		for (Catalog.Item it : base.items()) {
			icons &= Files.exists(REPO.resolve("src/main/resources/assets/celularcraft/textures/gui/cosmetic/" + it.id + ".png"));
			names &= !it.name.isBlank() && base.collection(it.collection) != null && it.builtin;
		}
		for (Catalog.Collection c : base.collections()) {
			official |= c.official();
			int n = 0;
			for (Catalog.Item it : base.items()) if (it.collection.equals(c.id)) n++;
			five &= n == (c.fanMade() ? 6 : 5);
		}
		check("todo item embutido tem icone .png, nome e colecao", icons && names);
		check("cada colecao generica tem 5 itens e cada fan-made 6 (1 por posicao)", five);
		check("nenhuma colecao embutida recebe selo Oficial", !official);
		check("origem das genericas: 'Original, inspirada em ...'", base.collection("neon").origin().startsWith("Original, inspirada em"));
		for (Slot s : Slot.values()) check("posicao " + s.key() + ": " + (s == Slot.SPECIAL ? 3 : 9) + " itens", base.items(s).size() == (s == Slot.SPECIAL ? 3 : 9));
		check("Slot.of: desconhecido/null = null", Slot.of("capa") == null && Slot.of(null) == null && Slot.of("wings") == Slot.WINGS);
	}

	// ------------------------------------------------------------------------------------------------
	static void trintaItens() throws Exception {
		System.out.println("-- todos os itens embutidos: equipar, ver efeito, remover");
		Catalog.set(Catalog.load(null));
		Limits.reset();
		ServerPlayer A = player("Alice");
		MinecraftServer srv = server(A);
		A.x = 100; A.y = 70; A.z = 100; A.yBodyRot = 0;
		int okEquip = 0, okFx = 0, okNear = 0, okRemove = 0;
		for (Catalog.Item it : Catalog.get().items()) {
			ticks(5);
			send(A, "{\"a\":\"equip\",\"id\":\"" + it.id + "\"}");
			boolean eq = it.id.equals(cos(A).has(it.slot.key()) ? cos(A).get(it.slot.key()).getAsString() : "");
			if (eq) okEquip++;
			A.lvl.sent.clear();
			A.lvl.kinds.clear();
			ticks(4);   // exatamente 1 passo
			if (A.lvl.sent.size() == Shapes.cost(it.slot) && !A.lvl.kinds.contains(null)) okFx++;
			boolean near = true;
			for (double[] p : A.lvl.sent) near &= Math.abs(p[0] - 100) < 2.5 && Math.abs(p[2] - 100) < 2.5 && p[1] > 69.9 && p[1] < 73.5;
			if (near && !A.lvl.sent.isEmpty()) okNear++;
			ticks(5);
			send(A, "{\"a\":\"unequip\",\"s\":\"" + it.slot.key() + "\"}");
			if (!cos(A).has(it.slot.key())) okRemove++;
		}
		check("48/48 itens podem ser equipados (servidor confirma posicao certa)", okEquip == 48);
		check("48/48 itens geram o numero esperado de particulas por passo", okFx == 48);
		check("48/48 itens emitem perto do jogador", okNear == 48);
		check("48/48 itens podem ser removidos", okRemove == 48);
		check("depois de remover tudo nao ha mais particulas", noFxAfter(A));

		// as 5 posicoes juntas
		int i = 0;
		for (Slot s : Slot.values()) {
			ticks(5);
			send(A, "{\"a\":\"equip\",\"id\":\"neon_" + s.key() + "\"}");
			i++;
		}
		check("5 posicoes equipadas ao mesmo tempo", cos(A).size() == 5);
		A.lvl.sent.clear();
		ticks(4);
		check("as 5 juntas geram 26 particulas por passo (dentro do teto padrao)", A.lvl.sent.size() == 26);
		ticks(5);
		send(A, "{\"a\":\"unequip\",\"s\":\"all\"}");
		check("'Tirar tudo' limpa as 5 posicoes", cos(A).size() == 0);
		H.stop();
	}

	static boolean noFxAfter(ServerPlayer p) {
		p.lvl.sent.clear();
		ticks(8);
		return p.lvl.sent.isEmpty();
	}

	// ------------------------------------------------------------------------------------------------
	static void cores() throws Exception {
		System.out.println("-- cores das particulas");
		Catalog.set(Catalog.load(null));
		Catalog cat = Catalog.get();
		Catalog.Item w = cat.item("aventura_wings"), o = cat.item("noite_orbit"), h = cat.item("gelo_halo");
		check("itens 'dust' do catalogo trazem cor propria no JSON", w.particle.equals("dust") && w.color == 0xFFF5B335 && o.color != cat.collection("noite").color);
		ServerPlayer A = player("Cora");
		MinecraftServer srv = server(A);
		for (String id : List.of("aventura_wings", "noite_orbit", "gelo_halo")) { ticks(5); send(A, "{\"a\":\"equip\",\"id\":\"" + id + "\"}"); }
		A.lvl.sent.clear();
		A.lvl.kinds.clear();
		ticks(4);
		int dustWings = 0, dustOrbit = 0, plain = 0, bad = 0;
		for (Object k : A.lvl.kinds) {
			if (k instanceof DustParticleOptions d) {
				if (d.color == 0xF5B335 && d.scale == 1.0f) dustWings++;
				else if (d.color == (o.color & 0xFFFFFF) && Math.abs(d.scale - 0.8f) < 1e-6) dustOrbit++;
				else bad++;
			} else plain++;
		}
		check("asas: 12 particulas 'dust' com a cor do item (sem alfa) e tamanho 1.0", dustWings == 12);
		check("orbita: 3 particulas 'dust' com a cor e o tamanho do item", dustOrbit == 3);
		check("halo 'end_rod' usa a particula comum (nao e tingida)", plain == 6 && bad == 0);
		H.stop();

		// cor e tamanho vindos de um pacote
		Path packs = Files.createTempDirectory("ccp");
		write(packs.resolve("p/pack.json"), packJson("x", "pcol", "pcol_halo"));
		Catalog c2 = Catalog.load(packs);
		Catalog.Item pi = c2.item("pcol_halo");
		check("cor/tamanho de pacote lidos (#AA5500, 1.5)", pi != null && pi.color == 0xFFAA5500 && pi.size == 1.5f);
		write(packs.resolve("q/pack.json"), "{\"collections\":[{\"id\":\"qq\",\"name\":\"Q\"}],\"items\":[{\"id\":\"qq_a\",\"name\":\"A\",\"collection\":\"qq\",\"slot\":\"halo\",\"particle\":\"dust\",\"color\":\"zzzzzz\",\"size\":99},{\"id\":\"qq_b\",\"name\":\"B\",\"collection\":\"qq\",\"slot\":\"halo\",\"particle\":\"dust\",\"size\":\"abc\"}]}");
		Catalog c3 = Catalog.load(packs);
		check("cor invalida cai na cor da colecao; tamanho e limitado a 0.5-2", c3.item("qq_a").color == c3.collection("qq").color && c3.item("qq_a").size == 2f && c3.item("qq_b").size == 1f);
	}

	// ------------------------------------------------------------------------------------------------
	static void pacotes() throws Exception {
		System.out.println("-- pacotes: 'Oficial' so com assinatura verificada");
		Path cfg = Files.createTempDirectory("cccfg");
		Path packs = cfg.resolve("packs"), trustF = cfg.resolve("trusted-creators.json");
		KeyPair fulano = keys(), atacante = keys();
		trust(trustF, "fulano", "Fulano (canal Exemplo)", fulano);

		// 1 assinado e confiavel
		String good = packJson("fulano", "boa", "boa_halo");
		write(packs.resolve("boa/pack.json"), good);
		write(packs.resolve("boa/pack.sig"), sign(fulano, good.getBytes(StandardCharsets.UTF_8)));
		// 2 sem assinatura, mas "autorizado" e declara signer
		write(packs.resolve("sem/pack.json"), packJson("fulano", "sem", "sem_halo").replace("\"name\":\"Colecao sem\"", "\"name\":\"Colecao sem\",\"authorization\":\"Autorizado pelo Fulano\",\"official\":true"));
		// 3 assinatura valida mas signer fora da lista
		String stranger = packJson("desconhecido", "desc", "desc_halo");
		write(packs.resolve("desc/pack.json"), stranger);
		write(packs.resolve("desc/pack.sig"), sign(atacante, stranger.getBytes(StandardCharsets.UTF_8)));
		// 4 pack alterado depois de assinado
		String orig = packJson("fulano", "alt", "alt_halo");
		write(packs.resolve("alt/pack.json"), orig.replace("Halo alt_halo", "Halo adulterado"));
		write(packs.resolve("alt/pack.sig"), sign(fulano, orig.getBytes(StandardCharsets.UTF_8)));
		// 5 atacante assina dizendo ser o fulano
		String fake = packJson("fulano", "fake", "fake_halo");
		write(packs.resolve("fake/pack.json"), fake);
		write(packs.resolve("fake/pack.sig"), sign(atacante, fake.getBytes(StandardCharsets.UTF_8)));
		// 6 assinatura lixo
		write(packs.resolve("lixo/pack.json"), packJson("fulano", "lixo", "lixo_halo"));
		write(packs.resolve("lixo/pack.sig"), "isto nao e base64 valido !!!");
		// 7 malformado no meio (item nao e objeto)
		write(packs.resolve("zz_quebrado/pack.json"), "{\"collections\":[{\"id\":\"qbr\",\"name\":\"Q\"}],\"items\":[1,2]}");
		write(packs.resolve("zz_json/pack.json"), "{ nao e json");

		Catalog c = Catalog.load(packs, trustF);
		check("assinado + criador na lista de confianca = Oficial", c.collection("boa").official() && c.collection("boa").origin().equals("Oficial - verificado: Fulano (canal Exemplo)") && c.collection("boa").tag().equals("Oficial"));
		check("campos 'authorization'/'official'/'signer' escritos no JSON NAO dao o selo", !c.collection("sem").official() && c.collection("sem").origin().startsWith("Personalizado"));
		check("assinatura valida de criador fora da lista de confianca = Personalizado", !c.collection("desc").official());
		check("pack.json alterado depois de assinado = Personalizado", c.collection("alt") != null && !c.collection("alt").official());
		check("assinatura de outra chave fingindo ser o criador = Personalizado", !c.collection("fake").official());
		check("pack.sig corrompido = Personalizado (sem erro)", !c.collection("lixo").official());
		check("itens de pacotes nao verificados continuam disponiveis (como Personalizado)", c.item("sem_halo") != null && c.item("fake_halo") != null);
		check("pacote malformado no meio nao deixa nada no catalogo", c.collection("qbr") == null);
		check("catalogo base intacto apos pacotes ruins", c.collection("neon") != null && !c.collection("neon").official() && c.items().size() == 48 + 6);
		Catalog none = Catalog.load(packs, null);
		check("sem lista de confianca nenhum pacote e Oficial", !none.collection("boa").official());
		Catalog bad = Files.exists(trustF) ? loadWithGarbageTrust(packs) : null;
		check("lista de confianca ilegivel = nenhum Oficial, sem excecao", bad != null && !bad.collection("boa").official());
		check("colecoes embutidas nunca sao Oficial nem Personalizado", c.collection("gelo").tag().isEmpty());

		// limites de tamanho
		Path p2 = Files.createTempDirectory("ccp2");
		StringBuilder big = new StringBuilder("{\"collections\":[{\"id\":\"gr\",\"name\":\"G\"}],\"items\":[");
		for (int i = 0; i < 260; i++) big.append(i > 0 ? "," : "").append("{\"id\":\"gr_").append(i).append("\",\"name\":\"I\",\"collection\":\"gr\",\"slot\":\"aura\",\"particle\":\"glow\"}");
		big.append("]}");
		write(p2.resolve("grande/pack.json"), big.toString());
		Catalog cg = Catalog.load(p2);
		check("pacote com mais de 200 itens: so os 200 primeiros", cg.item("gr_199") != null && cg.item("gr_200") == null);
		write(p2.resolve("enorme/pack.json"), "{\"collections\":[],\"items\":[],\"pad\":\"" + "x".repeat(Catalog.MAX_PACK_BYTES) + "\"}");
		check("pack.json acima de 256 KB e ignorado sem erro", Catalog.load(p2).items().size() == 48 + 200);
	}

	static Catalog loadWithGarbageTrust(Path packs) throws Exception {
		Path t = Files.createTempFile("trust", ".json");
		Files.writeString(t, "{ lixo");
		return Catalog.load(packs, t);
	}

	/** Reproduz EXATAMENTE os comandos documentados em docs/PACOTES.md. */
	static void openssl() throws Exception {
		System.out.println("-- pacotes: fluxo de assinatura documentado (openssl)");
		boolean has = new ProcessBuilder("sh", "-c", "openssl version >/dev/null 2>&1").start().waitFor() == 0;
		if (!has) {
			System.out.println("  SKIP openssl nao encontrado neste ambiente (nao contado como teste)");
			return;
		}
		Path d = Files.createTempDirectory("ccssl");
		Path packs = d.resolve("packs/meu"), trustF = d.resolve("trusted-creators.json");
		write(packs.resolve("pack.json"), packJson("criadorx", "ossl", "ossl_halo"));
		String sh = "cd '" + d + "' && openssl genpkey -algorithm ed25519 -out chave.pem 2>/dev/null"
			+ " && PUB=$(openssl pkey -in chave.pem -pubout -outform DER 2>/dev/null | base64 -w0)"
			+ " && openssl pkeyutl -sign -rawin -inkey chave.pem -in packs/meu/pack.json 2>/dev/null | base64 -w0 > packs/meu/pack.sig"
			+ " && printf '{\"creators\":[{\"id\":\"criadorx\",\"name\":\"Criador X\",\"publicKey\":\"%s\"}]}' \"$PUB\" > trusted-creators.json";
		int rc = new ProcessBuilder("sh", "-c", sh).inheritIO().start().waitFor();
		check("comandos openssl da documentacao executam", rc == 0 && Files.exists(trustF));
		if (rc != 0) return;
		Catalog c = Catalog.load(d.resolve("packs"), trustF);
		check("pacote assinado com openssl e aceito como Oficial pelo mod", c.collection("ossl") != null && c.collection("ossl").official());
		Files.writeString(packs.resolve("pack.json"), Files.readString(packs.resolve("pack.json")).replace("Halo ossl_halo", "Halo X"));
		check("openssl: alterar 1 byte do pack.json derruba o selo", !Catalog.load(d.resolve("packs"), trustF).collection("ossl").official());
	}

	// ------------------------------------------------------------------------------------------------
	static void limites() throws Exception {
		System.out.println("-- limites de desempenho");
		Catalog.set(Catalog.load(null));
		Limits.reset();
		// 30 jogadores agrupados, todos com as 5 posicoes
		List<ServerPlayer> ps = new ArrayList<>();
		for (int i = 0; i < 30; i++) { ServerPlayer p = player("P" + i); p.x = i * 0.5; ps.add(p); }
		MinecraftServer srv = server(ps.toArray(new ServerPlayer[0]));
		for (Slot s : Slot.values()) {
			ticks(5);
			for (ServerPlayer p : ps) send(p, "{\"a\":\"equip\",\"id\":\"neon_" + s.key() + "\"}");
		}
		boolean all5 = true;
		for (ServerPlayer p : ps) all5 &= cos(p).size() == 5;
		check("30 jogadores equiparam as 5 posicoes", all5);
		// alinhar em multiplo do passo
		while (pmTick() % Limits.stepTicks != 0) ticks(1);
		for (ServerPlayer p : ps) p.lvl.sent.clear();
		ticks(1);
		check("passo com 30x26=780 pedidos respeita o teto global (<= 300)", FxEngine.lastStepPoints <= Limits.maxPointsPerStep && FxEngine.lastStepPoints > 200);
		check("o excedente e registrado como adiado", FxEngine.lastStepSkipped > 0);
		boolean perPlayer = true;
		for (ServerPlayer p : ps) perPlayer &= p.lvl.sent.size() <= Limits.maxPointsPerPlayer;
		check("nenhum jogador passa do teto por jogador (32)", perPlayer);
		// justica: em alguns passos todos aparecem
		for (ServerPlayer p : ps) p.lvl.sent.clear();
		ticks(Limits.stepTicks * 30);
		boolean everyone = true;
		for (ServerPlayer p : ps) everyone &= !p.lvl.sent.isEmpty();
		check("rodizio: em 30 passos todos os jogadores tiveram efeitos", everyone);
		long total = 0;
		for (ServerPlayer p : ps) total += p.lvl.sent.size();
		check("total em 30 passos <= 30 x teto global", total <= 30L * Limits.maxPointsPerStep);
		H.stop();

		// teto por jogador
		ServerPlayer A = player("Solo");
		MinecraftServer s2 = server(A);
		for (Slot s : Slot.values()) { ticks(5); send(A, "{\"a\":\"equip\",\"id\":\"redstone_" + s.key() + "\"}"); }
		Limits.maxPointsPerPlayer = 14;
		while (pmTick() % Limits.stepTicks != 0) ticks(1);
		A.lvl.sent.clear();
		ticks(1);
		check("teto por jogador = 14: asas(12) + rastro(2), itens inteiros por prioridade", FxEngine.lastStepPoints == 14 && FxEngine.lastStepSkipped == 3);
		Limits.maxPointsPerPlayer = 0;
		A.lvl.sent.clear();
		ticks(Limits.stepTicks);
		check("teto 0 desliga todos os efeitos", A.lvl.sent.isEmpty());
		Limits.reset();
		Limits.stepTicks = 8;
		A.lvl.sent.clear();
		ticks(16);
		check("stepTicks=8: 2 passos em 16 ticks", A.lvl.sent.size() == 2 * 26);
		Limits.reset();

		// morto
		A.dead = true;
		A.lvl.sent.clear();
		ticks(8);
		check("jogador morto nao emite", A.lvl.sent.isEmpty());
		A.dead = false;
		H.stop();

		// config
		Path cfg = Files.createTempFile("cos", ".json");
		Files.writeString(cfg, "{\"stepTicks\":1,\"maxPointsPerPlayer\":9999,\"maxPointsPerStep\":-5}");
		Limits.load(cfg);
		check("cosmetics.json: valores fora da faixa sao corrigidos (2 / 60 / 0)", Limits.stepTicks == 2 && Limits.maxPointsPerPlayer == 60 && Limits.maxPointsPerStep == 0);
		Files.writeString(cfg, "{\"stepTicks\":6}");
		Limits.load(cfg);
		check("cosmetics.json: campos ausentes usam o padrao", Limits.stepTicks == 6 && Limits.maxPointsPerPlayer == 32 && Limits.maxPointsPerStep == 300);
		Files.writeString(cfg, "lixo {");
		Limits.load(cfg);
		check("cosmetics.json ilegivel: padrao", Limits.stepTicks == 4 && Limits.maxPointsPerStep == 300);
		Limits.load(Path.of("/nao/existe.json"));
		check("sem cosmetics.json: padrao", Limits.stepTicks == 4);
		Limits.reset();
	}

	static long pmTick() throws Exception {
		var f = PhoneManager.class.getDeclaredField("tick");
		f.setAccessible(true);
		return f.getLong(pm);
	}

	// ------------------------------------------------------------------------------------------------
	static void multiplayer() throws Exception {
		System.out.println("-- multiplayer: 2 jogadores + 1 sem o mod, reconexao");
		Catalog.set(Catalog.load(null));
		Limits.reset();
		ServerPlayer A = player("Alice"), B = player("Bob");
		ServerPlayer V = new ServerPlayer(UUID.randomUUID(), "Vanilla", false);
		MinecraftServer srv = server(A, B, V);
		A.x = 10; A.y = 64; A.z = 10;
		ticks(5);
		send(A, "{\"a\":\"equip\",\"id\":\"gelo_wings\"}");
		ticks(5);
		send(A, "{\"a\":\"equip\",\"id\":\"gelo_halo\"}");
		check("B ve na hora os 2 cosmeticos de A (sincronizado)", contact(lastState(B), A.getUUID()).getAsJsonObject("cos").size() == 2);
		check("A tambem recebe os seus (estado proprio)", cos(A).size() == 2);
		check("B sem cosmeticos: o seu 'cos' e vazio e A nao ve cos de B", cos(B).size() == 0 && !contact(lastState(A), B.getUUID()).has("cos"));
		check("jogador sem o mod nunca recebe pacote do mod", V.inbox.isEmpty());
		A.lvl.sent.clear();
		ticks(4);
		check("efeitos de A saem do servidor (nao dependem de pacote do mod de quem observa)", A.lvl.sent.size() == 18 && V.inbox.isEmpty() && B.lvl.sent.isEmpty());

		// B equipa tambem; A ve
		ticks(5);
		send(B, "{\"a\":\"equip\",\"id\":\"neon_aura\"}");
		check("A ve o que B equipou", contact(lastState(A), B.getUUID()).getAsJsonObject("cos").get("aura").getAsString().equals("neon_aura"));

		// reconexao de A
		H.leave(A);
		srv.getPlayerList().players.remove(A);
		check("A sai: B deixa de ver cosmeticos de A (offline)", !contact(lastState(B), A.getUUID()).get("on").getAsBoolean() && !contact(lastState(B), A.getUUID()).has("cos"));
		B.lvl.sent.clear();
		ServerPlayer A2 = new ServerPlayer(A.getUUID(), "Alice", true);
		A2.x = 10; A2.y = 64; A2.z = 10;
		srv.getPlayerList().players.add(A2);
		H.join(A2);
		check("A reconecta: cosmeticos continuam equipados", cos(A2).get("wings").getAsString().equals("gelo_wings") && cos(A2).get("halo").getAsString().equals("gelo_halo"));
		check("B volta a ver os cosmeticos de A", contact(lastState(B), A.getUUID()).getAsJsonObject("cos").size() == 2);
		A2.lvl.sent.clear();
		ticks(4);
		check("efeitos de A voltam a ser emitidos apos reconectar", A2.lvl.sent.size() == 18);

		// reinicio do servidor
		H.stop();
		H.start(srv);   // mesmo mundo em disco
		ServerPlayer A3 = new ServerPlayer(A.getUUID(), "Alice", true);
		srv.getPlayerList().players.clear();
		srv.getPlayerList().players.add(A3);
		H.join(A3);
		check("reiniciar o servidor (mesmo mundo): cosmeticos de A continuam salvos", cos(A3).size() == 2);
		H.stop();
	}

	static void offline() throws Exception {
		System.out.println("-- servidor offline-mode (UUID derivado do nome)");
		Catalog.set(Catalog.load(null));
		ServerPlayer A = new ServerPlayer(offlineUuid("Steve_BR"), "Steve_BR", true);
		ServerPlayer B = new ServerPlayer(offlineUuid("Alex_BR"), "Alex_BR", true);
		MinecraftServer srv = server(A, B);
		check("UUIDs offline sao versao 3 (derivados do nome) e funcionam como chave", A.getUUID().version() == 3 && !A.getUUID().equals(B.getUUID()));
		ticks(5);
		send(A, "{\"a\":\"equip\",\"id\":\"noite_halo\"}");
		check("equipar e sincronizar funcionam com UUID offline", cos(A).get("halo").getAsString().equals("noite_halo") && contact(lastState(B), A.getUUID()).getAsJsonObject("cos").has("halo"));
		ticks(5);
		String dm = com.celularcraft.CelularCraft.dmId(A.getUUID().toString(), B.getUUID().toString());
		send(A, "{\"a\":\"msg\",\"c\":\"" + dm + "\",\"t\":\"oi\"}");
		check("mensagens entre jogadores offline-mode funcionam", lastState(B).getAsJsonArray("convs").size() == 1);
		check("contato mostra o nome fornecido pelo servidor", contact(lastState(B), A.getUUID()).get("name").getAsString().equals("Steve_BR"));
		// reconectar com o mesmo nome = mesmo UUID = mesmos cosmeticos
		H.leave(A);
		srv.getPlayerList().players.remove(A);
		ServerPlayer A2 = new ServerPlayer(offlineUuid("Steve_BR"), "Steve_BR", true);
		srv.getPlayerList().players.add(A2);
		H.join(A2);
		check("mesmo nome offline => mesma identidade => cosmeticos preservados", cos(A2).has("halo"));
		// outro nome = outra identidade (regra do modo offline, nao do mod)
		ServerPlayer N = new ServerPlayer(offlineUuid("Steve_BR2"), "Steve_BR2", true);
		srv.getPlayerList().players.add(N);
		H.join(N);
		check("nome diferente => identidade nova, sem cosmeticos herdados", cos(N).size() == 0);
		boolean noMojang = true;
		try {
			for (var f : Files.walk(REPO.resolve("src")).filter(x -> x.toString().endsWith(".java")).toList()) {
				String s = Files.readString(f);
				noMojang &= !s.contains("sessionserver") && !s.contains("api.minecraftservices") && !s.contains("authserver") && !s.contains("YggdrasilAuthenticationService") && !s.contains("getAccessToken");
			}
		} catch (Exception e) { noMojang = false; }
		check("o codigo-fonte nao referencia servicos de autenticacao da Mojang/Microsoft", noMojang);
		H.stop();
	}

	// ------------------------------------------------------------------------------------------------
	static void validacao() throws Exception {
		System.out.println("-- validacao no servidor (ids invalidos, pacotes malformados)");
		Catalog.set(Catalog.load(null));
		ServerPlayer A = player("Alice");
		MinecraftServer srv = server(A);
		List<String> bad = List.of("{\"a\":\"equip\",\"id\":\"nao_existe\"}", "{\"a\":\"equip\",\"id\":\"NEON_WINGS\"}", "{\"a\":\"equip\",\"id\":\" neon_wings\"}",
			"{\"a\":\"equip\",\"id\":\"../../etc/passwd\"}", "{\"a\":\"equip\",\"id\":\"neon_wings;drop\"}", "{\"a\":\"equip\",\"id\":null}", "{\"a\":\"equip\",\"id\":123}",
			"{\"a\":\"equip\",\"id\":{\"x\":1}}", "{\"a\":\"equip\",\"id\":[\"neon_wings\"]}", "{\"a\":\"equip\",\"id\":true}", "{\"a\":\"equip\"}",
			"{\"a\":\"equip\",\"id\":\"" + "a".repeat(1500) + "\"}", "{\"a\":\"unequip\",\"s\":{\"x\":1}}", "{\"a\":\"unequip\",\"s\":null}", "{\"a\":\"unequip\",\"s\":\"capa\"}",
			"{\"a\":\"set\",\"k\":\"fx\",\"v\":{\"x\":1}}", "{\"a\":\"set\",\"k\":\"fx\",\"v\":\"talvez\"}", "[]", "\"texto\"", "nao e json");
		boolean survived = true;
		for (String b : bad) {
			ticks(5);
			try { send(A, b); } catch (Throwable t) { survived = false; System.out.println("    excecao com: " + b.substring(0, Math.min(60, b.length())) + " -> " + t); }
		}
		check("20 payloads invalidos nao lancam excecao no servidor", survived);
		check("nenhum payload invalido equipou algo", cos(A).size() == 0);
		check("estado do jogador continua consultavel apos os payloads", lastState(A) != null);
		ticks(5);
		send(A, "{\"a\":\"equip\",\"id\":\"neon_wings\",\"s\":\"halo\",\"slot\":\"halo\",\"extra\":1}");
		check("campos extras (posicao forjada) sao ignorados: o catalogo decide", cos(A).size() == 1 && cos(A).get("wings").getAsString().equals("neon_wings"));
		// taxa
		long before = A.inbox.size();
		for (int i = 0; i < 200; i++) send(A, "{\"a\":\"sync\"}");
		check("flood de 200 pacotes no mesmo tick: no maximo 30 respostas", A.inbox.size() - before <= 30);
		H.stop();
	}

	// ------------------------------------------------------------------------------------------------
	static void geometria() {
		System.out.println("-- geometria das posicoes");
		for (Slot s : Slot.values()) {
			List<double[]> pts = new ArrayList<>();
			boolean count = true;
			for (long t = 0; t < 200; t++) {
				int n = Shapes.emit(s, 0, 0, 0, (t * 17) % 360, 1.8, t, new Random(t), (x, y, z) -> pts.add(new double[]{x, y, z}));
				count &= n == Shapes.cost(s) && n <= Shapes.MAX_POINTS;
			}
			boolean ok = true;
			for (double[] p : pts) ok &= Double.isFinite(p[0]) && Double.isFinite(p[1]) && Double.isFinite(p[2]) && Math.abs(p[0]) < 2.5 && Math.abs(p[2]) < 2.5 && p[1] > -0.1 && p[1] < 3.2;
			check(s.key() + ": pontos finitos, perto do jogador, quantidade = custo", ok && count && !pts.isEmpty());
		}
		boolean behind = true, mirror = true;
		for (int yaw = 0; yaw < 360; yaw += 30) {
			List<double[]> w = new ArrayList<>();
			Shapes.emit(Slot.WINGS, 0, 0, 0, yaw, 1.8, 0, new Random(1), (x, y, z) -> w.add(new double[]{x, y, z}));
			double fx = -Math.sin(Math.toRadians(yaw)), fz = Math.cos(Math.toRadians(yaw)), rx = -Math.cos(Math.toRadians(yaw)), rz = -Math.sin(Math.toRadians(yaw));
			for (double[] p : w) behind &= p[0] * fx + p[2] * fz < 0;
			for (int i = 0; i < 6; i++) mirror &= Math.abs((w.get(i)[0] * rx + w.get(i)[2] * rz) + (w.get(i + 6)[0] * rx + w.get(i + 6)[2] * rz)) < 1e-9;
		}
		check("asas ficam atras do jogador e simetricas em qualquer rotacao (12 angulos)", behind && mirror);
		List<double[]> h = new ArrayList<>();
		Shapes.emit(Slot.HALO, 0, 0, 0, 0f, 1.8, 0, new Random(1), (x, y, z) -> h.add(new double[]{x, y, z}));
		boolean above = true;
		for (double[] p : h) above &= p[1] > 1.8;
		check("halo fica acima da cabeca", above && h.size() == 6);
		List<double[]> tr = new ArrayList<>();
		Shapes.emit(Slot.TRAIL, 0, 0, 0, 0f, 1.8, 0, new Random(1), (x, y, z) -> tr.add(new double[]{x, y, z}));
		boolean feet = true;
		for (double[] p : tr) feet &= p[1] < 0.5;
		check("rastro fica nos pes", feet);
	}
}
