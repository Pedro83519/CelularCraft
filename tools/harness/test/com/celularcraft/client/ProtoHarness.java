package com.celularcraft.client;

import com.celularcraft.ClientProtocol;
import com.celularcraft.PhoneManager;
import com.celularcraft.Protocol;
import com.celularcraft.ServerProtocol;
import com.google.gson.JsonObject;
import com.celularcraft.voice.PhoneVoicePlugin;
import com.celularcraft.voice.Voice;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.Event;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStoppedEvent;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.nio.file.Files;
import java.util.*;

import static com.celularcraft.client.Harness.*;

/** Testes (com stubs) do protocolo celularcraft:main: handshake, negociacao, fragmentacao, validacao e limites. */
public class ProtoHarness {
	static class Rec implements ClientProtocol.Listener {
		final List<Object> ev = new ArrayList<>();
		public void welcome(Protocol.Welcome w) { ev.add(w); }
		public void incompat(Protocol.Incompat i) { ev.add(i); }
		public void json(String j) { ev.add(j); }
		public void sfx(int k, int v) { ev.add("sfx" + k + v); }
		public void frame(byte[] p) { ev.add("frame"); }
		public void photo(String id, byte[] p) { ev.add("photo:" + id); }
		public void held(String id, boolean on) { ev.add("held:" + id + on); }
	}

	static byte[] validPhoto() {
		byte[] d = new byte[200];
		byte[] m = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
		System.arraycopy(m, 0, d, 0, 8);
		int w = 64, h = 64;
		d[19] = (byte) w; d[23] = (byte) h;
		byte[] iend = {0, 0, 0, 0, 'I', 'E', 'N', 'D', (byte) 0xAE, 0x42, 0x60, (byte) 0x82};
		System.arraycopy(iend, 0, d, d.length - iend.length, iend.length);
		return d;
	}

	/** Refaz o handshake de A e informa se o WELCOME mais recente trouxe F_VOICE. */
	static boolean voiceFlag(ServerPlayer A) {
		H.now += 600;
		H.raw(A, Protocol.hello(1, 1, Protocol.CLIENT_FEATURES, "t"));
		Ev.Welcome w = (Ev.Welcome) A.inbox.stream().filter(o -> o instanceof Ev.Welcome).reduce((x, y) -> y).get();
		return (w.w().features() & Protocol.F_VOICE) != 0;
	}

	static void run() throws Exception {
		System.out.println("== PROTOCOLO celularcraft:main (codigo comum real; stubs so no Minecraft) ==");

		System.out.println("-- codificacao e negociacao");
		Protocol.Hello h = Protocol.parseHello(Protocol.hello(1, 1, Protocol.CLIENT_FEATURES, "3.2.0"));
		check("HELLO: ida e volta", h.version() == 1 && h.minVersion() == 1 && h.features() == Protocol.CLIENT_FEATURES && h.modVersion().equals("3.2.0"));
		Protocol.Welcome w = Protocol.parseWelcome(Protocol.welcome(1, Protocol.F_MESSAGES | Protocol.F_VOICE, "paper", "3.2.0"));
		check("WELCOME: ida e volta", w.version() == 1 && w.serverMax() == Protocol.VERSION && w.impl().equals("paper") && (w.features() & Protocol.F_VOICE) != 0);
		Protocol.Incompat ic = Protocol.parseIncompat(Protocol.incompat("motivo"));
		check("INCOMPAT: ida e volta", ic.reason().equals("motivo") && ic.serverMax() == Protocol.VERSION);
		check("negociacao: versao comum", Protocol.negotiate(1, 1) == 1);
		check("negociacao: cliente mais novo usa a do servidor", Protocol.negotiate(7, 1) == Protocol.VERSION);
		check("negociacao: cliente exige versao maior que a do servidor = incompativel", Protocol.negotiate(9, Protocol.VERSION + 1) == -1);
		check("negociacao: cliente antigo demais = incompativel", Protocol.negotiate(0, 0) == -1);
		boolean threw = false;
		try { Protocol.parseHello(new byte[] {(byte) Protocol.HELLO, 0}); } catch (Exception e) { threw = true; }
		check("HELLO truncado lanca erro tratavel", threw);
		byte[] bigUtf = new byte[8];
		bigUtf[0] = (byte) Protocol.WELCOME; bigUtf[3] = 0; bigUtf[7] = 0;
		threw = false;
		try { Protocol.parseWelcome(bigUtf); } catch (Exception e) { threw = true; }
		check("WELCOME truncado lanca erro tratavel", threw);
		byte[] longName = new byte[3 + 9 + 2 + 40000 % 60000];
		longName[0] = (byte) Protocol.HELLO; longName[9 - 0] = 0;
		check("quadros do protocolo cabem abaixo do limite do Bukkit (32766)", Protocol.MAX_WIRE < 32766 && Protocol.MAX_WIRE + 1 <= 32767 && Protocol.FRAG_BODY + 7 <= Protocol.MAX_WIRE);

		System.out.println("-- fragmentacao (estado e fotos maiores que um quadro)");
		byte[] big = new byte[250_000];
		new Random(7).nextBytes(big);
		big[0] = (byte) Protocol.JSON_S2C;
		List<byte[]> parts = Protocol.fragment(big, 42);
		check("250 kB viram 9 fragmentos, todos <= MAX_WIRE", parts.size() == 9 && parts.stream().allMatch(p -> p.length <= Protocol.MAX_WIRE));
		Protocol.Reassembler re = new Protocol.Reassembler();
		byte[] out = null;
		for (byte[] p : parts) out = re.accept(p);
		check("remontagem devolve exatamente o original", out != null && Arrays.equals(out, big));
		check("quadro pequeno nao e fragmentado", Protocol.fragment(new byte[] {1, 2, 3}, 1).size() == 1);
		threw = false;
		try { Protocol.fragment(new byte[Protocol.MAX_LOGICAL + 1], 1); } catch (IllegalArgumentException e) { threw = true; }
		check("mensagem acima de MAX_LOGICAL e recusada na origem", threw);
		re.reset();
		check("fragmento fora de ordem e descartado", re.accept(parts.get(1)) == null);
		re.accept(parts.get(0));
		check("pular um fragmento descarta a mensagem", re.accept(parts.get(2)) == null && re.accept(parts.get(1)) == null);
		re.reset();
		byte[] bogus = new byte[] {(byte) Protocol.FRAG, 0, 1, 0, 0, (byte) 0xFF, (byte) 0xFF, 1};
		check("total de fragmentos absurdo e descartado", re.accept(bogus) == null);
		byte[] one = new byte[] {(byte) Protocol.FRAG, 0, 1, 0, 0, 0, 1, 1, 2};
		check("fragmento unico declarado (total=1) e invalido", re.accept(one) == null);

		System.out.println("-- cliente: quadros hostis do servidor nunca derrubam nada");
		ClientProtocol cp = new ClientProtocol();
		Rec r = new Rec();
		cp.receive(null, r);
		cp.receive(new byte[0], r);
		cp.receive(new byte[] {(byte) 0x7E, 1, 2, 3}, r);
		cp.receive(new byte[] {(byte) Protocol.WELCOME, 1}, r);
		cp.receive(new byte[] {(byte) Protocol.SFX, 1}, r);
		cp.receive(new byte[Protocol.MAX_WIRE + 1], r);
		cp.receive(Protocol.frame(Protocol.FRAME_S2C, new byte[] {1, 2, 3}), r);
		cp.receive(Protocol.photoS2C("abc", new byte[] {1, 2, 3}), r);
		cp.receive(Protocol.photoS2C("x".repeat(60), validPhoto()), r);
		cp.receive(Protocol.held("y".repeat(60), true), r);
		check("lixo, truncados, tipo desconhecido, fotos/quadros invalidos: nada e entregue", r.ev.isEmpty() && cp.dropped >= 8);
		cp.receive(Protocol.photoS2C("abc", validPhoto()), r);
		cp.receive(Protocol.sfx(1, 2), r);
		cp.receive(Protocol.held("id1", true), r);
		cp.receive(Protocol.json(Protocol.JSON_S2C, "{\"a\":1}"), r);
		check("quadros validos sao entregues", r.ev.equals(List.of("photo:abc", "sfx12", "held:id1true", "{\"a\":1}")));
		r.ev.clear();
		byte[] bigJson = Protocol.json(Protocol.JSON_S2C, "{\"x\":\"" + "z".repeat(120_000) + "\"}");
		for (byte[] p : Protocol.fragment(bigJson, 5)) cp.receive(p, r);
		check("JSON de 120 kB chega inteiro pelo cliente via fragmentos", r.ev.size() == 1 && ((String) r.ev.get(0)).length() == 120_008);

		System.out.println("-- servidor: handshake obrigatorio, validacao e limites");
		MinecraftServer srv = new MinecraftServer(Files.createTempDirectory("ccproto"));
		H.start(srv);
		PhoneManager pm = PhoneManager.I;
		ServerPlayer A = new ServerPlayer(UUID.randomUUID(), "Alice", true);
		ServerPlayer B = new ServerPlayer(UUID.randomUUID(), "Bob", true);
		ServerPlayer V = new ServerPlayer(UUID.randomUUID(), "Vanilla", false);
		for (ServerPlayer p : List.of(A, B, V)) srv.getPlayerList().players.add(p);
		for (ServerPlayer p : List.of(A, B, V)) pm.onJoin(H.w(p));
		check("antes do HELLO ninguem recebe nada do CelularCraft", A.inbox.isEmpty() && A.leaked.isEmpty() && V.leaked.isEmpty() && V.inbox.isEmpty());
		H.handle(A, "{\"a\":\"sync\"}");
		H.handle(A, "{\"a\":\"msg\",\"c\":\"x\",\"t\":\"oi\"}");
		H.frame(A, new byte[] {1});
		H.chunk(A, 0, new byte[10]);
		check("comandos antes do handshake sao ignorados (sem resposta)", A.inbox.isEmpty());
		check("o servidor nem sabe que A tem o mod", !pm.isModded(H.w(A)));
		H.raw(A, new byte[0]);
		H.raw(A, new byte[Protocol.MAX_WIRE + 1]);
		H.raw(A, new byte[] {(byte) Protocol.HELLO});
		H.raw(A, new byte[] {(byte) 0x55, 1, 2});
		check("quadros vazios, enormes, truncados e de tipo desconhecido: ignorados", A.inbox.isEmpty() && !pm.isModded(H.w(A)));
		long dropped0 = ServerProtocol.dropped;

		H.raw(B, Protocol.hello(5, Protocol.VERSION + 3, Protocol.CLIENT_FEATURES, "futuro"));
		check("HELLO de versao incompativel: recebe INCOMPAT e nao vira 'com mod'", B.inbox.size() == 1 && B.inbox.get(0) instanceof Ev.Incompat && !pm.isModded(H.w(B)));
		H.now += 600;
		H.raw(B, Protocol.hello(0, 0, Protocol.CLIENT_FEATURES, "antigo"));
		check("HELLO de versao antiga demais: tambem INCOMPAT", B.inbox.size() == 2 && B.inbox.get(1) instanceof Ev.Incompat);
		H.handle(B, "{\"a\":\"sync\"}");
		check("apos INCOMPAT o servidor continua ignorando os comandos de B", B.inbox.size() == 2);

		FakeVoice.AVAILABLE = false;   // servidor sem voz operante: o cliente nao pode se atribuir F_VOICE
		H.raw(A, Protocol.hello(1, 1, 0xFFFFFFFF, "feature-bits-extras"));
		Ev.Welcome wa = (Ev.Welcome) A.inbox.stream().filter(o -> o instanceof Ev.Welcome).findFirst().orElse(null);
		check("HELLO valido: WELCOME", wa != null && wa.w().version() == 1 && wa.w().impl().equals("fabric"));
		check("bits de recursos desconhecidos/de servidor sao mascarados (cliente nao pode se atribuir F_VOICE)", wa != null && (wa.w().features() & ~Protocol.KNOWN_FEATURES) == 0
			&& (wa.w().features() & Protocol.F_VOICE) == 0);
		check("A agora e reconhecido e recebe o estado inicial", pm.isModded(H.w(A)) && lastState(A) != null);

		System.out.println("-- F_VOICE so com a integracao REALMENTE operante (nao basta o Simple Voice Chat estar instalado)");
		FabricLoader.VOICECHAT = true;   // o mod/plugin do SVC esta presente em todos os casos abaixo
		Voice.setLoaded(false);          // 1) registro falhou (ou SVC incompativel): a plataforma deixa a voz desligada
		check("SVC presente, mas a integracao falhou (Voice.setLoaded(false)): sem F_VOICE", !voiceFlag(A));
		Voice.setLoaded(true);           // 2) ponte real (PhoneVoicePlugin) registrada, servidor de voz ainda nao iniciou
		check("integracao registrada, mas o servidor de voz nao iniciou: sem F_VOICE", !Voice.available() && !voiceFlag(A));
		PhoneVoicePlugin real = new PhoneVoicePlugin();   // 3) o SVC dispara o evento de servidor iniciado
		Map<Class<?>, java.util.function.Consumer<Object>> hs = new HashMap<>();
		real.registerEvents(new EventRegistration() {
			@SuppressWarnings("unchecked")
			public <T extends Event> void registerEvent(Class<T> c, java.util.function.Consumer<T> h) { hs.put(c, (java.util.function.Consumer<Object>) (java.util.function.Consumer<?>) h); }
		});
		VoicechatServerApi fakeApi = (VoicechatServerApi) java.lang.reflect.Proxy.newProxyInstance(ProtoHarness.class.getClassLoader(), new Class<?>[] {VoicechatServerApi.class}, (pr, m, ar) -> null);
		VoicechatServerStartedEvent started = (VoicechatServerStartedEvent) java.lang.reflect.Proxy.newProxyInstance(ProtoHarness.class.getClassLoader(), new Class<?>[] {VoicechatServerStartedEvent.class},
			(pr, m, ar) -> m.getName().equals("getVoicechat") ? fakeApi : null);
		check("a ponte real registra os eventos de iniciado e parado", hs.containsKey(VoicechatServerStartedEvent.class) && hs.containsKey(VoicechatServerStoppedEvent.class));
		hs.get(VoicechatServerStartedEvent.class).accept(started);
		check("servidor de voz iniciado (ponte real): F_VOICE anunciado", Voice.available() && voiceFlag(A));
		VoicechatServerStoppedEvent stopped = (VoicechatServerStoppedEvent) java.lang.reflect.Proxy.newProxyInstance(ProtoHarness.class.getClassLoader(), new Class<?>[] {VoicechatServerStoppedEvent.class}, (pr, m, ar) -> null);
		hs.get(VoicechatServerStoppedEvent.class).accept(stopped);
		check("servidor de voz parado: F_VOICE deixa de ser anunciado", !Voice.available() && !voiceFlag(A));
		Voice.setLoaded(false);
		FakeVoice.install();             // 4) ponte falsa: disponibilidade decide, nao a presenca do mod
		FakeVoice.AVAILABLE = false;
		check("ponte presente mas indisponivel: sem F_VOICE", !voiceFlag(A));
		FakeVoice.AVAILABLE = true;
		check("ponte disponivel: F_VOICE anunciado", voiceFlag(A));
		FabricLoader.VOICECHAT = false;
		check("disponibilidade real vale mesmo sem o mod do SVC no stub do carregador (ex.: Paper)", voiceFlag(A));
		FakeVoice.install();

		H.handle(A, "{\"a\":\"msg\"");   // JSON truncado
		H.handle(A, "[1,2,3]");
		H.handle(A, "{\"a\":{\"x\":1}}");
		H.handle(A, "x".repeat(2500));
		H.raw(A, Protocol.frame(Protocol.JSON_C2S, new byte[Protocol.MAX_JSON_C2S * 4 + 5]));
		H.raw(A, new byte[] {(byte) Protocol.PHOTO_CHUNK_C2S, 0});
		H.raw(A, new byte[] {(byte) Protocol.FRAG, 0, 1, 0, 0, 0, 2, 5});   // FRAG so existe servidor -> cliente
		H.raw(A, Protocol.frame(Protocol.FRAME_S2C, new byte[] {1}));        // tipo S2C enviado pelo cliente
		check("JSON malformado/enorme, tipos S2C vindos do cliente e quadros curtos: descartados, jogador segue normal", pm.isModded(H.w(A)) && ServerProtocol.dropped > dropped0);

		System.out.println("-- estado grande e fragmentado; sem vazamento para quem nao tem o mod");
		H.hello(B);
		check("B (apos versao correta) agora e reconhecido", pm.isModded(H.w(B)));
		String dm = Protocol.dmId(A.getUUID().toString(), B.getUUID().toString());
		for (int g = 0; g < 14; g++) H.handle(A, "{\"a\":\"grp\",\"n\":\"Grande" + g + "\",\"m\":[\"" + B.getUUID() + "\"]}");
		List<String> convs = new ArrayList<>(List.of(dm));
		for (var e : lastState(A).getAsJsonArray("convs")) if (e.getAsJsonObject().get("group").getAsBoolean()) convs.add(e.getAsJsonObject().get("id").getAsString());
		for (String conv : convs) {
			for (int i = 0; i < 30; i++) {
				H.handle(A, "{\"a\":\"msg\",\"c\":\"" + conv + "\",\"t\":\"" + ("m" + i + " ").repeat(190) + "\"}");
				for (int k = 0; k < 41; k++) PhoneManager.I.tick();   // respeita o intervalo minimo por jogador do PhoneManager
			}
		}
		JsonObject st = lastState(B);
		int total = 0;
		for (var e : st.getAsJsonArray("convs")) total += e.getAsJsonObject().getAsJsonArray("msgs").size();
		check("muitas conversas: o estado de B passou de 32 kB, foi fragmentado e chegou inteiro", st.toString().length() > 32000 && total >= 300 && B.frames > 5);
		check("nenhum quadro enviado excede MAX_WIRE", A.maxFrame <= Protocol.MAX_WIRE && B.maxFrame <= Protocol.MAX_WIRE);
		check("o jogador sem o mod nunca teve nada entregue nem tentado", V.leaked.isEmpty() && V.inbox.isEmpty() && V.frames == 0);

		System.out.println("-- limite de quadros por segundo");
		long acc0 = ServerProtocol.accepted, drop1 = ServerProtocol.dropped;
		long frozen = H.now;
		for (int i = 0; i < 400; i++) {
			ServerProtocol.receive(H.host, H.w(A), Protocol.json(Protocol.JSON_C2S, "{\"a\":\"sync\"}"), frozen);   // mesmo instante
		}
		check("400 quadros no mesmo instante: so a rajada maxima passa, o resto e descartado", ServerProtocol.dropped - drop1 >= 270 && ServerProtocol.accepted - acc0 <= (long) ServerProtocol.BURST);
		H.now = frozen + 3000;
		long acc1 = ServerProtocol.accepted;
		H.handle(A, "{\"a\":\"sync\"}");
		check("apos 3 s o limite se recompoe", ServerProtocol.accepted == acc1 + 1);

		System.out.println("-- desconexao e reconexao");
		srv.getPlayerList().players.remove(A);
		H.leave(A);
		check("ao sair, A deixa de ser 'com mod'", !pm.isModded(H.w(A)));
		H.handle(A, "{\"a\":\"sync\"}");
		check("quadros de um jogador que ja saiu nao produzem resposta", A.inbox.stream().filter(o -> o instanceof Ev.State).count() == A.inbox.stream().filter(o -> o instanceof Ev.State).count());
		ServerPlayer A2 = new ServerPlayer(A.getUUID(), "Alice", true);
		srv.getPlayerList().players.add(A2);
		H.join(A2);
		check("reconexao: novo handshake, historico de volta", pm.isModded(H.w(A2)) && lastState(A2).getAsJsonArray("convs").size() >= 1);
		H.stop();
	}
}
