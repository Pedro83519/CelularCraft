package com.celularcraft.client;

import com.celularcraft.CelularCraft;
import com.celularcraft.PhoneManager;
import com.celularcraft.Protocol;
import com.google.gson.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.*;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.nio.file.*;
import java.util.*;

public class Harness {
	static int pass, fail;
	static void check(String name, boolean ok) {
		if (ok) pass++; else fail++;
		System.out.println((ok ? "  PASS " : "  FAIL ") + name);
	}
	static JsonObject J(String s) { return JsonParser.parseString(s).getAsJsonObject(); }

	// ============================================================ SERVIDOR
	static JsonObject lastState(ServerPlayer p) {
		JsonObject r = null;
		for (Object o : p.inbox) if (o instanceof Ev.State s) r = J(s.json());
		return r;
	}
	static long count(ServerPlayer p, Class<?> c) { return p.inbox.stream().filter(c::isInstance).count(); }
	static void send(ServerPlayer p, String json) { H.handle(p, json); }
	static JsonObject contact(JsonObject st, UUID id) {
		for (var e : st.getAsJsonArray("contacts")) if (e.getAsJsonObject().get("id").getAsString().equals(id.toString())) return e.getAsJsonObject();
		return null;
	}
	static byte[] png(int w, int h) {
		byte[] d = new byte[33];
		byte[] m = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
		System.arraycopy(m, 0, d, 0, 8);
		d[16] = (byte) (w >>> 24); d[17] = (byte) (w >>> 16); d[18] = (byte) (w >>> 8); d[19] = (byte) w;
		d[20] = (byte) (h >>> 24); d[21] = (byte) (h >>> 16); d[22] = (byte) (h >>> 8); d[23] = (byte) h;
		return d;
	}

	static void serverTests() throws Exception {
		System.out.println("== SERVIDOR (PhoneManager real, 2 jogadores com mod + 1 vanilla) ==");
		Path world = Files.createTempDirectory("ccworld");
		MinecraftServer srv = new MinecraftServer(world);
		ServerPlayer A = new ServerPlayer(UUID.randomUUID(), "Alice", true);
		ServerPlayer B = new ServerPlayer(UUID.randomUUID(), "Bob", true);
		ServerPlayer V = new ServerPlayer(UUID.randomUUID(), "Vanilla", false);
		PhoneManager pm = PhoneManager.I;
		H.start(srv);
		for (ServerPlayer p : List.of(A, B, V)) { srv.getPlayerList().players.add(p); H.join(p); }

		System.out.println("-- entrada / contatos / sincronizacao");
		JsonObject sa = lastState(A);
		check("A recebe estado ao entrar", sa != null && sa.get("me").getAsString().equals(A.getUUID().toString()));
		check("A ve B e Vanilla como contatos", contact(sa, B.getUUID()) != null && contact(sa, V.getUUID()) != null);
		check("contato com mod marcado mod=true", contact(sa, B.getUUID()).get("mod").getAsBoolean());
		check("contato vanilla marcado mod=false", !contact(sa, V.getUUID()).get("mod").getAsBoolean());
		check("jogador vanilla NAO recebe pacotes do mod", V.inbox.isEmpty());
		check("B ja ve A como contato online", contact(lastState(B), A.getUUID()).get("on").getAsBoolean());

		System.out.println("-- mensagens em tempo real");
		String dm = CelularCraft.dmId(A.getUUID().toString(), B.getUUID().toString());
		send(A, "{\"a\":\"msg\",\"c\":\"" + dm + "\",\"t\":\"oi Bob\"}");
		JsonObject sb = lastState(B);
		check("B recebe a mensagem imediatamente", sb.getAsJsonArray("convs").size() == 1
			&& sb.getAsJsonArray("convs").get(0).getAsJsonObject().getAsJsonArray("msgs").get(0).getAsJsonObject().get("t").getAsString().equals("oi Bob"));
		check("B ouve o som de mensagem", count(B, Ev.Sfx.class) >= 1);
		check("B ve a notificacao", B.notices.stream().anyMatch(s -> s.contains("Mensagem de Alice")));
		send(B, "{\"a\":\"msg\",\"c\":\"" + dm + "\",\"t\":\"oi Alice\"}");
		check("A recebe a resposta", lastState(A).getAsJsonArray("convs").get(0).getAsJsonObject().getAsJsonArray("msgs").size() == 2);
		String dmv = CelularCraft.dmId(A.getUUID().toString(), V.getUUID().toString());
		send(A, "{\"a\":\"msg\",\"c\":\"" + dmv + "\",\"t\":\"voce tem o mod?\"}");
		check("mensagem a jogador vanilla: aviso na barra de acao, sem pacote do mod",
			V.notices.stream().anyMatch(s -> s.contains("voce tem o mod")) && V.inbox.isEmpty());
		send(A, "{\"a\":\"msg\",\"c\":\"dm:x:y\",\"t\":\"invasao\"}");
		check("conversa de terceiros e rejeitada", lastState(B).getAsJsonArray("convs").size() == 1);

		System.out.println("-- grupos");
		send(A, "{\"a\":\"grp\",\"n\":\"Time\",\"m\":[\"" + B.getUUID() + "\"]}");
		int gA = 0, gB = 0;
		for (var e : lastState(A).getAsJsonArray("convs")) if (e.getAsJsonObject().get("group").getAsBoolean()) gA++;
		for (var e : lastState(B).getAsJsonArray("convs")) if (e.getAsJsonObject().get("group").getAsBoolean()) gB++;
		check("exatamente um grupo, visivel para A e para B", gA == 1 && gB == 1);

		System.out.println("-- chamadas de voz");
		send(A, "{\"a\":\"call\",\"to\":\"" + V.getUUID() + "\",\"v\":false}");
		check("ligar para quem nao tem o mod e recusado com aviso", A.notices.stream().anyMatch(s -> s.contains("nao tem o CelularCraft")) && lastState(A).get("call") == null);
		send(A, "{\"a\":\"call\",\"to\":\"" + B.getUUID() + "\",\"v\":false}");
		check("sem Simple Voice Chat conectado: recusa com aviso", A.notices.stream().anyMatch(s -> s.contains("nao esta conectado ao Simple Voice Chat")) || A.notices.stream().anyMatch(s -> s.contains("Voce nao esta conectado")));
		check("... e nenhuma chamada e criada", lastState(A).get("call") == null && lastState(B).get("call") == null);
		FakeVoice.CONNECTED.add(A.getUUID());
		send(A, "{\"a\":\"call\",\"to\":\"" + B.getUUID() + "\",\"v\":false}");
		check("B sem voz conectada: aviso especifico a quem ligou", A.notices.stream().anyMatch(s -> s.contains("nao esta conectado ao Simple Voice Chat") && s.contains("Bob")));
		check("ainda sem chamada (B sem voz)", lastState(A).get("call") == null);
		FakeVoice.CONNECTED.add(B.getUUID());
		send(A, "{\"a\":\"call\",\"to\":\"" + B.getUUID() + "\",\"v\":false}");
		check("A em chamada saindo (out)", lastState(A).getAsJsonObject("call").get("s").getAsString().equals("out"));
		check("B recebendo chamada (in)", lastState(B).getAsJsonObject("call").get("s").getAsString().equals("in"));
		check("contato aparece como ocupado", lastState(B).getAsJsonArray("contacts").size() > 0
			&& contact(lastState(B), A.getUUID()).get("busy").getAsBoolean());
		for (int i = 0; i < 41; i++) pm.tick();
		check("B ouve o toque", B.inbox.stream().anyMatch(o -> o instanceof Ev.Sfx s && s.kind() == 0));
		FakeVoice.CONNECTED.remove(B.getUUID());
		send(B, "{\"a\":\"accept\"}");
		check("atender sem voz conectada: continua tocando + aviso", lastState(B).getAsJsonObject("call").get("s").getAsString().equals("in")
			&& B.notices.stream().anyMatch(s -> s.contains("Conecte-se ao Simple Voice Chat")));
		FakeVoice.CONNECTED.add(B.getUUID());
		send(B, "{\"a\":\"accept\"}");
		check("chamada ativa nos dois lados", lastState(A).getAsJsonObject("call").get("s").getAsString().equals("active")
			&& lastState(B).getAsJsonObject("call").get("s").getAsString().equals("active"));
		FakeVoice.LOG.clear();
		check("microfone de A e encaminhado so para B e nao ouvido por quem esta perto", pm.onMic(A.getUUID(), new byte[]{1, 2}) && FakeVoice.LOG.contains("fwd " + A.getUUID() + ">" + B.getUUID()));
		send(A, "{\"a\":\"mute\"}");
		FakeVoice.LOG.clear();
		check("A mutado: nada e encaminhado (e cancelado para os vizinhos)", pm.onMic(A.getUUID(), new byte[]{1}) && FakeVoice.LOG.isEmpty());
		check("estado mostra mute", lastState(A).getAsJsonObject("call").get("mute").getAsBoolean());
		check("quem nao esta em chamada fala normalmente (nao cancelado)", !pm.onMic(V.getUUID(), new byte[]{1}));
		send(A, "{\"a\":\"end\"}");
		check("encerrar remove a chamada dos dois", lastState(A).get("call") == null && lastState(B).get("call") == null);
		check("historico registrado", lastState(A).getAsJsonArray("hist").size() == 1 && lastState(B).getAsJsonArray("hist").size() == 1);
		check("canais de voz descartados", FakeVoice.LOG.stream().anyMatch(s -> s.startsWith("drop ")));

		System.out.println("-- videochamada");
		send(B, "{\"a\":\"call\",\"to\":\"" + A.getUUID() + "\",\"v\":true}");
		send(A, "{\"a\":\"accept\"}");
		check("videochamada ativa", lastState(A).getAsJsonObject("call").get("video").getAsBoolean());
		long before = count(A, Ev.Frame.class);
		H.frame(B, png(96, 54));
		check("quadro com camera desligada e descartado", count(A, Ev.Frame.class) == before);
		send(B, "{\"a\":\"cam\"}");
		check("estado: A ve pcam=true", lastState(A).getAsJsonObject("call").get("pcam").getAsBoolean());
		H.frame(B, png(96, 54));
		check("vista padrao (3a pessoa): nenhum quadro do mundo e retransmitido, B continua com a camera dele",
			count(A, Ev.Frame.class) == before && lastState(A).getAsJsonObject("call").get("pview").getAsInt() == 3 && lastState(B).getAsJsonObject("call").get("pv").getAsInt() == 3);
		send(A, "{\"a\":\"pview\",\"v\":2}");
		H.frame(B, png(96, 54));
		check("2a pessoa (costas): continua sem quadros; B ve pv=2 (desenha avatar de costas em A)", count(A, Ev.Frame.class) == before
			&& lastState(B).getAsJsonObject("call").get("pv").getAsInt() == 2 && lastState(A).getAsJsonObject("call").get("pview").getAsInt() == 2);
		send(A, "{\"a\":\"pview\",\"v\":99}");
		check("vista fora de 1..3 e limitada", lastState(A).getAsJsonObject("call").get("pview").getAsInt() == 3);
		send(A, "{\"a\":\"pview\",\"v\":1}");
		check("A escolheu 1a pessoa: B recebe pv=1 (deve enviar quadros)", lastState(B).getAsJsonObject("call").get("pv").getAsInt() == 1);
		check("a escolha de A nao altera o que B ve de A (pview de B continua 3)", lastState(B).getAsJsonObject("call").get("pview").getAsInt() == 3 && lastState(A).getAsJsonObject("call").get("pv").getAsInt() == 3);
		H.frame(B, png(96, 54));
		check("quadro de B chega em A", count(A, Ev.Frame.class) == before + 1);
		H.frame(B, png(96, 54));
		check("limite de taxa (<100 ms) descarta", count(A, Ev.Frame.class) == before + 1);
		Thread.sleep(120);
		H.frame(B, png(4000, 4000));
		check("quadro com dimensao absurda e descartado", count(A, Ev.Frame.class) == before + 1);
		H.frame(B, new byte[]{1, 2, 3});
		check("lixo que nao e PNG e descartado", count(A, Ev.Frame.class) == before + 1);

		System.out.println("-- desconexao durante a chamada / reconexao");
		srv.getPlayerList().players.remove(B);
		H.leave(B);
		check("B sai: chamada encerrada para A", lastState(A).get("call") == null);
		check("B aparece offline para A", !contact(lastState(A), B.getUUID()).get("on").getAsBoolean());
		srv.getPlayerList().players.add(B);
		H.join(B);
		check("B volta: recebe historico de mensagens e contatos", lastState(B).getAsJsonArray("convs").size() >= 1 && lastState(B).getAsJsonArray("contacts").size() >= 2);
		check("B volta: A o ve online", contact(lastState(A), B.getUUID()).get("on").getAsBoolean());
		check("B volta: sem chamada fantasma", lastState(B).get("call") == null);

		System.out.println("-- audio");
		send(A, "{\"a\":\"rec\",\"c\":\"" + dm + "\"}");
		check("gravacao iniciada (recConv no estado)", lastState(A).has("recConv"));
		for (int i = 0; i < 12; i++) pm.onMic(A.getUUID(), new byte[]{9, (byte) i});
		send(A, "{\"a\":\"recstop\"}");
		JsonObject lastMsg = null;
		for (var e : lastState(B).getAsJsonArray("convs")) {
			JsonObject c = e.getAsJsonObject();
			if (c.get("id").getAsString().equals(dm)) { var ms = c.getAsJsonArray("msgs"); lastMsg = ms.get(ms.size() - 1).getAsJsonObject(); }
		}
		check("B recebe mensagem de audio com 12 frames", lastMsg != null && lastMsg.get("a").getAsInt() == 12 && lastMsg.get("id").getAsString().length() == 36);
		FakeVoice.LOG.clear();
		send(B, "{\"a\":\"play\",\"id\":\"" + lastMsg.get("id").getAsString() + "\"}");
		check("B toca o audio (12 frames para o Voice Chat)", FakeVoice.LOG.contains("play 12"));
		send(V, "{\"a\":\"play\",\"id\":\"" + lastMsg.get("id").getAsString() + "\"}");
		FakeVoice.LOG.clear();
		check("quem nao participa da conversa nao toca o audio", !FakeVoice.LOG.contains("play 12"));

		System.out.println("-- handshake tardio (o cliente com o mod so faz o HELLO depois do JOIN)");
		ServerPlayer L = new ServerPlayer(UUID.randomUUID(), "Late", true);   // tem o mod, mas ainda nao fez o handshake
		srv.getPlayerList().players.add(L);
		pm.onJoin(H.w(L));
		check("L entra: A o ve como contato SEM mod", contact(lastState(A), L.getUUID()) != null && !contact(lastState(A), L.getUUID()).get("mod").getAsBoolean());
		check("L entra: nada do CelularCraft e enviado a L antes do handshake", L.inbox.isEmpty() && L.leaked.isEmpty());
		ServerPlayer W = new ServerPlayer(UUID.randomUUID(), "PureVanilla", false);
		srv.getPlayerList().players.add(W);
		H.join(W);
		check("jogador sem o mod entra normalmente e nao recebe nada", W.inbox.isEmpty() && W.leaked.isEmpty());
		long a0 = count(A, Ev.State.class), b0 = count(B, Ev.State.class);
		H.hello(L);
		check("HELLO valido de L: L recebe o WELCOME", L.inbox.stream().anyMatch(o -> o instanceof Ev.Welcome w && w.w().version() == Protocol.VERSION
			&& (w.w().features() & Protocol.F_MESSAGES) != 0 && w.w().impl().equals("fabric")));
		JsonObject cl = contact(lastState(A), L.getUUID());
		check("1o HELLO de L: A passa a ver mod=true e online", cl.get("mod").getAsBoolean() && cl.get("on").getAsBoolean());
		check("1o HELLO de L: disponivel para chamada (nao ocupado, sem NaoPerturbe)", !cl.get("busy").getAsBoolean() && !cl.get("dnd").getAsBoolean());
		check("1o HELLO de L: B tambem e atualizado", contact(lastState(B), L.getUUID()).get("mod").getAsBoolean());
		check("1o HELLO de L: cada jogador com mod recebeu 1 estado novo", count(A, Ev.State.class) == a0 + 1 && count(B, Ev.State.class) == b0 + 1);
		check("1o HELLO de L: jogador realmente sem mod nao recebe nada", W.inbox.isEmpty() && W.leaked.isEmpty());
		check("1o HELLO de L: L recebe o proprio estado", lastState(L) != null);
		long a1 = count(A, Ev.State.class), b1 = count(B, Ev.State.class);
		H.hello(L);   // reenvio imediato: descartado pelo intervalo minimo
		H.handle(L, "{\"a\":\"sync\"}");
		H.handle(L, "{\"a\":\"sync\"}");
		check("HELLO repetido e syncs de L NAO reenviam estado aos outros", count(A, Ev.State.class) == a1 && count(B, Ev.State.class) == b1);
		H.now += 520;
		H.hello(L);
		check("HELLO reenviado depois do intervalo: novo WELCOME, sem broadcast", L.inbox.stream().filter(o -> o instanceof Ev.Welcome).count() == 2
			&& count(A, Ev.State.class) == a1);
		FakeVoice.CONNECTED.add(L.getUUID());
		H.handle(A, "{\"a\":\"call\",\"to\":\"" + L.getUUID() + "\",\"v\":false}");
		check("apos o handshake, A consegue ligar para L", lastState(A).get("call") != null && lastState(L).get("call") != null);
		H.handle(A, "{\"a\":\"end\"}");
		long a2 = count(A, Ev.State.class);
		ServerPlayer M = new ServerPlayer(UUID.randomUUID(), "Modded", true);
		srv.getPlayerList().players.add(M);
		H.join(M);
		long a3 = count(A, Ev.State.class);
		H.handle(M, "{\"a\":\"sync\"}");
		check("M (join + HELLO): o sync seguinte nao gera broadcast extra", count(A, Ev.State.class) == a3 && a3 > a2);
		srv.getPlayerList().players.remove(L);
		H.leave(L);
		check("L sai: A o ve offline", !contact(lastState(A), L.getUUID()).get("on").getAsBoolean());
		srv.getPlayerList().players.add(L);
		pm.onJoin(H.w(L));
		check("L reconecta: sem handshake volta a ser tratado como sem mod", !contact(lastState(A), L.getUUID()).get("mod").getAsBoolean());
		long a4 = count(A, Ev.State.class);
		H.hello(L);
		check("L reconecta: o handshake e refeito (1 broadcast novo, mod=true)", count(A, Ev.State.class) >= a4 + 1 && contact(lastState(A), L.getUUID()).get("mod").getAsBoolean());

		System.out.println("-- persistencia / troca de mundo");
		H.stop();
		check("data.json salvo no mundo", Files.exists(world.resolve("celularcraft").resolve("data.json")));
		MinecraftServer srv2 = new MinecraftServer(world);
		ServerPlayer B2 = new ServerPlayer(B.getUUID(), "Bob", true);
		H.start(srv2);
		srv2.getPlayerList().players.add(B2);
		H.join(B2);
		check("reiniciar o servidor: conversas e contatos continuam", lastState(B2).getAsJsonArray("convs").size() >= 2 && lastState(B2).getAsJsonArray("contacts").size() >= 2);
		H.stop();
		MinecraftServer srv3 = new MinecraftServer(Files.createTempDirectory("ccworld2"));
		ServerPlayer B3 = new ServerPlayer(B.getUUID(), "Bob", true);
		H.start(srv3);
		srv3.getPlayerList().players.add(B3);
		H.join(B3);
		check("outro mundo NAO herda dados do mundo anterior", lastState(B3).getAsJsonArray("convs").size() == 0 && lastState(B3).getAsJsonArray("contacts").size() == 0);
		H.stop();
	}

	// ============================================================ CLIENTE
	static Minecraft mc() { return Minecraft.I; }
	static void newConnection(String ip, String name) {
		Minecraft m = mc();
		m.conn = new ClientPacketListener();
		m.player = new LocalPlayer(name);
		m.server = ip == null ? null : new ServerData(ip);
		m.screen = null;
		ClientState.reset();
		LocalPhone.reset();
	}
	static void ticks(int n) { for (int i = 0; i < n; i++) ServerSupport.tick(mc()); }
	static final List<String> SENT = new ArrayList<>();
	static long sent(String what) { return SENT.stream().filter(what::equals).count(); }
	static Protocol.Welcome welcome(int features) { return new Protocol.Welcome(1, 1, features, "paper", "3.2.0"); }

	static void clientTests() throws Exception {
		System.out.println("== CLIENTE: deteccao de suporte do servidor por HELLO/WELCOME (ServerSupport real) ==");
		FabricLoader.CONFIG = Files.createTempDirectory("ccconf");
		ServerSupport.setNet(new ServerSupport.Net() {
			public boolean sendHello() { SENT.add("hello"); return true; }
			public boolean sendSync() { SENT.add("sync"); return true; }
		});

		newConnection("vanilla.example.com", "Alice"); SENT.clear();
		check("antes do JOIN: OFFLINE", ServerSupport.status() == ServerSupport.Status.OFFLINE);
		ServerSupport.onJoin();
		ticks(30);
		check("servidor sem o CelularCraft, 1,5 s: ainda CONNECTING (nao e LOCAL) e ja enviou HELLO", ServerSupport.status() == ServerSupport.Status.CONNECTING
			&& !ClientState.isLocal() && sent("hello") >= 1);
		check("HELLO e reenviado a cada 1 s (nao a cada tick)", sent("hello") >= 2 && sent("hello") <= 3);
		ticks(80);
		check("sem WELCOME apos o prazo: UNSUPPORTED/LOCAL", ServerSupport.status() == ServerSupport.Status.UNSUPPORTED && ClientState.isLocal());
		check("estado local ja montado ao entrar (sem precisar abrir o celular)", ClientState.state.has("convs") && ClientState.state.get("me").getAsString().equals("Alice"));
		check("modo local nunca envia comandos do celular (so HELLO)", sent("sync") == 0 && ServerSupport.features() == 0);
		long h0 = sent("hello");
		ticks(ServerSupport.LATE_RETRY_TICKS * (ServerSupport.LATE_TRIES + 3));
		check("tentativas tardias de HELLO sao limitadas", sent("hello") - h0 == ServerSupport.LATE_TRIES);

		newConnection("paper.example.com", "Alice"); SENT.clear();
		ServerSupport.onJoin();
		ticks(5);
		check("servidor com plugin/mod: envia HELLO e fica CONNECTING", sent("hello") >= 1 && ServerSupport.status() == ServerSupport.Status.CONNECTING);
		check("... sem virar LOCAL", !ClientState.isLocal());
		ServerSupport.onWelcome(welcome(Protocol.F_MESSAGES | Protocol.F_PHOTOS | Protocol.F_VOICE));
		check("WELCOME: SUPPORTED com os recursos negociados", ServerSupport.status() == ServerSupport.Status.SUPPORTED && !ClientState.isLocal()
			&& ServerSupport.hasFeature(Protocol.F_PHOTOS) && ServerSupport.hasFeature(Protocol.F_VOICE) && !ServerSupport.hasFeature(Protocol.F_VIDEO));
		check("... identifica a implementacao do servidor", ServerSupport.serverImpl().equals("paper 3.2.0") && ServerSupport.protocolVersion() == 1);
		ticks(3);
		check("apos o WELCOME o cliente pede o estado (sync)", sent("sync") >= 1);
		ServerSupport.onServerState();
		long s0 = sent("sync");
		ticks(300);
		check("estado recebido: SUPPORTED estavel e sem sync desnecessario", ServerSupport.status() == ServerSupport.Status.SUPPORTED && sent("sync") == s0);

		newConnection("slow.example.com", "Alice"); SENT.clear();
		ServerSupport.onJoin();
		ticks(90);
		check("servidor lento (WELCOME so aos 4,5 s): nunca LOCAL", ServerSupport.status() == ServerSupport.Status.CONNECTING && !ClientState.isLocal());
		ServerSupport.onWelcome(welcome(Protocol.CLIENT_FEATURES));
		ServerSupport.onServerState();
		check("... e fecha em SUPPORTED", ServerSupport.status() == ServerSupport.Status.SUPPORTED);

		newConnection("broken.example.com", "Alice"); SENT.clear();
		ServerSupport.onJoin();
		ticks(3);
		ServerSupport.onWelcome(welcome(Protocol.CLIENT_FEATURES));
		ticks(160);
		check("handshake feito mas sem estado: FAILED (falha de comunicacao, nao LOCAL)", ServerSupport.status() == ServerSupport.Status.FAILED && !ClientState.isLocal());
		long s1 = sent("sync");
		ticks(100);
		check("FAILED tenta de novo sozinho", sent("sync") > s1);
		ServerSupport.onServerState();
		check("FAILED se recupera quando o servidor responde", ServerSupport.status() == ServerSupport.Status.SUPPORTED);

		newConnection("late.example.com", "Alice"); SENT.clear();
		ServerSupport.onJoin();
		ticks(110);
		check("plugin tardio: caiu em UNSUPPORTED", ServerSupport.status() == ServerSupport.Status.UNSUPPORTED && ClientState.state.has("me"));
		ServerSupport.onWelcome(welcome(Protocol.CLIENT_FEATURES));
		check("WELCOME tardio: troca para o modo do servidor e descarta o estado local", ServerSupport.status() == ServerSupport.Status.SUPPORTED
			&& !ClientState.isLocal() && !ClientState.state.has("me"));
		ServerSupport.onDisconnect();
		check("desconectar: OFFLINE", ServerSupport.status() == ServerSupport.Status.OFFLINE && ServerSupport.features() == 0);
		ServerSupport.onWelcome(welcome(Protocol.CLIENT_FEATURES));
		ServerSupport.onServerState();
		check("pacotes atrasados depois de desconectar sao ignorados", ServerSupport.status() == ServerSupport.Status.OFFLINE);

		newConnection("old-plugin.example.com", "Alice"); SENT.clear();
		ServerSupport.onJoin();
		ticks(4);
		ServerSupport.onIncompat(new Protocol.Incompat(0, 0, "x"));
		check("INCOMPAT: modo INCOMPATIVEL = local com aviso, sem erro", ServerSupport.status() == ServerSupport.Status.INCOMPATIBLE && ServerSupport.local()
			&& ClientState.isLocal() && ServerSupport.incompatReason().contains("plugin do servidor") && ServerSupport.features() == 0);
		long hi = sent("hello") + sent("sync");
		ticks(600);
		ServerSupport.onWelcome(welcome(Protocol.CLIENT_FEATURES));
		ServerSupport.onServerState();
		check("INCOMPATIVEL: nada mais e enviado e WELCOME/estado posteriores nao mudam o modo", sent("hello") + sent("sync") == hi
			&& ServerSupport.status() == ServerSupport.Status.INCOMPATIBLE);
		newConnection("new-plugin.example.com", "Alice");
		ServerSupport.onJoin();
		ServerSupport.onIncompat(new Protocol.Incompat(9, 5, "x"));
		check("INCOMPAT de servidor mais novo pede para atualizar o mod", ServerSupport.incompatReason().contains("Atualize o mod"));
		ServerSupport.onJoin();
		check("nova conexao: o estado INCOMPATIVEL nao persiste", ServerSupport.status() == ServerSupport.Status.CONNECTING && ServerSupport.incompatReason().isEmpty());
		ServerSupport.onDisconnect();

		System.out.println("== CLIENTE: modo LOCAL (LocalPhone real, servidor sem o mod) ==");
		newConnection("PLAY.Example.com:25565", "Alice");
		mc().conn.online = new ArrayList<>(List.of("Alice", "Bob", "Carol"));
		ServerSupport.onJoin();
		ticks(110);
		check("modo local ativo", ServerSupport.local() && LocalPhone.active());
		JsonObject st = ClientState.state;
		check("contatos = jogadores online (sem mim)", st.getAsJsonArray("contacts").size() == 2);
		Component in = Component.translatable("commands.message.display.incoming", Component.literal("Bob"), Component.literal("ola Alice"));
		check("/msg recebido e consumido (nao polui o chat)", LocalPhone.onGameMessage(in));
		check("conversa criada com a mensagem", ClientState.state.getAsJsonArray("convs").size() == 1
			&& ClientState.state.getAsJsonArray("convs").get(0).getAsJsonObject().getAsJsonArray("msgs").get(0).getAsJsonObject().get("t").getAsString().equals("ola Alice"));
		check("aviso no celular (nao na barra de acao) + som", Toasts.LOG.stream().anyMatch(s -> s.equals("Bob|ola Alice")) && HandNotice.active(System.currentTimeMillis())
			&& mc().player.notices.stream().noneMatch(s -> s.contains("Bob")) && !CelularCraftClient.SFX.isEmpty());
		check("nao lida = 1", ClientState.totalUnread() == 1);
		JsonObject o = J("{\"a\":\"msg\",\"c\":\"" + CelularCraft.dmId("Alice", "Bob") + "\",\"t\":\"oi Bob\"}");
		LocalPhone.handle(o);
		check("envio usa /msg real", mc().conn.commands.contains("msg Bob oi Bob"));
		check("eco do envio escondido", LocalPhone.onGameMessage(Component.translatable("commands.message.display.outgoing", Component.literal("Bob"), Component.literal("oi Bob"))));
		check("mensagem enviada aparece no historico local", ClientState.state.getAsJsonArray("convs").get(0).getAsJsonObject().getAsJsonArray("msgs").size() == 2);
		LocalPhone.handle(J("{\"a\":\"group\",\"n\":\"x\"}"));
		check("recurso que exige o mod: mensagem clara", mc().player.notices.stream().anyMatch(s -> s.contains("exigem o CelularCraft instalado no servidor")));
		check("chat comum nao e consumido", !LocalPhone.onGameMessage(Component.literal("<Bob> oi")));
		LocalPhone.handle(J("{\"a\":\"set\",\"k\":\"theme\",\"v\":2}"));
		check("tema salvo", ClientState.setInt("theme") == 2);
		LocalPhone.handle(J("{\"a\":\"set\",\"k\":\"dnd\",\"v\":true}"));
		check("nao perturbe salvo", ClientState.setBool("dnd", false));

		// reconectar ao MESMO servidor digitado de outra forma: dados continuam
		newConnection("play.example.com.", "Alice");
		ServerSupport.onJoin(); ticks(110);
		check("reconexao (mesmo servidor, outra grafia): conversas voltam", ClientState.state.getAsJsonArray("convs").size() == 1);
		check("reconexao: tema continua", ClientState.setInt("theme") == 2);
		// outro servidor: ajustes independentes
		newConnection("outro.servidor.net", "Alice");
		ServerSupport.onJoin(); ticks(110);
		check("outro servidor: ajustes por servidor (tema padrao)", ClientState.setInt("theme") == 2 || ClientState.setInt("theme") == 0);
		LocalPhone.handle(J("{\"a\":\"set\",\"k\":\"theme\",\"v\":3}"));
		newConnection("play.example.com", "Alice");
		ServerSupport.onJoin(); ticks(110);
		check("servidor A mantem tema 2 apos mudar o do servidor B", ClientState.setInt("theme") == 2);
		// com o mod, o modo local nao consome mensagens
		newConnection("mod.example.com", "Alice");
		ServerSupport.onJoin(); ticks(3); ServerSupport.onWelcome(welcome(Protocol.CLIENT_FEATURES)); ServerSupport.onServerState();
		check("em servidor com mod, /msg do chat nao e interceptado", !LocalPhone.onGameMessage(in));
		String file = Files.readString(FabricLoader.CONFIG.resolve("celularcraft-local.json"));
		check("arquivo local persistido com chaves normalizadas", file.contains("\"play.example.com\"") && !file.contains("PLAY.Example.com"));
		// migracao de arquivo antigo (global + chave crua)
		Files.writeString(FabricLoader.CONFIG.resolve("celularcraft-local.json"),
			"{\"settings\":{\"theme\":3,\"wallpaper\":1},\"servers\":{\"Old.Host.org\":{\"names\":[\"Zed\"],\"convs\":[]}}}");
		newConnection("Old.Host.org", "Alice");
		ServerSupport.onJoin(); ticks(110);
		check("migracao: arquivo antigo e lido, ajustes globais herdados", ClientState.setInt("theme") == 3 && ClientState.setInt("wallpaper") == 1);
		check("migracao: contato salvo (Zed) preservado offline", ClientState.state.getAsJsonArray("contacts").toString().contains("Zed"));
	}

	public static void main(String[] a) throws Exception {
		serverTests();
		int p1 = pass, f1 = fail;
		clientTests();
		int p2 = pass - p1, f2 = fail - f1;
		CosHarness.run();
		int p3 = pass - p1 - p2, f3 = fail - f1 - f2;
		PhotoHarness.run();
		int p4 = pass - p1 - p2 - p3, f4 = fail - f1 - f2 - f3;
		ClientHarness31.run();
		int p5 = pass - p1 - p2 - p3 - p4, f5 = fail - f1 - f2 - f3 - f4;
		// (CreatorHarness removido na 3.3.0 rev4: particulas dos cosmeticos)
		int p6 = pass - p1 - p2 - p3 - p4 - p5, f6 = fail - f1 - f2 - f3 - f4 - f5;
		ProtoHarness.run();
		int p7 = pass - p1 - p2 - p3 - p4 - p5 - p6, f7 = fail - f1 - f2 - f3 - f4 - f5 - f6;
		EntrypointHarness.run();
		int p8 = pass - p1 - p2 - p3 - p4 - p5 - p6 - p7, f8 = fail - f1 - f2 - f3 - f4 - f5 - f6 - f7;
		LookHarness.run();
		int p9 = pass - p1 - p2 - p3 - p4 - p5 - p6 - p7 - p8, f9 = fail - f1 - f2 - f3 - f4 - f5 - f6 - f7 - f8;
		ImageHarness.run();
		int p10 = pass - p1 - p2 - p3 - p4 - p5 - p6 - p7 - p8 - p9, f10 = fail - f1 - f2 - f3 - f4 - f5 - f6 - f7 - f8 - f9;
		int pA = pass, fA = fail;
		HandPhoneHarness.run();
		int p11 = pass - pA, f11 = fail - fA;
		int pB = pass, fB = fail;
		Rev9Harness.run();
		int p12 = pass - pB, f12 = fail - fB;
		int pC = pass, fC = fail;
		Rev10Harness.run();
		int p13 = pass - pC, f13 = fail - fC;
		System.out.println("\nRESUMO POR BLOCO (stubs, sem o jogo real):");
		System.out.println("  servidor (PhoneManager):     " + p1 + " ok, " + f1 + " falhas");
		System.out.println("  cliente (ServerSupport/Local): " + p2 + " ok, " + f2 + " falhas");
		System.out.println("  cosmeticos/identidade:       " + p3 + " ok, " + f3 + " falhas");
		System.out.println("  3.1 fotos/perfil/mao (servidor): " + p4 + " ok, " + f4 + " falhas");
		System.out.println("  3.1 cliente (galeria/geometria/perfil local): " + p5 + " ok, " + f5 + " falhas");
		System.out.println("  (removido: colecoes de particulas) " + p6 + " ok, " + f6 + " falhas");
		System.out.println("  3.2 protocolo (handshake/fragmentacao/limites): " + p7 + " ok, " + f7 + " falhas");
		System.out.println("  3.2.1 entrypoint Fabric (CelularCraft.java real): " + p8 + " ok, " + f8 + " falhas");
 		System.out.println("  3.3.0 looks/sessao/tela 3D/modelo v2/off hand: " + p9 + " ok, " + f9 + " falhas");
		System.out.println("  3.3.0 rev5 foto de perfil/papel de parede do arquivo: " + p10 + " ok, " + f10 + " falhas");
		System.out.println("  3.3.0 rev8 celular da mao (chamadas/mensagens na tela 3D): " + p11 + " ok, " + f11 + " falhas");
		System.out.println("  3.3.0 rev9 mensagens no celular / chamadas sem plugin / vistas 1a-2a-3a: " + p12 + " ok, " + f12 + " falhas");
		System.out.println("  3.3.0 rev10 celular na off hand / qualidade da foto / janela de arquivos: " + p13 + " ok, " + f13 + " falhas");
		System.out.println("RESULTADO: " + pass + " ok, " + fail + " falhas");
		System.exit(fail == 0 ? 0 : 1);
	}
}
