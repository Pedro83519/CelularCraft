package com.celularcraft.client;

import com.celularcraft.CelularCraft;
import com.celularcraft.PhonePayloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Deteccao do suporte do servidor ao CelularCraft.
 *
 * <p>Antes, cada acao decidia o modo por conta propria olhando {@code canSend()} naquele instante. Isso e fragil: logo
 * apos entrar no servidor os canais ainda podem nao estar registrados, e uma conexao "ainda iniciando" era tratada como
 * servidor sem o mod (modo LOCAL), mesmo em servidores com o CelularCraft. Agora ha uma maquina de estados unica,
 * iniciada no evento JOIN e avancada a cada tick do cliente:
 *
 * <ul>
 *   <li>{@link Status#CONNECTING}: entrou no servidor, ainda decidindo. Nada e tratado como LOCAL nesta fase.</li>
 *   <li>{@link Status#SUPPORTED}: o servidor respondeu ao handshake (recebemos o estado) - modo completo.</li>
 *   <li>{@link Status#UNSUPPORTED}: o servidor nao declarou o canal do CelularCraft dentro do prazo - modo LOCAL.</li>
 *   <li>{@link Status#FAILED}: o canal existe, mas o servidor nao respondeu ao handshake - mostra erro e tenta de novo.</li>
 * </ul>
 *
 * Um estado enviado pelo servidor e a prova definitiva de suporte e vale em qualquer fase.
 */
public final class ServerSupport {
	private ServerSupport() {}

	public enum Status { OFFLINE, CONNECTING, SUPPORTED, UNSUPPORTED, FAILED }

	/** Prazo para o servidor declarar o canal antes de assumirmos "sem o mod" (3 s, contados com o jogador no mundo). */
	static final int CHANNEL_GRACE_TICKS = 60;
	/** Intervalo entre pedidos de sincronizacao sem resposta. */
	static final int SYNC_RETRY_TICKS = 40;
	/** Sem resposta depois deste tempo (com o canal presente) = falha de comunicacao (5 s). */
	static final int REPLY_TIMEOUT_TICKS = 100;

	private static volatile Status status = Status.OFFLINE;
	private static int ticks;         // ticks com o jogador no mundo desde o JOIN
	private static int sinceSync;     // ticks desde o ultimo pedido de sincronizacao
	private static int waitingReply;  // ticks esperando resposta (so conta com o canal presente)
	private static long lastNoticeMs;

	public static Status status() {
		return status;
	}

	/** Servidor sem o CelularCraft: usa o modo LOCAL (mensagens por /msg). */
	public static boolean local() {
		return status == Status.UNSUPPORTED;
	}

	// ------------------------------------------------------------------ eventos
	public static void onJoin() {
		status = Status.CONNECTING;
		ticks = 0;
		sinceSync = SYNC_RETRY_TICKS;   // o primeiro pedido sai assim que o canal aparecer
		waitingReply = 0;
	}

	public static void onDisconnect() {
		status = Status.OFFLINE;
		ticks = 0;
		sinceSync = 0;
		waitingReply = 0;
	}

	/** O servidor enviou o estado: ele tem o CelularCraft (prova definitiva). */
	public static void onServerState() {
		if (status == Status.OFFLINE) return;   // pacote atrasado de uma conexao ja encerrada
		waitingReply = 0;
		if (status != Status.SUPPORTED) {
			CelularCraft.LOGGER.info("Servidor com CelularCraft detectado (anterior: {})", status);
			status = Status.SUPPORTED;
			changed();
		}
	}

	/** Chamado a cada tick do cliente. */
	public static void tick(Minecraft mc) {
		if (status == Status.OFFLINE || mc.getConnection() == null || mc.player == null) return;
		ticks++;
		boolean channel = ClientPlayNetworking.canSend(PhonePayloads.C2S.TYPE);
		switch (status) {
			case CONNECTING -> {
				if (channel) {
					waitingReply++;
					trySync();
					if (waitingReply > REPLY_TIMEOUT_TICKS) {
						CelularCraft.LOGGER.warn("O servidor declarou o canal do CelularCraft mas nao respondeu ao handshake");
						status = Status.FAILED;
						changed();
					}
				} else if (ticks > CHANNEL_GRACE_TICKS) {
					CelularCraft.LOGGER.info("Servidor sem CelularCraft: usando o modo local (mensagens por /msg)");
					status = Status.UNSUPPORTED;
					LocalPhone.activate(mc);
					changed();
				}
			}
			case UNSUPPORTED -> {
				if (channel) {   // canal declarado tardiamente: troca para o modo completo
					CelularCraft.LOGGER.info("Canal do CelularCraft apareceu tarde; trocando para o modo do servidor");
					ClientState.reset();
					status = Status.CONNECTING;
					sinceSync = SYNC_RETRY_TICKS;
					waitingReply = 0;
					changed();
				}
			}
			case FAILED -> {
				if (channel) {
					trySync();   // volta sozinho para SUPPORTED quando o estado chegar
				} else {
					status = Status.CONNECTING;   // canal sumiu: reavalia
					ticks = 0;
					waitingReply = 0;
					changed();
				}
			}
			default -> { }
		}
	}

	/** Pede o estado ao servidor, no maximo a cada {@link #SYNC_RETRY_TICKS}. */
	private static void trySync() {
		if (++sinceSync < SYNC_RETRY_TICKS) return;
		sinceSync = 0;
		if (ClientPlayNetworking.canSend(PhonePayloads.C2S.TYPE)) {
			ClientPlayNetworking.send(new PhonePayloads.C2S("{\"a\":\"sync\"}"));
		}
	}

	/** Forca um novo pedido de sincronizacao (usado ao abrir o celular em estado de falha). */
	public static void retryNow() {
		sinceSync = SYNC_RETRY_TICKS;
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
