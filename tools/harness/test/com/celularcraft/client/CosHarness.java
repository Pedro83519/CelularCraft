package com.celularcraft.client;

import com.celularcraft.PhoneManager;
import com.celularcraft.looks.PhoneLooks;
import com.google.gson.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

import static com.celularcraft.client.Harness.*;

/**
 * 3.3.0 (rev4): identidade, multiplayer, reconexao e validacao do servidor (com stubs). Os testes dos efeitos de particulas dos
 * cosmeticos foram removidos junto com o recurso. Nada aqui roda no jogo real.
 */
public class CosHarness {
	static final Path REPO = Path.of(System.getProperty("repo", "."));
	static final PhoneManager pm = PhoneManager.I;

	static void ticks(int n) { for (int i = 0; i < n; i++) pm.tick(); }

	static MinecraftServer server(ServerPlayer... ps) throws Exception {
		MinecraftServer srv = new MinecraftServer(Files.createTempDirectory("ccw"));
		H.start(srv);
		for (ServerPlayer p : ps) { srv.getPlayerList().players.add(p); H.join(p); }
		return srv;
	}

	static ServerPlayer player(String name) { return new ServerPlayer(UUID.randomUUID(), name, true); }

	/** UUID de servidor offline-mode: derivado do nome, como o Minecraft faz. */
	static UUID offlineUuid(String name) { return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8)); }

	static void run() throws Exception {
		System.out.println("== IDENTIDADE / MULTIPLAYER / VALIDACAO (stubs) ==");
		multiplayer();
		offline();
		validacao();
		removido();
	}

	// ------------------------------------------------------------------------------------------------
	static void multiplayer() throws Exception {
		System.out.println("-- multiplayer: 2 jogadores + 1 sem o mod, reconexao");
		ServerPlayer A = player("Alice"), B = player("Bob");
		ServerPlayer V = new ServerPlayer(UUID.randomUUID(), "Vanilla", false);
		MinecraftServer srv = server(A, B, V);
		ticks(5);
		String dm = com.celularcraft.CelularCraft.dmId(A.getUUID().toString(), B.getUUID().toString());
		send(A, "{\"a\":\"msg\",\"c\":\"" + dm + "\",\"t\":\"oi Bob\"}");
		check("B recebe a conversa de A", lastState(B).getAsJsonArray("convs").size() == 1);
		check("jogador sem o mod nunca recebe pacote do mod", V.inbox.isEmpty());
		H.leave(A);
		srv.getPlayerList().players.remove(A);
		check("A sai: B ve A offline", !contact(lastState(B), A.getUUID()).get("on").getAsBoolean());
		ServerPlayer A2 = new ServerPlayer(A.getUUID(), "Alice", true);
		srv.getPlayerList().players.add(A2);
		H.join(A2);
		check("A reconecta: a conversa continua", lastState(A2).getAsJsonArray("convs").size() == 1);
		H.stop();
		H.start(srv);   // mesmo mundo em disco
		ServerPlayer A3 = new ServerPlayer(A.getUUID(), "Alice", true);
		srv.getPlayerList().players.clear();
		srv.getPlayerList().players.add(A3);
		H.join(A3);
		check("reiniciar o servidor (mesmo mundo): a conversa continua salva", lastState(A3).getAsJsonArray("convs").size() == 1);
		H.stop();
	}

	static void offline() throws Exception {
		System.out.println("-- servidor offline-mode (UUID derivado do nome)");
		ServerPlayer A = new ServerPlayer(offlineUuid("Steve_BR"), "Steve_BR", true);
		ServerPlayer B = new ServerPlayer(offlineUuid("Alex_BR"), "Alex_BR", true);
		MinecraftServer srv = server(A, B);
		check("UUIDs offline sao versao 3 (derivados do nome) e funcionam como chave", A.getUUID().version() == 3 && !A.getUUID().equals(B.getUUID()));
		ticks(5);
		String dm = com.celularcraft.CelularCraft.dmId(A.getUUID().toString(), B.getUUID().toString());
		send(A, "{\"a\":\"msg\",\"c\":\"" + dm + "\",\"t\":\"oi\"}");
		check("mensagens entre jogadores offline-mode funcionam", lastState(B).getAsJsonArray("convs").size() == 1);
		check("contato mostra o nome fornecido pelo servidor", contact(lastState(B), A.getUUID()).get("name").getAsString().equals("Steve_BR"));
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

	static void validacao() throws Exception {
		System.out.println("-- validacao no servidor (payloads invalidos, flood)");
		ServerPlayer A = player("Alice");
		server(A);
		List<String> bad = List.of("{\"a\":\"msg\",\"c\":null,\"t\":null}", "{\"a\":\"msg\",\"c\":123,\"t\":{\"x\":1}}", "{\"a\":\"msg\"}",
			"{\"a\":\"hold\",\"v\":{\"x\":1},\"look\":[1]}", "{\"a\":\"hold\",\"v\":true,\"look\":\"" + "a".repeat(1500) + "\"}",
			"{\"a\":\"set\",\"k\":\"theme\",\"v\":{\"x\":1}}", "{\"a\":\"set\",\"k\":\"theme\",\"v\":\"talvez\"}",
			"{\"a\":\"equip\",\"id\":\"neon_wings\"}", "{\"a\":\"unequip\",\"s\":\"all\"}",   // recursos removidos: ignorados sem erro
			"[]", "\"texto\"", "nao e json");
		boolean survived = true;
		for (String b : bad) {
			ticks(5);
			try { send(A, b); } catch (Throwable t) { survived = false; System.out.println("    excecao com: " + b.substring(0, Math.min(60, b.length())) + " -> " + t); }
		}
		check(bad.size() + " payloads invalidos nao lancam excecao no servidor", survived);
		check("estado do jogador continua consultavel apos os payloads", lastState(A) != null);
		long before = A.inbox.size();
		for (int i = 0; i < 200; i++) send(A, "{\"a\":\"sync\"}");
		check("flood de 200 pacotes no mesmo tick: no maximo 30 respostas", A.inbox.size() - before <= 30);
		H.stop();
	}

	static void removido() throws Exception {
		System.out.println("-- particulas dos cosmeticos removidas");
		ServerPlayer A = player("Alice");
		server(A);
		ticks(10);
		send(A, "{\"a\":\"equip\",\"id\":\"gelo_wings\"}");
		ticks(10);
		JsonObject st = lastState(A);
		check("o estado nao tem mais 'cos' nem 'catd'", !st.has("cos") && !st.has("catd"));
		check("o jogador (stub) nao recebe nenhuma particula do servidor", A.lvl.sent.isEmpty());
		check("o catalogo de looks (capas/modelos) continua carregado", PhoneLooks.all().size() >= 40);
		boolean noClasses = !Files.exists(REPO.resolve("common/src/main/java/com/celularcraft/cosmetics"))
			&& !Files.exists(REPO.resolve("src/client/java/com/celularcraft/client/LocalFx.java"));
		check("classes do motor de particulas apagadas do repositorio", noClasses);
		H.stop();
	}
}
