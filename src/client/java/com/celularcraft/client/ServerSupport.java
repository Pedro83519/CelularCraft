package com.celularcraft.client;

import com.celularcraft.Log;
import com.celularcraft.Protocol;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Deteccao automatica do suporte do servidor ao CelularCraft (Paper/Purpur com o plugin OU Fabric com o mod).
 *
 * <p>O cliente NAO presume nada pelo registro de canais do Fabric: ele envia HELLO em celularcraft:main e espera o
 * WELCOME (ver PROTOCOLO.md). Um servidor sem o CelularCraft simplesmente ignora o HELLO e o cliente cai no modo local.
 * Uma maquina de estados unica, iniciada no JOIN e avancada a cada tick:
 *
 * <ul>
 *   <li>{@link Status#CONNECTING}: HELLO enviado (reenviado a cada {@link #HELLO_RETRY_TICKS}); decidindo.</li>
 *   <li>{@link Status#SUPPORTED}: WELCOME recebido - modo completo (multiplayer pelo plugin/mod do servidor).</li>
 *   <li>{@link Status#UNSUPPORTED}: sem WELCOME dentro do prazo - modo LOCAL (recursos locais + /msg).
 *       O HELLO continua sendo tentado em intervalos longos, para o caso de o plugin carregar tarde.</li>
 *   <li>{@link Status#INCOMPATIBLE}: o servidor respondeu INCOMPAT (versoes de protocolo sem intersecao) - modo local
 *       com aviso explicando a incompatibilidade; nada mais e enviado ao servidor.</li>
 *   <li>{@link Status#FAILED}: handshake feito, mas o servidor nao enviou o estado - mostra erro e tenta de novo.</li>
 * </ul>
 */
public final class ServerSupport {
	private ServerSupport() {}

	public enum Status { OFFLINE, CONNECTING, SUPPORTED, UNSUPPORTED, INCOMPATIBLE, FAILED }

	/** Intervalo entre HELLO sem resposta durante a conexao (1 s). */
	static final int HELLO_RETRY_TICKS = 20;
	/** Prazo para o WELCOME antes de assumirmos "sem o CelularCraft" (5 s com o jogador no mundo). */
	static final int HELLO_GRACE_TICKS = 100;
	/** Depois de UNSUPPORTED: nova tentativa a cada 10 s, ate {@link #LATE_TRIES} vezes. */
	static final int LATE_RETRY_TICKS = 200;
	static final int LATE_TRIES = 6;
	/** Intervalo entre pedidos de sincronizacao sem resposta. */
	static final int SYNC_RETRY_TICKS = 40;
	/** Sem estado depois deste tempo (com handshake feito) = falha de comunicacao (5 s). */
	static final int REPLY_TIMEOUT_TICKS = 100;

	/** Envio de quadros (trocado nos testes). */
	public interface Net {
		boolean sendHello();

		boolean sendSync();
	}

	private static Net net = new Net() {
		@Override public boolean sendHello() { return ClientNet.sendHello(); }
		@Override public boolean sendSync() { return ClientNet.sendJson("{\"a\":\"sync\"}"); }
	};

	public static void setNet(Net n) {
		net = n;
	}

	private static volatile Status status = Status.OFFLINE;
	private static int ticks;         // ticks com o jogador no mundo desde o JOIN
	private static int sinceSend;     // ticks desde o ultimo HELLO/sync
	private static int waitingReply;  // ticks esperando o estado depois do WELCOME
	private static int lateTries;
	private static boolean gotState;
	private static volatile int negotiated;
	private static volatile int features;
	private static volatile String implName = "", implVersion = "", incompatReason = "";
	private static long lastNoticeMs;

	public static Status status() {
		return status;
	}

	/** Modo LOCAL (sem servidor compativel): mensagens por /msg e recursos locais. */
	public static boolean local() {
		return status == Status.UNSUPPORTED || status == Status.INCOMPATIBLE;
	}

	/** Recursos negociados com o servidor (bits Protocol.F_*), 0 fora do modo completo. */
	public static int features() {
		return status == Status.SUPPORTED || status == Status.FAILED ? features : 0;
	}

	public static boolean hasFeature(int bit) {
		return (features() & bit) != 0;
	}

	public static int protocolVersion() {
		return negotiated;
	}

	public static String serverImpl() {
		return implName + (implVersion.isEmpty() ? "" : " " + implVersion);
	}

	public static String incompatReason() {
		return incompatReason;
	}

	// ------------------------------------------------------------------ eventos
	public static void onJoin() {
		status = Status.CONNECTING;
		ticks = 0;
		sinceSend = HELLO_RETRY_TICKS;   // o primeiro HELLO sai no primeiro tick
		waitingReply = 0;
		lateTries = 0;
		gotState = false;
		negotiated = 0;
		features = 0;
		implName = implVersion = incompatReason = "";
	}

	public static void onDisconnect() {
		status = Status.OFFLINE;
		ticks = 0;
		sinceSend = 0;
		waitingReply = 0;
		lateTries = 0;
		gotState = false;
		negotiated = 0;
		features = 0;
		ClientNet.reset();
	}

	/** WELCOME recebido: o servidor entende o protocolo. */
	public static void onWelcome(Protocol.Welcome w) {
		if (status == Status.OFFLINE || status == Status.INCOMPATIBLE) return;
		negotiated = w.version();
		features = w.features();
		implName = w.impl();
		implVersion = w.implVersion();
		waitingReply = 0;
		sinceSend = SYNC_RETRY_TICKS;   // pede o estado no proximo tick
		if (status != Status.SUPPORTED) {
			Log.info("Servidor com CelularCraft detectado: {} {} (protocolo {}, recursos 0x{})", w.impl(), w.implVersion(), w.version(),
				Integer.toHexString(w.features()));
			if (status == Status.UNSUPPORTED) ClientState.reset();
			status = Status.SUPPORTED;
			changed();
		}
	}

	public static void onIncompat(Protocol.Incompat i) {
		if (status == Status.OFFLINE) return;
		Log.warn("Servidor com CelularCraft de protocolo incompativel: servidor {}-{}, este cliente {}-{} ({})",
			i.serverMin(), i.serverMax(), Protocol.MIN_VERSION, Protocol.VERSION, i.reason());
		incompatReason = "Servidor usa o protocolo " + i.serverMin() + "-" + i.serverMax() + "; este mod usa "
			+ Protocol.MIN_VERSION + "-" + Protocol.VERSION + ". Atualize o "
			+ (i.serverMax() > Protocol.VERSION ? "mod" : "plugin do servidor") + ".";
		status = Status.INCOMPATIBLE;
		features = 0;
		Minecraft mc = Minecraft.getInstance();
		if (mc.getConnection() != null && mc.player != null) LocalPhone.activate(mc);   // recursos locais continuam
		changed();
	}

	/** O servidor enviou o estado: sincronizacao concluida (tambem prova suporte, mesmo sem WELCOME visto). */
	public static void onServerState() {
		if (status == Status.OFFLINE || status == Status.INCOMPATIBLE) return;
		waitingReply = 0;
		gotState = true;
		if (status != Status.SUPPORTED) {
			Log.info("Estado do servidor recebido (anterior: {})", status);
			if (status == Status.UNSUPPORTED) ClientState.reset();
			status = Status.SUPPORTED;
			changed();
		}
	}

	/** Chamado a cada tick do cliente. */
	public static void tick(Minecraft mc) {
		if (status == Status.OFFLINE || mc.getConnection() == null || mc.player == null) return;
		step(mc);
	}

	/** Avanca a maquina de estados (separado de tick() para os testes nao dependerem de Minecraft). */
	static void step(Minecraft mc) {
		ticks++;
		sinceSend++;
		switch (status) {
			case CONNECTING -> {
				if (sinceSend >= HELLO_RETRY_TICKS) {
					sinceSend = 0;
					net.sendHello();
				}
				if (ticks > HELLO_GRACE_TICKS) {
					Log.info("Servidor sem CelularCraft: usando o modo local");
					status = Status.UNSUPPORTED;
					sinceSend = 0;
					if (mc != null) LocalPhone.activate(mc);
					changed();
				}
			}
			case UNSUPPORTED -> {
				if (lateTries < LATE_TRIES && sinceSend >= LATE_RETRY_TICKS) {
					sinceSend = 0;
					lateTries++;
					net.sendHello();   // um servidor sem o plugin ignora; um que carregou tarde responde WELCOME
				}
			}
			case SUPPORTED -> {
				if (!gotState && sinceSend >= SYNC_RETRY_TICKS) {
					sinceSend = 0;
					net.sendSync();
				}
				if (!gotState && ++waitingReply > REPLY_TIMEOUT_TICKS) {
					Log.warn("Handshake feito, mas o servidor nao enviou o estado do celular");
					status = Status.FAILED;
					changed();
				}
			}
			case FAILED -> {
				if (sinceSend >= SYNC_RETRY_TICKS) {
					sinceSend = 0;
					net.sendSync();   // volta sozinho para SUPPORTED quando o estado chegar
				}
			}
			default -> { }
		}
	}

	/** Forca um novo pedido de sincronizacao (usado ao abrir o celular em estado de falha). */
	public static void retryNow() {
		sinceSend = SYNC_RETRY_TICKS;
	}

	/** Reconstroi a interface (banner de modo, botoes) quando o modo muda. */
	private static void changed() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.screen instanceof PhoneScreen ps) ps.onState();
		else PhoneHud.refresh();
	}

	/** Mensagem curta (barra de acao) para o jogador; limitada para nao poluir a tela. */
	public static void notice(String text) {
		long now = System.currentTimeMillis();
		if (now - lastNoticeMs < 1500) return;
		lastNoticeMs = now;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) mc.player.displayClientMessage(Component.literal(text), true);
	}
}
