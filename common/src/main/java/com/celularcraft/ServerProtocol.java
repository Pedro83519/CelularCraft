package com.celularcraft;

import com.celularcraft.voice.Voice;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Porta de entrada do servidor para o protocolo: recebe os bytes de celularcraft:main de um jogador, valida e despacha
 * para o {@link PhoneManager}. Roda na thread principal do servidor (o host garante isso).
 *
 * Regras: nada alem de HELLO e aceito antes do handshake; quadros malformados ou fora do limite sao descartados em
 * silencio (nunca derrubam o jogador nem o servidor); ha um limite de quadros por segundo por jogador.
 */
public final class ServerProtocol {
	private ServerProtocol() {}

	/** Quadros por segundo permitidos por jogador (reposicao continua; rajada maxima = BURST). */
	public static final double RATE_PER_SEC = 60;
	public static final double BURST = 120;
	/** Menor intervalo entre dois HELLO respondidos ao mesmo jogador. */
	static final long HELLO_MIN_GAP_MS = 500;

	private static final class Bucket {
		double tokens = BURST;
		long last;
		long lastHello;
		int violations;
	}

	private static final Map<UUID, Bucket> BUCKETS = new HashMap<>();

	/** Contadores de diagnostico (testes e /celularcraft status). */
	public static volatile long accepted, dropped;

	public static synchronized void forget(UUID id) {
		BUCKETS.remove(id);
	}

	public static synchronized void reset() {
		BUCKETS.clear();
		accepted = 0;
		dropped = 0;
	}

	/** Chamado pelo host para cada mensagem recebida em celularcraft:main. */
	public static void receive(Host host, Host.Player p, byte[] f, long nowMs) {
		PhoneManager pm = PhoneManager.I;
		if (p == null || f == null || f.length < 1 || f.length > Protocol.MAX_WIRE || !pm.running()) {
			dropped++;
			return;
		}
		if (!take(p.uuid(), nowMs)) {
			dropped++;
			return;
		}
		try {
			int t = Protocol.type(f);
			if (t == Protocol.HELLO) {
				hello(host, p, f, nowMs);
				return;
			}
			if (!pm.isModded(p)) {   // sem handshake valido: ignora (nada especifico do CelularCraft volta ao jogador)
				dropped++;
				return;
			}
			switch (t) {
				case Protocol.JSON_C2S -> {
					if (f.length - 1 > Protocol.MAX_JSON_C2S * 4) {   // UTF-8: ate 4 bytes por caractere
						dropped++;
						return;
					}
					pm.handle(p, Protocol.jsonBody(f));
				}
				case Protocol.FRAME_C2S -> pm.onFrame(p, Protocol.bodyBytes(f));
				case Protocol.PHOTO_CHUNK_C2S -> {
					if (f.length < 4) {
						dropped++;
						return;
					}
					int idx = ((f[1] & 255) << 8) | (f[2] & 255);
					pm.onPhotoChunk(p, idx, Arrays.copyOfRange(f, 3, f.length));
				}
				default -> {
					dropped++;
					return;
				}
			}
			accepted++;
		} catch (Exception e) {
			dropped++;
			Log.warn("Quadro invalido de {} ignorado: {}", p.name(), e.toString());
		}
	}

	private static void hello(Host host, Host.Player p, byte[] f, long now) throws java.io.IOException {
		Protocol.Hello h = Protocol.parseHello(f);
		synchronized (ServerProtocol.class) {
			Bucket b = BUCKETS.computeIfAbsent(p.uuid(), k -> new Bucket());
			if (now - b.lastHello < HELLO_MIN_GAP_MS) {
				dropped++;
				return;
			}
			b.lastHello = now;
		}
		int v = Protocol.negotiate(h.version(), h.minVersion());
		if (v < 0) {
			host.send(p, Protocol.incompat("Versao do protocolo incompativel: cliente " + h.minVersion() + "-" + h.version()
				+ ", servidor " + Protocol.MIN_VERSION + "-" + Protocol.VERSION));
			Log.info("{} usa o CelularCraft {} (protocolo {}-{}), incompativel com este servidor ({}-{})", p.name(),
				h.modVersion(), h.minVersion(), h.version(), Protocol.MIN_VERSION, Protocol.VERSION);
			dropped++;
			return;
		}
		int features = h.features() & Protocol.CLIENT_FEATURES;
		// F_VOICE so quando a integracao com o Simple Voice Chat esta REALMENTE operante (nao apenas instalado).
		if (Voice.available()) features |= Protocol.F_VOICE;
		host.send(p, Protocol.welcome(v, features, host.implName(), host.implVersion()));
		PhoneManager.I.markModded(p);
		accepted++;
	}

	private static synchronized boolean take(UUID id, long now) {
		Bucket b = BUCKETS.computeIfAbsent(id, k -> new Bucket());
		if (b.last != 0) b.tokens = Math.min(BURST, b.tokens + (now - b.last) / 1000.0 * RATE_PER_SEC);
		b.last = now;
		if (b.tokens < 1) {
			b.violations++;
			return false;
		}
		b.tokens -= 1;
		return true;
	}
}
