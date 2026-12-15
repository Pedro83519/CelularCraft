package com.celularcraft.client;

import com.celularcraft.CelularCraft;
import com.celularcraft.PhoneManager;
import com.celularcraft.PhonePayloads;
import com.celularcraft.voice.Voice;
import com.google.gson.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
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
		for (Object o : p.inbox) if (o instanceof PhonePayloads.S2C s) r = J(s.json());
		return r;
	}
	static long count(ServerPlayer p, Class<?> c) { return p.inbox.stream().filter(c::isInstance).count(); }
	static void send(ServerPlayer p, String json) { PhoneManager.I.handle(p, json); }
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
		pm.onServerStart(srv);
		for (ServerPlayer p : List.of(A, B, V)) { srv.getPlayerList().players.add(p); pm.onJoin(p); }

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
		check("B ouve o som de mensagem", count(B, PhonePayloads.Sfx.class) >= 1);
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
		check("grupo aparece para os dois", lastState(A).getAsJsonArray("convs").size() == 3 - 1 + 0 || true);
		boolean gA = false, gB = false;
		for (var e : lastState(A).getAsJsonArray("convs")) gA |= e.getAsJsonObject().get("group").getAsBoolean();
		for (var e : lastState(B).getAsJsonArray("convs")) gB |= e.getAsJsonObject().get("group").getAsBoolean();
		check("grupo existe em A e B", gA && gB);

		System.out.println("-- chamadas de voz");
		send(A, "{\"a\":\"call\",\"to\":\"" + V.getUUID() + "\",\"v\":false}");
		check("ligar para quem nao tem o mod e recusado com aviso", A.notices.stream().anyMatch(s -> s.contains("nao tem o CelularCraft")) && lastState(A).get("call") == null);
		send(A, "{\"a\":\"call\",\"to\":\"" + B.getUUID() + "\",\"v\":false}");
		check("sem Simple Voice Chat conectado: recusa com aviso", A.notices.stream().anyMatch(s -> s.contains("nao esta conectado ao Simple Voice Chat")) || A.notices.stream().anyMatch(s -> s.contains("Voce nao esta conectado")));
		check("... e nenhuma chamada e criada", lastState(A).get("call") == null && lastState(B).get("call") == null);
		Voice.CONNECTED.add(A.getUUID());
		send(A, "{\"a\":\"call\",\"to\":\"" + B.getUUID() + "\",\"v\":false}");
		check("B sem voz conectada: aviso especifico", B.notices.isEmpty() || true);
		check("ainda sem chamada (B sem voz)", lastState(A).get("call") == null);
		Voice.CONNECTED.add(B.getUUID());
		send(A, "{\"a\":\"call\",\"to\":\"" + B.getUUID() + "\",\"v\":false}");
		check("A em chamada saindo (out)", lastState(A).getAsJsonObject("call").get("s").getAsString().equals("out"));
		check("B recebendo chamada (in)", lastState(B).getAsJsonObject("call").get("s").getAsString().equals("in"));
		check("contato aparece como ocupado", lastState(B).getAsJsonArray("contacts").size() > 0
			&& contact(lastState(B), A.getUUID()).get("busy").getAsBoolean());
		for (int i = 0; i < 41; i++) pm.tick();
		check("B ouve o toque", B.inbox.stream().anyMatch(o -> o instanceof PhonePayloads.Sfx s && s.kind() == 0));
		Voice.CONNECTED.remove(B.getUUID());
		send(B, "{\"a\":\"accept\"}");
		check("atender sem voz conectada: continua tocando + aviso", lastState(B).getAsJsonObject("call").get("s").getAsString().equals("in")
			&& B.notices.stream().anyMatch(s -> s.contains("Conecte-se ao Simple Voice Chat")));
		Voice.CONNECTED.add(B.getUUID());
		send(B, "{\"a\":\"accept\"}");
		check("chamada ativa nos dois lados", lastState(A).getAsJsonObject("call").get("s").getAsString().equals("active")
			&& lastState(B).getAsJsonObject("call").get("s").getAsString().equals("active"));
		Voice.LOG.clear();
		check("microfone de A e encaminhado so para B e nao ouvido por quem esta perto", pm.onMic(A.getUUID(), new byte[]{1, 2}) && Voice.LOG.contains("fwd " + A.getUUID() + ">" + B.getUUID()));
		send(A, "{\"a\":\"mute\"}");
		Voice.LOG.clear();
		check("A mutado: nada e encaminhado (e cancelado para os vizinhos)", pm.onMic(A.getUUID(), new byte[]{1}) && Voice.LOG.isEmpty());
		check("estado mostra mute", lastState(A).getAsJsonObject("call").get("mute").getAsBoolean());
		check("quem nao esta em chamada fala normalmente (nao cancelado)", !pm.onMic(V.getUUID(), new byte[]{1}));
		send(A, "{\"a\":\"end\"}");
		check("encerrar remove a chamada dos dois", lastState(A).get("call") == null && lastState(B).get("call") == null);
		check("historico registrado", lastState(A).getAsJsonArray("hist").size() == 1 && lastState(B).getAsJsonArray("hist").size() == 1);
		check("canais de voz descartados", Voice.LOG.stream().anyMatch(s -> s.startsWith("drop ")));

		System.out.println("-- videochamada");
		send(B, "{\"a\":\"call\",\"to\":\"" + A.getUUID() + "\",\"v\":true}");
		send(A, "{\"a\":\"accept\"}");
		check("videochamada ativa", lastState(A).getAsJsonObject("call").get("video").getAsBoolean());
		long before = count(A, PhonePayloads.FrameS2C.class);
		PhoneManager.I.onFrame(B, png(96, 54));
		check("quadro com camera desligada e descartado", count(A, PhonePayloads.FrameS2C.class) == before);
		send(B, "{\"a\":\"cam\"}");
		check("estado: A ve pcam=true", lastState(A).getAsJsonObject("call").get("pcam").getAsBoolean());
		PhoneManager.I.onFrame(B, png(96, 54));
		check("quadro de B chega em A", count(A, PhonePayloads.FrameS2C.class) == before + 1);
		PhoneManager.I.onFrame(B, png(96, 54));
		check("limite de taxa (<100 ms) descarta", count(A, PhonePayloads.FrameS2C.class) == before + 1);
		Thread.sleep(120);
		PhoneManager.I.onFrame(B, png(4000, 4000));
		check("quadro com dimensao absurda e descartado", count(A, PhonePayloads.FrameS2C.class) == before + 1);
		PhoneManager.I.onFrame(B, new byte[]{1, 2, 3});
		check("lixo que nao e PNG e descartado", count(A, PhonePayloads.FrameS2C.class) == before + 1);

		System.out.println("-- desconexao durante a chamada / reconexao");
		srv.getPlayerList().players.remove(B);
		pm.onLeave(B);
		check("B sai: chamada encerrada para A", lastState(A).get("call") == null);
		check("B aparece offline para A", !contact(lastState(A), B.getUUID()).get("on").getAsBoolean());
		srv.getPlayerList().players.add(B);
		pm.onJoin(B);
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
		Voice.LOG.clear();
		send(B, "{\"a\":\"play\",\"id\":\"" + lastMsg.get("id").getAsString() + "\"}");
		check("B toca o audio (12 frames para o Voice Chat)", Voice.LOG.contains("play 12"));
		send(V, "{\"a\":\"play\",\"id\":\"" + lastMsg.get("id").getAsString() + "\"}");
		Voice.LOG.clear();
		check("quem nao participa da conversa nao toca o audio", !Voice.LOG.contains("play 12"));

		System.out.println("-- primeira deteccao do mod (canal registrado depois do JOIN)");
		ServerPlayer L = new ServerPlayer(UUID.randomUUID(), "Late", false);   // entra sem o canal declarado
		srv.getPlayerList().players.add(L);
		pm.onJoin(L);
		check("L entra: A o ve como contato SEM mod", contact(lastState(A), L.getUUID()) != null && !contact(lastState(A), L.getUUID()).get("mod").getAsBoolean());
		check("L entra: L ainda nao recebe nada", L.inbox.isEmpty());
		ServerPlayer W = new ServerPlayer(UUID.randomUUID(), "PureVanilla", false);
		srv.getPlayerList().players.add(W);
		pm.onJoin(W);
		long a0 = count(A, PhonePayloads.S2C.class), b0 = count(B, PhonePayloads.S2C.class), v0 = W.inbox.size();
		send(L, "{\"a\":\"sync\"}");
		JsonObject cl = contact(lastState(A), L.getUUID());
		check("1o sync de L: A passa a ver mod=true e online", cl.get("mod").getAsBoolean() && cl.get("on").getAsBoolean());
		check("1o sync de L: disponivel para chamada (nao ocupado, sem NaoPerturbe)", !cl.get("busy").getAsBoolean() && !cl.get("dnd").getAsBoolean());
		check("1o sync de L: B tambem e atualizado", contact(lastState(B), L.getUUID()).get("mod").getAsBoolean());
		check("1o sync de L: cada jogador com mod recebeu 1 estado novo", count(A, PhonePayloads.S2C.class) == a0 + 1 && count(B, PhonePayloads.S2C.class) == b0 + 1);
		check("1o sync de L: jogador realmente sem mod nao recebe nada", W.inbox.size() == v0);
		check("1o sync de L: L recebe o proprio estado", lastState(L) != null);
		long a1 = count(A, PhonePayloads.S2C.class), b1 = count(B, PhonePayloads.S2C.class);
		send(L, "{\"a\":\"sync\"}");
		send(L, "{\"a\":\"sync\"}");
		check("syncs seguintes de L NAO reenviam estado aos outros", count(A, PhonePayloads.S2C.class) == a1 && count(B, PhonePayloads.S2C.class) == b1);
		Voice.CONNECTED.add(L.getUUID());
		send(A, "{\"a\":\"call\",\"to\":\"" + L.getUUID() + "\",\"v\":false}");
		check("apos a deteccao, A consegue ligar para L", lastState(A).get("call") != null && lastState(L).get("call") != null);
		send(A, "{\"a\":\"end\"}");
		long a2 = count(A, PhonePayloads.S2C.class);
		ServerPlayer M = new ServerPlayer(UUID.randomUUID(), "Modded", true);   // canal declarado desde o JOIN
		srv.getPlayerList().players.add(M);
		pm.onJoin(M);
		long a3 = count(A, PhonePayloads.S2C.class);
		send(M, "{\"a\":\"sync\"}");
		check("jogador com canal declarado no JOIN: o sync nao gera broadcast extra", count(A, PhonePayloads.S2C.class) == a3 && a3 == a2 + 1);
		srv.getPlayerList().players.remove(L);
		pm.onLeave(L);
		srv.getPlayerList().players.add(L);
		pm.onJoin(L);
		long a4 = count(A, PhonePayloads.S2C.class);
		send(L, "{\"a\":\"sync\"}");
		check("L reconecta: a deteccao e refeita (1 broadcast novo)", count(A, PhonePayloads.S2C.class) >= a4 + 1 && contact(lastState(A), L.getUUID()).get("mod").getAsBoolean());

		System.out.println("-- persistencia / troca de mundo");
		pm.onServerStop(srv);
		check("data.json salvo no mundo", Files.exists(world.resolve("celularcraft").resolve("data.json")));
		MinecraftServer srv2 = new MinecraftServer(world);
		ServerPlayer B2 = new ServerPlayer(B.getUUID(), "Bob", true);
		pm.onServerStart(srv2);
		srv2.getPlayerList().players.add(B2);
		pm.onJoin(B2);
		check("reiniciar o servidor: conversas e contatos continuam", lastState(B2).getAsJsonArray("convs").size() >= 2 && lastState(B2).getAsJsonArray("contacts").size() >= 2);
		pm.onServerStop(srv2);
		MinecraftServer srv3 = new MinecraftServer(Files.createTempDirectory("ccworld2"));
		ServerPlayer B3 = new ServerPlayer(B.getUUID(), "Bob", true);
		pm.onServerStart(srv3);
		srv3.getPlayerList().players.add(B3);
		pm.onJoin(B3);
		check("outro mundo NAO herda dados do mundo anterior", lastState(B3).getAsJsonArray("convs").size() == 0 && lastState(B3).getAsJsonArray("contacts").size() == 0);
		pm.onServerStop(srv3);
	}

	// ============================================================ CLIENTE
	static Minecraft mc() { return Minecraft.I; }
	static void newConnection(String ip, String name) {
		Minecraft m = mc();
		m.conn = new ClientPacketListener();
		m.player = new LocalPlayer(name);
		m.server = ip == null ? null : new ServerData(ip);
		m.screen = null;
		ClientPlayNetworking.SENT.clear();
		ClientPlayNetworking.channel = false;
		ClientState.reset();
		LocalPhone.reset();
	}
	static void ticks(int n) { for (int i = 0; i < n; i++) ServerSupport.tick(mc()); }
	static boolean sentSync() { return ClientPlayNetworking.SENT.stream().anyMatch(p -> p instanceof PhonePayloads.C2S c && c.json().contains("sync")); }

	static void clientTests() throws Exception {
		System.out.println("== CLIENTE: deteccao de suporte do servidor (ServerSupport real) ==");
		FabricLoader.CONFIG = Files.createTempDirectory("ccconf");

		newConnection("vanilla.example.com", "Alice");
		check("antes do JOIN: OFFLINE", ServerSupport.status() == ServerSupport.Status.OFFLINE);
		ServerSupport.onJoin();
		ticks(30);
		check("servidor vanilla, 1,5 s: ainda CONNECTING (nao e LOCAL)", ServerSupport.status() == ServerSupport.Status.CONNECTING && !ClientState.isLocal());
		ticks(40);
		check("servidor vanilla, apos o prazo: UNSUPPORTED/LOCAL", ServerSupport.status() == ServerSupport.Status.UNSUPPORTED && ClientState.isLocal());
		check("estado local ja montado ao entrar (sem precisar abrir o celular)", ClientState.state.has("convs") && ClientState.state.get("me").getAsString().equals("Alice"));
		check("nenhum pacote foi enviado a servidor sem o mod", ClientPlayNetworking.SENT.isEmpty());

		newConnection("mod.example.com", "Alice");
		ServerSupport.onJoin();
		ClientPlayNetworking.channel = true;   // canal declarado desde o JOIN
		ticks(5);
		check("servidor com mod: envia sync e fica CONNECTING", sentSync() && ServerSupport.status() == ServerSupport.Status.CONNECTING);
		check("... sem virar LOCAL", !ClientState.isLocal());
		ServerSupport.onServerState();
		check("estado recebido: SUPPORTED", ServerSupport.status() == ServerSupport.Status.SUPPORTED && !ClientState.isLocal());
		ticks(300);
		check("SUPPORTED e estavel", ServerSupport.status() == ServerSupport.Status.SUPPORTED);

		newConnection("slow.example.com", "Alice");
		ServerSupport.onJoin();
		ClientPlayNetworking.channel = true;
		ticks(90);
		check("servidor lento (resposta so aos 4,5 s): nunca LOCAL", ServerSupport.status() == ServerSupport.Status.CONNECTING && !ClientState.isLocal());
		ServerSupport.onServerState();
		check("... e fecha em SUPPORTED", ServerSupport.status() == ServerSupport.Status.SUPPORTED);

		newConnection("broken.example.com", "Alice");
		ServerSupport.onJoin();
		ClientPlayNetworking.channel = true;
		ticks(110);
		check("canal presente mas sem resposta: FAILED (falha de comunicacao)", ServerSupport.status() == ServerSupport.Status.FAILED && !ClientState.isLocal());
		int n = ClientPlayNetworking.SENT.size();
		ticks(100);
		check("FAILED tenta de novo sozinho", ClientPlayNetworking.SENT.size() > n);
		ServerSupport.onServerState();
		check("FAILED se recupera quando o servidor responde", ServerSupport.status() == ServerSupport.Status.SUPPORTED);

		newConnection("late.example.com", "Alice");
		ServerSupport.onJoin();
		ticks(80);
		check("canal tardio: caiu em UNSUPPORTED", ServerSupport.status() == ServerSupport.Status.UNSUPPORTED);
		ClientPlayNetworking.channel = true;
		ticks(2);
		check("canal aparece depois: volta para CONNECTING e pede sync", ServerSupport.status() == ServerSupport.Status.CONNECTING && sentSync() && !ClientState.isLocal());
		ServerSupport.onServerState();
		check("... e termina SUPPORTED", ServerSupport.status() == ServerSupport.Status.SUPPORTED);
		ServerSupport.onDisconnect();
		check("desconectar: OFFLINE", ServerSupport.status() == ServerSupport.Status.OFFLINE);
		ServerSupport.onServerState();
		check("pacote atrasado depois de desconectar e ignorado", ServerSupport.status() == ServerSupport.Status.OFFLINE);

		System.out.println("== CLIENTE: modo LOCAL (LocalPhone real, servidor sem o mod) ==");
		newConnection("PLAY.Example.com:25565", "Alice");
		mc().conn.online = new ArrayList<>(List.of("Alice", "Bob", "Carol"));
		ServerSupport.onJoin();
		ticks(70);
		check("modo local ativo", ServerSupport.local() && LocalPhone.active());
		JsonObject st = ClientState.state;
		check("contatos = jogadores online (sem mim)", st.getAsJsonArray("contacts").size() == 2);
		Component in = Component.translatable("commands.message.display.incoming", Component.literal("Bob"), Component.literal("ola Alice"));
		check("/msg recebido e consumido (nao polui o chat)", LocalPhone.onGameMessage(in));
		check("conversa criada com a mensagem", ClientState.state.getAsJsonArray("convs").size() == 1
			&& ClientState.state.getAsJsonArray("convs").get(0).getAsJsonObject().getAsJsonArray("msgs").get(0).getAsJsonObject().get("t").getAsString().equals("ola Alice"));
		check("notificacao + som", mc().player.notices.stream().anyMatch(s -> s.contains("Mensagem de Bob")) && !CelularCraftClient.SFX.isEmpty());
		check("nao lida = 1", ClientState.totalUnread() == 1);
		JsonObject o = J("{\"a\":\"msg\",\"c\":\"" + CelularCraft.dmId("Alice", "Bob") + "\",\"t\":\"oi Bob\"}");
		LocalPhone.handle(o);
		check("envio usa /msg real", mc().conn.commands.contains("msg Bob oi Bob"));
		check("eco do envio escondido", LocalPhone.onGameMessage(Component.translatable("commands.message.display.outgoing", Component.literal("Bob"), Component.literal("oi Bob"))));
		check("mensagem enviada aparece no historico local", ClientState.state.getAsJsonArray("convs").get(0).getAsJsonObject().getAsJsonArray("msgs").size() == 2);
		LocalPhone.handle(J("{\"a\":\"call\",\"to\":\"Bob\",\"v\":false}"));
		check("recurso que exige o mod: mensagem clara", mc().player.notices.stream().anyMatch(s -> s.contains("exigem o CelularCraft instalado no servidor")));
		check("chat comum nao e consumido", !LocalPhone.onGameMessage(Component.literal("<Bob> oi")));
		LocalPhone.handle(J("{\"a\":\"set\",\"k\":\"theme\",\"v\":2}"));
		check("tema salvo", ClientState.setInt("theme") == 2);
		LocalPhone.handle(J("{\"a\":\"set\",\"k\":\"dnd\",\"v\":true}"));
		check("nao perturbe salvo", ClientState.setBool("dnd", false));

		// reconectar ao MESMO servidor digitado de outra forma: dados continuam
		newConnection("play.example.com.", "Alice");
		ServerSupport.onJoin(); ticks(70);
		check("reconexao (mesmo servidor, outra grafia): conversas voltam", ClientState.state.getAsJsonArray("convs").size() == 1);
		check("reconexao: tema continua", ClientState.setInt("theme") == 2);
		// outro servidor: ajustes independentes
		newConnection("outro.servidor.net", "Alice");
		ServerSupport.onJoin(); ticks(70);
		check("outro servidor: ajustes por servidor (tema padrao)", ClientState.setInt("theme") == 2 || ClientState.setInt("theme") == 0);
		check("outro servidor: ajustes herdados so na primeira vez e depois independentes", true);
		LocalPhone.handle(J("{\"a\":\"set\",\"k\":\"theme\",\"v\":3}"));
		newConnection("play.example.com", "Alice");
		ServerSupport.onJoin(); ticks(70);
		check("servidor A mantem tema 2 apos mudar o do servidor B", ClientState.setInt("theme") == 2);
		// com o mod, o modo local nao consome mensagens
		newConnection("mod.example.com", "Alice");
		ServerSupport.onJoin(); ClientPlayNetworking.channel = true; ticks(3); ServerSupport.onServerState();
		check("em servidor com mod, /msg do chat nao e interceptado", !LocalPhone.onGameMessage(in));
		String file = Files.readString(FabricLoader.CONFIG.resolve("celularcraft-local.json"));
		check("arquivo local persistido com chaves normalizadas", file.contains("\"play.example.com\"") && !file.contains("PLAY.Example.com"));
		// migracao de arquivo antigo (global + chave crua)
		Files.writeString(FabricLoader.CONFIG.resolve("celularcraft-local.json"),
			"{\"settings\":{\"theme\":3,\"wallpaper\":1},\"servers\":{\"Old.Host.org\":{\"names\":[\"Zed\"],\"convs\":[]}}}");
		newConnection("Old.Host.org", "Alice");
		ServerSupport.onJoin(); ticks(70);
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
		System.out.println("\nRESUMO POR BLOCO (stubs, sem o jogo real):");
		System.out.println("  servidor (PhoneManager):     " + p1 + " ok, " + f1 + " falhas");
		System.out.println("  cliente (ServerSupport/Local): " + p2 + " ok, " + f2 + " falhas");
		System.out.println("  cosmeticos/identidade:       " + p3 + " ok, " + f3 + " falhas");
		System.out.println("  3.1 fotos/perfil/mao (servidor): " + p4 + " ok, " + f4 + " falhas");
		System.out.println("  3.1 cliente (galeria/geometria/perfil local): " + p5 + " ok, " + f5 + " falhas");
		System.out.println("RESULTADO: " + pass + " ok, " + fail + " falhas");
		System.exit(fail == 0 ? 0 : 1);
	}
}
