package com.celularcraft.client;

import com.celularcraft.CelularCraft;
import com.celularcraft.PhoneManager;
import com.celularcraft.PhonePayloads;
import com.google.gson.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.nio.file.*;
import java.util.*;

import static com.celularcraft.client.Harness.*;

/** Testes (com stubs) de fotos, privacidade, bloqueio, perfil, compartilhar e "celular na mao" no servidor. */
public class PhotoHarness {
	static final PhoneManager pm = PhoneManager.I;

	static byte[] fakePng(int w, int h, int len) {
		byte[] d = new byte[len];
		byte[] m = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
		System.arraycopy(m, 0, d, 0, 8);
		d[16] = (byte) (w >>> 24); d[17] = (byte) (w >>> 16); d[18] = (byte) (w >>> 8); d[19] = (byte) w;
		d[20] = (byte) (h >>> 24); d[21] = (byte) (h >>> 16); d[22] = (byte) (h >>> 8); d[23] = (byte) h;
		byte[] iend = {0, 0, 0, 0, 'I', 'E', 'N', 'D', (byte) 0xAE, 0x42, 0x60, (byte) 0x82};
		System.arraycopy(iend, 0, d, len - 12, 12);
		for (int i = 24; i < len - 12; i++) d[i] = (byte) (i * 31);
		return d;
	}

	static void ticks(int n) { for (int i = 0; i < n; i++) pm.tick(); }

	/** Envia uma foto como o cliente real faz: pstart + partes de 30000 bytes. */
	static void upload(ServerPlayer p, String conv, byte[] png) {
		int n = (png.length + PhonePayloads.PHOTO_CHUNK - 1) / PhonePayloads.PHOTO_CHUNK;
		send(p, "{\"a\":\"pstart\",\"c\":\"" + conv + "\",\"n\":" + n + ",\"sz\":" + png.length + "}");
		for (int i = 0; i < n; i++) {
			int from = i * PhonePayloads.PHOTO_CHUNK, to = Math.min(png.length, from + PhonePayloads.PHOTO_CHUNK);
			pm.onPhotoChunk(p, i, Arrays.copyOfRange(png, from, to));
		}
	}

	static JsonObject lastMsg(ServerPlayer p, String conv) {
		JsonObject st = lastState(p);
		for (var e : st.getAsJsonArray("convs")) {
			JsonObject c = e.getAsJsonObject();
			if (c.get("id").getAsString().equals(conv)) {
				var ms = c.getAsJsonArray("msgs");
				return ms.size() == 0 ? null : ms.get(ms.size() - 1).getAsJsonObject();
			}
		}
		return null;
	}

	static PhonePayloads.PhotoS2C lastPhoto(ServerPlayer p) {
		PhonePayloads.PhotoS2C r = null;
		for (Object o : p.inbox) if (o instanceof PhonePayloads.PhotoS2C s) r = s;
		return r;
	}

	static List<PhonePayloads.Held> helds(ServerPlayer p) {
		List<PhonePayloads.Held> l = new ArrayList<>();
		for (Object o : p.inbox) if (o instanceof PhonePayloads.Held h) l.add(h);
		return l;
	}

	static void run() throws Exception {
		System.out.println("== 3.1 SERVIDOR: fotos, privacidade, perfil, compartilhar, celular na mao (stubs) ==");
		Path world = Files.createTempDirectory("ccph");
		MinecraftServer srv = new MinecraftServer(world);
		ServerPlayer A = new ServerPlayer(UUID.randomUUID(), "Alice", true), B = new ServerPlayer(UUID.randomUUID(), "Bob", true);
		ServerPlayer C = new ServerPlayer(UUID.randomUUID(), "Carol", true), V = new ServerPlayer(UUID.randomUUID(), "Vanilla", false);
		pm.onServerStart(srv);
		for (ServerPlayer p : List.of(A, B, C, V)) { srv.getPlayerList().players.add(p); pm.onJoin(p); }
		String dm = CelularCraft.dmId(A.getUUID().toString(), B.getUUID().toString());
		byte[] png = fakePng(320, 180, 70000);   // 3 partes

		System.out.println("-- privacidade de fotos");
		ticks(1);
		upload(A, dm, png);
		check("padrao (so quem ja conversou): foto de A para B recusada antes de B escrever", lastMsg(B, dm) == null && A.notices.stream().anyMatch(s -> s.contains("so recebe fotos de quem ja conversou")));
		check("nenhum arquivo foi criado", !Files.exists(world.resolve("celularcraft/photos")) || Files.list(world.resolve("celularcraft/photos")).count() == 0);
		send(B, "{\"a\":\"msg\",\"c\":\"" + dm + "\",\"t\":\"oi Alice\"}");
		ticks(200);
		upload(A, dm, png);
		JsonObject m = lastMsg(B, dm);
		check("depois que B escreveu, a foto e entregue (mensagem com 'ph')", m != null && m.has("ph") && m.get("ph").getAsString().matches("[a-f0-9]{16}"));
		String id = m.get("ph").getAsString();
		check("foto salva no servidor, byte a byte", Arrays.equals(Files.readAllBytes(world.resolve("celularcraft/photos/" + id + ".png")), png));
		check("A tambem ve a mensagem de foto; B foi notificado", lastMsg(A, dm).has("ph") && B.notices.stream().anyMatch(s -> s.contains("[foto]")));

		System.out.println("-- download so para quem participa");
		B.inbox.clear();
		send(B, "{\"a\":\"pget\",\"id\":\"" + id + "\"}");
		check("B baixa a foto inteira e igual", lastPhoto(B) != null && Arrays.equals(lastPhoto(B).data(), png) && lastPhoto(B).id().equals(id));
		send(C, "{\"a\":\"pget\",\"id\":\"" + id + "\"}");
		check("C (de fora da conversa) NAO consegue baixar", lastPhoto(C) == null);
		for (String bad : List.of("../../data", "..\\..\\x", "ABCDEF0123456789", "0123456789abcde", "0123456789abcdef0", "")) send(B, "{\"a\":\"pget\",\"id\":\"" + bad + "\"}");
		check("ids invalidos / tentativa de path traversal nao devolvem nada novo", B.inbox.stream().filter(o -> o instanceof PhonePayloads.PhotoS2C).count() == 1);
		ticks(25);   // nova janela de 1 s
		B.inbox.clear();
		for (int i = 0; i < 10; i++) send(B, "{\"a\":\"pget\",\"id\":\"" + id + "\"}");
		check("limite de downloads: no maximo 4 por segundo", B.inbox.stream().filter(o -> o instanceof PhonePayloads.PhotoS2C).count() == 4);
		V.inbox.clear();
		send(V, "{\"a\":\"pget\",\"id\":\"" + id + "\"}");
		check("jogador sem a conversa/mod nao recebe a foto", lastPhoto(V) == null);

		System.out.println("-- limites e validacao do envio");
		long before = Files.list(world.resolve("celularcraft/photos")).count();
		upload(A, dm, png);
		check("2a foto logo em seguida: recusada (intervalo de 10 s)", A.notices.stream().anyMatch(s -> s.contains("Aguarde")) && Files.list(world.resolve("celularcraft/photos")).count() == before);
		ticks(200);
		String grp = null;
		send(A, "{\"a\":\"grp\",\"n\":\"Grupo\",\"m\":[\"" + B.getUUID() + "\",\"" + C.getUUID() + "\"]}");
		for (var e : lastState(A).getAsJsonArray("convs")) if (e.getAsJsonObject().get("group").getAsBoolean()) grp = e.getAsJsonObject().get("id").getAsString();
		upload(A, grp, png);
		check("foto em grupo: recusada (so conversas privadas)", A.notices.stream().anyMatch(s -> s.contains("conversas privadas")));
		ticks(200);
		send(A, "{\"a\":\"pstart\",\"c\":\"" + dm + "\",\"n\":9,\"sz\":250000}");
		pm.onPhotoChunk(A, 0, new byte[30000]);
		check("tamanho acima de 200 KB: recusado", A.notices.stream().anyMatch(s -> s.contains("grande demais")));
		ticks(200);
		send(A, "{\"a\":\"pstart\",\"c\":\"" + dm + "\",\"n\":5,\"sz\":70000}");
		check("n inconsistente com o tamanho: recusado", A.notices.stream().filter(s -> s.contains("grande demais")).count() >= 2);
		ticks(200);
		for (var bad : List.of(new int[] {640, 641}, new int[] {5, 5}, new int[] {0, 100})) {
			long cnt = Files.list(world.resolve("celularcraft/photos")).count();
			upload(A, dm, fakePng(bad[0], bad[1], 5000));
			check("PNG com lados " + bad[0] + "x" + bad[1] + " fora de 16..640: nenhuma foto criada", Files.list(world.resolve("celularcraft/photos")).count() == cnt);
			ticks(200);
		}
		byte[] noIend = fakePng(100, 100, 5000);
		noIend[4990] = 1;
		long cnt0 = Files.list(world.resolve("celularcraft/photos")).count();
		upload(A, dm, noIend);
		check("arquivo sem fim de PNG valido (IEND): recusado", Files.list(world.resolve("celularcraft/photos")).count() == cnt0);
		ticks(200);
		upload(A, dm, new byte[5000]);
		check("bytes quaisquer (nao PNG): recusado", Files.list(world.resolve("celularcraft/photos")).count() == cnt0);
		ticks(200);
		// partes fora de ordem / tamanho errado
		send(A, "{\"a\":\"pstart\",\"c\":\"" + dm + "\",\"n\":3,\"sz\":70000}");
		pm.onPhotoChunk(A, 1, new byte[30000]);
		pm.onPhotoChunk(A, 0, new byte[30000]);
		check("parte fora de ordem cancela o envio (as seguintes sao ignoradas)", Files.list(world.resolve("celularcraft/photos")).count() == cnt0);
		ticks(200);
		send(A, "{\"a\":\"pstart\",\"c\":\"" + dm + "\",\"n\":3,\"sz\":70000}");
		pm.onPhotoChunk(A, 0, new byte[1000]);
		check("parte intermediaria menor que 30000: cancelado", Files.list(world.resolve("celularcraft/photos")).count() == cnt0);
		pm.onPhotoChunk(A, 0, new byte[30000]);
		pm.onPhotoChunk(A, 1, new byte[30000]);
		pm.onPhotoChunk(A, 2, new byte[10000]);
		check("depois de cancelado, partes soltas nao criam foto", Files.list(world.resolve("celularcraft/photos")).count() == cnt0);
		pm.onPhotoChunk(C, 0, new byte[100]);
		pm.onPhotoChunk(C, 5, new byte[100]);
		check("parte de jogador sem envio aberto e ignorada (nada criado, sem aviso)", Files.list(world.resolve("celularcraft/photos")).count() == cnt0 && C.notices.isEmpty());
		ticks(200);
		send(A, "{\"a\":\"pstart\",\"c\":\"" + dm + "\",\"n\":3,\"sz\":70000}");
		pm.onPhotoChunk(A, 0, new byte[30000]);
		ticks(700);
		pm.onPhotoChunk(A, 1, new byte[30000]);
		pm.onPhotoChunk(A, 2, new byte[10000]);
		check("envio que passa de 30 s expira", Files.list(world.resolve("celularcraft/photos")).count() == cnt0);

		System.out.println("-- politica de quem pode enviar, bloqueio");
		ticks(200);
		send(B, "{\"a\":\"set\",\"k\":\"photos\",\"v\":2}");
		long c1 = Files.list(world.resolve("celularcraft/photos")).count();
		upload(A, dm, png);
		check("B escolhe 'ninguem': foto recusada", A.notices.stream().anyMatch(s -> s.contains("nao recebe fotos")) && Files.list(world.resolve("celularcraft/photos")).count() == c1);
		send(B, "{\"a\":\"set\",\"k\":\"photos\",\"v\":0}");
		ticks(200);
		upload(A, dm, png);
		check("B escolhe 'todos': foto entregue", Files.list(world.resolve("celularcraft/photos")).count() == c1 + 1);
		send(B, "{\"a\":\"set\",\"k\":\"photos\",\"v\":7}");
		check("valor invalido da politica e limitado a 0..2", lastState(B).getAsJsonObject("settings").get("photos").getAsInt() == 2);
		send(B, "{\"a\":\"set\",\"k\":\"photos\",\"v\":0}");
		send(B, "{\"a\":\"block\",\"id\":\"" + A.getUUID() + "\"}");
		check("B bloqueia A (aparece no estado de B)", contact(lastState(B), A.getUUID()).get("blk").getAsBoolean());
		ticks(200);
		long c2 = Files.list(world.resolve("celularcraft/photos")).count();
		upload(A, dm, png);
		check("bloqueado: foto nao entregue", Files.list(world.resolve("celularcraft/photos")).count() == c2);
		int msgsB = lastState(B).getAsJsonArray("convs").get(0).getAsJsonObject().getAsJsonArray("msgs").size();
		send(A, "{\"a\":\"msg\",\"c\":\"" + dm + "\",\"t\":\"oi de novo\"}");
		check("bloqueado: mensagem nao entregue e A e avisado", A.notices.stream().anyMatch(s -> s.contains("Mensagem nao entregue"))
			&& lastState(B).getAsJsonArray("convs").get(0).getAsJsonObject().getAsJsonArray("msgs").size() == msgsB);
		send(A, "{\"a\":\"call\",\"to\":\"" + B.getUUID() + "\",\"v\":false}");
		check("bloqueado: ligacao nao completa", A.notices.stream().anyMatch(s -> s.contains("Nao foi possivel ligar")) && lastState(B).get("call") == null);
		send(A, "{\"a\":\"loc\",\"c\":\"" + dm + "\"}");
		check("bloqueado: localizacao nao entregue", A.notices.stream().filter(s -> s.contains("Mensagem nao entregue")).count() >= 2);
		send(B, "{\"a\":\"block\",\"id\":\"" + B.getUUID() + "\"}");
		check("nao da para bloquear a si mesmo", lastState(B).getAsJsonObject("settings").getAsJsonArray("blocked").size() == 1);
		send(B, "{\"a\":\"block\",\"id\":\"" + A.getUUID() + "\"}");
		check("desbloquear volta ao normal", !contact(lastState(B), A.getUUID()).get("blk").getAsBoolean());
		ticks(10);
		send(A, "{\"a\":\"msg\",\"c\":\"" + dm + "\",\"t\":\"voltei\"}");
		check("depois de desbloquear a mensagem chega", lastMsg(B, dm).get("t").getAsString().equals("voltei"));

		System.out.println("-- apagar foto / limpeza");
		ticks(200);
		upload(A, dm, png);
		String id2 = lastMsg(B, dm).get("ph").getAsString();
		send(B, "{\"a\":\"pdel\",\"id\":\"" + id2 + "\"}");
		check("quem recebeu NAO apaga a foto de outro", Files.exists(world.resolve("celularcraft/photos/" + id2 + ".png")));
		send(A, "{\"a\":\"pdel\",\"id\":\"" + id2 + "\"}");
		check("o remetente apaga para todos: arquivo some e a mensagem vira '[foto apagada]'", !Files.exists(world.resolve("celularcraft/photos/" + id2 + ".png"))
			&& lastMsg(B, dm).get("t").getAsString().equals("[foto apagada]") && !lastMsg(B, dm).has("ph"));
		B.inbox.clear();
		send(B, "{\"a\":\"pget\",\"id\":\"" + id2 + "\"}");
		check("foto apagada nao pode mais ser baixada", lastPhoto(B) == null);
		// limpeza ao estourar o historico (150 mensagens)
		ticks(200);
		upload(A, dm, png);
		String id3 = lastMsg(B, dm).get("ph").getAsString();
		for (int i = 0; i < 155; i++) { ticks(1); send(A, "{\"a\":\"msg\",\"c\":\"" + dm + "\",\"t\":\"m" + i + "\"}"); }
		check("foto antiga some do disco quando sai do historico (150 mensagens)", !Files.exists(world.resolve("celularcraft/photos/" + id3 + ".png")));

		System.out.println("-- cota por jogador");
		MinecraftServer s2 = new MinecraftServer(Files.createTempDirectory("ccq"));
		pm.onServerStop(srv);
		ServerPlayer Q = new ServerPlayer(UUID.randomUUID(), "Quota", true), R = new ServerPlayer(UUID.randomUUID(), "Rec", true);
		pm.onServerStart(s2);
		for (ServerPlayer p : List.of(Q, R)) { s2.getPlayerList().players.add(p); pm.onJoin(p); }
		String dq = CelularCraft.dmId(Q.getUUID().toString(), R.getUUID().toString());
		send(R, "{\"a\":\"set\",\"k\":\"photos\",\"v\":0}");
		int ok = 0;
		for (int i = 0; i < 45; i++) {
			ticks(200);
			long b4 = Files.exists(s2.getWorldPath(null).resolve("celularcraft/photos")) ? Files.list(s2.getWorldPath(null).resolve("celularcraft/photos")).count() : 0;
			upload(Q, dq, fakePng(64, 64, 2000));
			long af = Files.exists(s2.getWorldPath(null).resolve("celularcraft/photos")) ? Files.list(s2.getWorldPath(null).resolve("celularcraft/photos")).count() : 0;
			if (af > b4) ok++;
		}
		check("cota: no maximo 40 fotos por jogador no servidor", ok == 40 && Q.notices.stream().anyMatch(s -> s.contains("Limite de fotos")));

		System.out.println("-- persistencia");
		pm.onServerStop(s2);
		pm.onServerStart(s2);
		R.inbox.clear();
		pm.onJoin(R);
		String pid = null;
		for (var e : lastState(R).getAsJsonArray("convs")) for (var mm : e.getAsJsonObject().getAsJsonArray("msgs")) if (mm.getAsJsonObject().has("ph")) pid = mm.getAsJsonObject().get("ph").getAsString();
		send(R, "{\"a\":\"pget\",\"id\":\"" + pid + "\"}");
		check("apos reiniciar o servidor a foto continua disponivel", pid != null && lastPhoto(R) != null);
		pm.onServerStop(s2);

		profile();
		held();
	}

	static void profile() throws Exception {
		System.out.println("-- perfil, localizacao, cartao");
		MinecraftServer srv = new MinecraftServer(Files.createTempDirectory("ccpf"));
		ServerPlayer A = new ServerPlayer(UUID.randomUUID(), "Alice", true), B = new ServerPlayer(UUID.randomUUID(), "Bob", true);
		pm.onServerStart(srv);
		for (ServerPlayer p : List.of(A, B)) { srv.getPlayerList().players.add(p); pm.onJoin(p); }
		String dm = CelularCraft.dmId(A.getUUID().toString(), B.getUUID().toString());
		send(A, "{\"a\":\"profile\",\"bio\":\"  ola\\u0000  mundo\\n\\u00a7cvermelho   " + "x".repeat(80) + "\",\"banner\":99}");
		JsonObject sa = lastState(A).getAsJsonObject("settings");
		String bio = sa.get("bio").getAsString();
		check("bio saneada: sem controle nem formatacao, espacos normalizados, <= 40", bio.length() <= 40 && bio.startsWith("ola mundo") && !bio.contains("§") && !bio.contains("\n") && !bio.contains("  "));
		check("banner limitado a 0..7", sa.get("banner").getAsInt() == 7);
		check("B ve a frase e a cor de A nos contatos", contact(lastState(B), A.getUUID()).get("bio").getAsString().equals(bio) && contact(lastState(B), A.getUUID()).get("ban").getAsInt() == 7);
		send(A, "{\"a\":\"profile\",\"bio\":{\"x\":1},\"banner\":\"abc\"}");
		check("perfil com tipos errados nao quebra nem altera", lastState(A).getAsJsonObject("settings").get("bio").getAsString().equals(bio));
		A.x = 12.7; A.y = 64; A.z = -30.2;
		send(A, "{\"a\":\"loc\",\"c\":\"" + dm + "\",\"x\":999,\"y\":999,\"z\":999,\"t\":\"falso\"}");
		JsonObject lm = PhotoHarness.lastMsg(B, dm);
		check("localizacao usa a posicao do SERVIDOR (campos do cliente ignorados)", lm.get("t").getAsString().equals("Meu local: 12 64 -31") && lm.get("k").getAsString().equals("loc"));
		send(A, "{\"a\":\"loc\",\"c\":\"" + dm + "\"}");
		check("localizacao repetida em seguida e limitada (2 s)", B.notices.stream().filter(s -> s.contains("Mensagem de Alice: Meu local")).count() == 1);
		ticks(45);
		send(A, "{\"a\":\"card\",\"c\":\"" + dm + "\"}");
		JsonObject cm = lastMsg(B, dm);
		check("cartao de perfil: texto vindo do servidor (nome real + frase)", cm.get("k").getAsString().equals("prof") && cm.get("t").getAsString().equals("Perfil de Alice: " + bio));
		ServerPlayer X = new ServerPlayer(UUID.randomUUID(), "Xis", true);
		srv.getPlayerList().players.add(X);
		pm.onJoin(X);
		send(X, "{\"a\":\"loc\",\"c\":\"" + dm + "\"}");
		send(X, "{\"a\":\"card\",\"c\":\"" + dm + "\"}");
		check("quem nao participa da conversa nao consegue compartilhar nela", lastMsg(B, dm).get("k").getAsString().equals("prof") && lastMsg(B, dm).get("t").getAsString().startsWith("Perfil de Alice"));
		pm.onServerStop(srv);
	}

	static void held() throws Exception {
		System.out.println("-- celular na mao (sincronizacao)");
		MinecraftServer srv = new MinecraftServer(Files.createTempDirectory("cchd"));
		ServerPlayer A = new ServerPlayer(UUID.randomUUID(), "Alice", true), B = new ServerPlayer(UUID.randomUUID(), "Bob", true);
		ServerPlayer V = new ServerPlayer(UUID.randomUUID(), "Vanilla", false);
		pm.onServerStart(srv);
		for (ServerPlayer p : List.of(A, B, V)) { srv.getPlayerList().players.add(p); pm.onJoin(p); }
		send(A, "{\"a\":\"hold\",\"v\":true}");
		check("B (com o mod) recebe que A sacou o celular", helds(B).size() == 1 && helds(B).get(0).id().equals(A.getUUID().toString()) && helds(B).get(0).on());
		check("A nao recebe o proprio aviso; jogador sem o mod nao recebe nada", helds(A).isEmpty() && V.inbox.isEmpty());
		send(A, "{\"a\":\"hold\",\"v\":true}");
		check("sacar de novo nao repete o aviso", helds(B).size() == 1);
		ServerPlayer C = new ServerPlayer(UUID.randomUUID(), "Carol", true);
		srv.getPlayerList().players.add(C);
		pm.onJoin(C);
		check("quem entra depois recebe a lista de quem esta com o celular", helds(C).size() == 1 && helds(C).get(0).on());
		send(A, "{\"a\":\"hold\",\"v\":false}");
		check("guardar avisa todos os modados", !helds(B).get(1).on() && helds(C).size() == 2);
		send(A, "{\"a\":\"hold\",\"v\":true}");
		pm.onLeave(A);
		srv.getPlayerList().players.remove(A);
		check("sair do jogo com o celular na mao avisa que foi guardado", !helds(B).get(helds(B).size() - 1).on());
		int antes = helds(C).size();
		send(B, "{\"a\":\"hold\",\"v\":\"sim\"}");
		send(B, "{\"a\":\"hold\",\"v\":{\"x\":1}}");
		send(B, "{\"a\":\"hold\",\"v\":null}");
		check("valores invalidos de 'hold' equivalem a guardar e nao geram avisos", helds(C).size() == antes);
		pm.onServerStop(srv);
	}
}
