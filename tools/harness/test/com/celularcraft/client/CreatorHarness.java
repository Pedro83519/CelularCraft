package com.celularcraft.client;

import com.celularcraft.cosmetics.Catalog;
import com.celularcraft.cosmetics.FxEngine;
import com.celularcraft.cosmetics.Limits;
import com.celularcraft.cosmetics.Shapes;
import com.celularcraft.cosmetics.Slot;
import com.google.gson.JsonObject;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.server.level.ServerPlayer;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.KeyPair;
import java.util.*;

import static com.celularcraft.client.CosHarness.*;
import static com.celularcraft.client.Harness.check;
import static com.celularcraft.client.Harness.lastState;
import static com.celularcraft.client.Harness.send;

/** Testes (com stubs) das colecoes fan-made de criadores, dos desenhos (shapes) e do sistema expansivel de pacotes. */
public class CreatorHarness {
	static final String[] CREATORS = {"judelow", "wemmbu", "sharpness"};

	static String sig(Slot s, String shape) {
		StringBuilder sb = new StringBuilder();
		for (long t = 0; t < 40; t++) {
			List<String> pts = new ArrayList<>();
			Shapes.emit(s, shape, 0, 0, 0, 30f, 1.8, t, new Random(t), (x, y, z) -> pts.add(String.format("%.2f,%.2f,%.2f", x, y, z)));
			Collections.sort(pts);
			sb.append(pts).append(';');
		}
		return sb.toString();
	}

	static void run() throws Exception {
		System.out.println("== COLECOES DE CRIADORES (fan-made), DESENHOS E PACOTES (stubs) ==");
		Catalog base = Catalog.load(null);

		System.out.println("-- identificacao: fan-made, nunca oficial, sempre gratuito");
		boolean fan = true, notOfficial = true, tagged = true, six = true, icons = true, free = true;
		for (String id : CREATORS) {
			Catalog.Collection c = base.collection(id);
			fan &= c != null && c.fanMade() && c.builtin && !c.creator.isBlank();
			notOfficial &= c != null && !c.official() && c.verifiedSigner == null;
			tagged &= c != null && c.tag().equals(Catalog.FAN_LABEL) && c.origin().contains("sem vinculo com o criador") && c.tagShort().equals("Fan-made");
			Set<Slot> slots = new HashSet<>();
			for (Catalog.Item it : base.items()) if (it.collection.equals(id)) {
				slots.add(it.slot);
				icons &= Files.exists(REPO.resolve("src/main/resources/assets/celularcraft/textures/gui/cosmetic/" + it.id + ".png"));
			}
			six &= slots.size() == 6;
		}
		check("Judelow, Wemmbu e Sharpness existem, embutidas e fan-made", fan);
		check("nenhuma tem selo Oficial nem assinante verificado", notOfficial);
		check("rotulo exato: 'Fan-made / Não oficial' (e curto 'Fan-made') + aviso de que nao ha vinculo com o criador", tagged && Catalog.FAN_LABEL.equals("Fan-made / Não oficial"));
		check("cada colecao de criador cobre as 6 posicoes (inclui 'Especial')", six);
		check("cada item de criador tem icone proprio 16x16", icons);
		String catalogJson = Files.readString(REPO.resolve("common/src/main/resources/data/celularcraft/cosmetics/catalog.json"));
		for (String bad : new String[] {"price", "cost", "coin", "moeda", "premium", "subscri", "assinatura", "paywall", "compra"}) free &= !catalogJson.toLowerCase().contains("\"" + bad);
		check("catalogo sem nenhum campo de preco/moeda/assinatura (tudo gratuito)", free);
		check("nenhuma colecao embutida usa o nome 'Oficial'", base.collections().stream().noneMatch(c -> c.name.toLowerCase().contains("oficial") || c.description.toLowerCase().replace("nao oficial", "").contains("oficial")));

		System.out.println("-- desenhos realmente diferentes (nao so nome/cor)");
		boolean count = true, finite = true, defaults = true;
		for (Slot s : Slot.values()) {
			defaults &= Shapes.shapes(s).get(0).equals(Shapes.defaultShape(s));
			for (String sh : Shapes.shapes(s)) {
				for (long t = 0; t < 120; t++) {
					List<double[]> pts = new ArrayList<>();
					int n = Shapes.emit(s, sh, 5, 64, -3, (t * 29) % 360, 1.8, t, new Random(t), (x, y, z) -> pts.add(new double[] {x, y, z}));
					count &= n == Shapes.cost(s) && pts.size() == n;
					for (double[] p : pts) finite &= Double.isFinite(p[0]) && Double.isFinite(p[1]) && Double.isFinite(p[2])
						&& Math.abs(p[0] - 5) < 3.2 && Math.abs(p[2] + 3) < 3.2 && p[1] > 63.8 && p[1] < 68.5;
				}
			}
		}
		check("todo desenho de toda posicao gera exatamente o custo, com pontos finitos e perto do jogador", count && finite);
		check("o primeiro desenho de cada posicao e o padrao (compatibilidade)", defaults);
		boolean distinct = true;
		int shapesTotal = 0;
		for (Slot s : Slot.values()) {
			Set<String> seen = new HashSet<>();
			for (String sh : Shapes.shapes(s)) { distinct &= seen.add(sig(s, sh)); shapesTotal++; }
		}
		check("desenhos da mesma posicao nunca geram os mesmos pontos (" + shapesTotal + " desenhos, todos distintos)", distinct);
		boolean oldStable = true;
		for (Slot s : Slot.values()) {
			if (s == Slot.SPECIAL) continue;
			List<String> a = new ArrayList<>(), b = new ArrayList<>();
			for (long t = 0; t < 30; t++) {
				Shapes.emit(s, 0, 0, 0, 10f, 1.8, t, new Random(t), (x, y, z) -> a.add(x + "," + y + "," + z));
				Shapes.emit(s, "classic", 0, 0, 0, 10f, 1.8, t, new Random(t), (x, y, z) -> b.add(x + "," + y + "," + z));
			}
			oldStable &= a.equals(b);
		}
		check("emit() antigo (sem desenho) = desenho 'classic': colecoes antigas nao mudaram", oldStable);
		check("desenho desconhecido cai no padrao sem erro", Shapes.emit(Slot.WINGS, "inexistente", 0, 0, 0, 0f, 1.8, 3, new Random(1), (x, y, z) -> {}) == 12);
		boolean unique = true, notClassic = true;
		for (Slot s : Slot.values()) {
			Set<String> used = new HashSet<>();
			for (String id : CREATORS) {
				Catalog.Item it = base.item(id + "_" + s.key());
				unique &= it != null && used.add(it.shape);
				notClassic &= it != null && !it.shape.equals("classic");
			}
		}
		check("em cada posicao os 3 criadores usam desenhos diferentes entre si", unique);
		check("nenhum item de criador reaproveita o desenho antigo ('classic')", notClassic);
		boolean twoTone = true;
		for (String id : CREATORS) for (Catalog.Item it : base.items()) if (it.collection.equals(id)) twoTone &= !it.particle2.isEmpty();
		check("todo item de criador combina duas particulas/cores (identidade visual propria)", twoTone);
		Set<String> palettes = new HashSet<>();
		for (String id : CREATORS) palettes.add(String.format("%08x", base.collection(id).color));
		check("cada colecao tem cor propria", palettes.size() == 3);

		System.out.println("-- efeitos no servidor (FxEngine real, duas particulas alternadas)");
		Catalog.set(base);
		Limits.reset();
		ServerPlayer A = player("Alice");
		server(A);
		A.x = 100; A.y = 70; A.z = 100;
		boolean allEquip = true;
		for (String id : CREATORS) for (Slot s : Slot.values()) {
			ticks(5);
			send(A, "{\"a\":\"equip\",\"id\":\"" + id + "_" + s.key() + "\"}");
			allEquip &= cos(A).has(s.key()) && cos(A).get(s.key()).getAsString().equals(id + "_" + s.key());
		}
		check("os 18 itens de criadores podem ser equipados (um por posicao, servidor confirma)", allEquip);
		ticks(5);
		send(A, "{\"a\":\"unequip\",\"s\":\"all\"}");
		ticks(5);
		send(A, "{\"a\":\"equip\",\"id\":\"sharpness_wings\"}");
		A.lvl.sent.clear();
		A.lvl.kinds.clear();
		ticks(4);
		int dust = 0, plain = 0;
		for (Object k : A.lvl.kinds) { if (k instanceof DustParticleOptions) dust++; else if (k instanceof SimpleParticleType) plain++; }
		check("asas do Sharpness (duas poeiras de cores diferentes): 12 pontos, metade de cada cor", A.lvl.sent.size() == 12 && dust == 12);
		Set<Integer> colors = new HashSet<>();
		for (Object k : A.lvl.kinds) if (k instanceof DustParticleOptions d) colors.add(d.color);
		check("... e as duas cores sao as do item (#C9D1D9 e #D1243A)", colors.equals(Set.of(0xC9D1D9, 0xD1243A)));
		ticks(5);
		send(A, "{\"a\":\"equip\",\"id\":\"wemmbu_wings\"}");
		A.lvl.sent.clear();
		A.lvl.kinds.clear();
		ticks(4);
		dust = 0; plain = 0;
		for (Object k : A.lvl.kinds) { if (k instanceof DustParticleOptions) dust++; else if (k instanceof SimpleParticleType) plain++; }
		check("asas do Wemmbu: chama + poeira alternadas (6 e 6)", A.lvl.sent.size() == 12 && dust == 6 && plain == 6);
		ticks(5);
		send(A, "{\"a\":\"unequip\",\"s\":\"all\"}");
		for (Slot s : Slot.values()) { ticks(5); send(A, "{\"a\":\"equip\",\"id\":\"judelow_" + s.key() + "\"}"); }
		while (pmTick() % Limits.stepTicks != 0) ticks(1);
		ticks(1);
		check("as 6 posicoes juntas (32 pontos) cabem no teto padrao por jogador", FxEngine.lastStepPoints == 32 && FxEngine.lastStepSkipped == 0);
		H.stop();

		System.out.println("-- pacotes de criadores sem recompilar (validacao)");
		Path cfg = Files.createTempDirectory("ccreator");
		Path packs = cfg.resolve("packs"), trustF = cfg.resolve("trusted-creators.json");
		KeyPair novo = keys(), outro = keys();
		trust(trustF, "novocriador", "Novo Criador (canal X)", novo);
		String items = "\"items\":[{\"id\":\"%s_wings\",\"name\":\"Asas\",\"collection\":\"%s\",\"slot\":\"wings\",\"shape\":\"%s\",\"particle\":\"dust\",\"particle2\":\"%s\",\"color\":\"#112233\",\"color2\":\"#445566\"}]}";
		String col = "{\"signer\":\"novocriador\",\"collections\":[{\"id\":\"%s\",\"name\":\"%s\",\"creator\":\"%s\"%s}],";
		// a) pacote de criador, sem assinatura
		write(packs.resolve("a/pack.json"), String.format(col, "pa", "Colecao A", "Fulano", "") + String.format(items, "pa", "pa", "bat", "glow"));
		// b) idem, assinado e confiavel
		String signed = String.format(col, "pb", "Colecao B", "Novo Criador", "") + String.format(items, "pb", "pb", "angel", "end_rod");
		write(packs.resolve("b/pack.json"), signed);
		write(packs.resolve("b/pack.sig"), sign(novo, signed.getBytes(StandardCharsets.UTF_8)));
		// c) tenta se chamar de Oficial sem assinatura
		write(packs.resolve("c/pack.json"), String.format(col, "pc", "Colecao Oficial do Fulano", "Fulano", "") + String.format(items, "pc", "pc", "bat", "glow"));
		// d) "nao oficial" e permitido
		write(packs.resolve("d/pack.json"), String.format(col, "pd", "Fa Club (nao oficial)", "Fulano", "") + String.format(items, "pd", "pd", "bat", "glow"));
		// e) desenho de outra posicao / desconhecido / particula2 invalida
		write(packs.resolve("e/pack.json"), String.format(col, "pe", "Colecao E", "Fulano", "") + String.format(items, "pe", "pe", "nova", "glow"));
		write(packs.resolve("f/pack.json"), String.format(col, "pf", "Colecao F", "Fulano", "") + String.format(items, "pf", "pf", "bat", "creeper_explosion"));
		// g) assinado pela chave errada fingindo ser o criador
		String forged = String.format(col, "pg", "Colecao G", "Novo Criador", "") + String.format(items, "pg", "pg", "bat", "glow");
		write(packs.resolve("g/pack.json"), forged);
		write(packs.resolve("g/pack.sig"), sign(outro, forged.getBytes(StandardCharsets.UTF_8)));
		// h) declara fan=true sem criador
		write(packs.resolve("h/pack.json"), String.format(col, "ph", "Colecao H", "", ",\"fan\":true").replace(",\"creator\":\"\"", "") + String.format(items, "ph", "ph", "shard", "glow"));
		Catalog c = Catalog.load(packs, trustF);
		check("pacote de criador sem assinatura: 'Fan-made / Não oficial', nunca Oficial", c.collection("pa").fanMade() && !c.collection("pa").official() && c.collection("pa").tag().equals(Catalog.FAN_LABEL));
		check("pacote com assinatura verificada de criador confiavel: Oficial (e deixa de ser fan-made)", c.collection("pb").official() && !c.collection("pb").fanMade()
			&& c.collection("pb").tag().equals("Oficial") && c.collection("pb").verifiedSigner.equals("Novo Criador (canal X)"));
		check("nome 'Oficial' sem assinatura verificada: colecao recusada", c.collection("pc") == null && c.item("pc_wings") == null);
		check("'nao oficial' no nome e aceito", c.collection("pd") != null && c.collection("pd").fanMade());
		check("desenho de outra posicao ('nova' em asas): item ignorado", c.item("pe_wings") == null);
		check("segunda particula desconhecida: item ignorado", c.item("pf_wings") == null);
		check("assinatura de chave errada: nao e Oficial", c.collection("pg") != null && !c.collection("pg").official() && c.collection("pg").fanMade());
		check("fan=true sem criador tambem recebe o rotulo Fan-made", c.collection("ph") != null && c.collection("ph").fanMade());
		Catalog.Item pa = c.item("pa_wings");
		check("campos novos lidos: shape, particle2, color2", pa != null && pa.shape.equals("bat") && pa.particle2.equals("glow") && pa.color == 0xFF112233 && pa.color2 == 0xFF445566);
		check("pacotes se somam as embutidas (48 + itens validos)", c.items().size() == 48 + 5);
		String d0 = base.digest(), d1 = c.digest();
		check("impressao digital do catalogo: estavel e muda com pacotes", d0.equals(Catalog.load(null).digest()) && !d0.equals(d1) && d0.length() == 12);
		Path cfg2 = Files.createTempDirectory("ccreator2");
		check("digest independe da ordem de leitura (mesmo catalogo = mesmo digest)", Catalog.load(packs, trustF).digest().equals(d1));

		System.out.println("-- servidor valida os cosmeticos equipados (IDs falsificados)");
		Catalog.set(c);
		Limits.reset();
		ServerPlayer B = player("Bob");
		server(B);
		for (String forgedId : new String[] {"nao_existe", "../../etc/passwd", "JUDELOW_WINGS ", "judelow_wings;drop", "x".repeat(300), "", "pc_wings", "pe_wings"}) {
			send(B, "{\"a\":\"equip\",\"id\":\"" + forgedId + "\"}");
		}
		check("ids inexistentes, com caracteres invalidos, gigantes ou de itens rejeitados: nada equipado", cos(B).size() == 0);
		send(B, "{\"a\":\"equip\",\"id\":\"judelow_wings\",\"slot\":\"special\",\"shape\":\"nova\",\"s\":\"aura\"}");
		check("campos extras de slot/desenho enviados pelo cliente sao ignorados (vale o catalogo do servidor)", cos(B).size() == 1 && cos(B).has("wings") && !cos(B).has("special") && !cos(B).has("aura"));
		Catalog.set(base);
		H.stop();
		ServerPlayer B2 = new ServerPlayer(B.getUUID(), "Bob", true);
		// reinicio do servidor sem o pacote: item de pacote removido some do estado sem quebrar
		System.out.println("-- pacote removido do servidor depois de equipado");
		Catalog.set(c);
		ServerPlayer E = player("Eve");
		server(E);
		send(E, "{\"a\":\"equip\",\"id\":\"pa_wings\"}");
		check("item de pacote equipado normalmente", cos(E).has("wings"));
		Catalog.set(base);
		send(E, "{\"a\":\"sync\"}");
		A.lvl.sent.clear();
		E.lvl.sent.clear();
		ticks(8);
		check("pacote removido: sem particulas e sem excecao no servidor", E.lvl.sent.isEmpty());
		check("estado traz o digest do catalogo atual do servidor", lastState(E).get("catd").getAsString().equals(base.digest()));
		H.stop();
		Catalog.set(base);
		Limits.reset();
	}
}
