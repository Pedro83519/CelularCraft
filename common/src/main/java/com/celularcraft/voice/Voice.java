package com.celularcraft.voice;

import com.celularcraft.Host;

import java.util.List;
import java.util.UUID;

/**
 * Fachada do Simple Voice Chat: so toca na API do SVC se ele estiver instalado (assim o mod/plugin roda sem ele).
 * A plataforma chama {@link #setLoaded(boolean)} no inicio; sem SVC, tudo aqui responde "indisponivel" e as chamadas
 * de voz sao recusadas com aviso (nunca simuladas). Os testes instalam uma {@link Bridge} falsa via {@link #setBridge}.
 */
public final class Voice {
	private Voice() {}

	public interface Bridge {
		boolean available();

		boolean connected(UUID player);

		void forward(UUID from, Host.Player to, byte[] opus);

		void dropChannels(UUID player);

		boolean play(Host.Player p, List<byte[]> frames);

		void stop(UUID id);
	}

	/** Ponte real com o SVC; so e instanciada (e PhoneVoicePlugin so e carregada) quando o SVC esta presente. */
	private static final class Svc implements Bridge {
		@Override public boolean available() { return PhoneVoicePlugin.available(); }
		@Override public boolean connected(UUID player) { return PhoneVoicePlugin.connected(player); }
		@Override public void forward(UUID from, Host.Player to, byte[] opus) { PhoneVoicePlugin.forward(from, to, opus); }
		@Override public void dropChannels(UUID player) { PhoneVoicePlugin.dropChannels(player); }
		@Override public boolean play(Host.Player p, List<byte[]> frames) { return PhoneVoicePlugin.play(p, frames); }
		@Override public void stop(UUID id) { PhoneVoicePlugin.stop(id); }
	}

	private static volatile Bridge bridge;

	/** A plataforma informa, no inicio, se o Simple Voice Chat esta instalado. */
	public static void setLoaded(boolean loaded) {
		bridge = loaded ? new Svc() : null;
	}

	public static void setBridge(Bridge b) {
		bridge = b;
	}

	public static boolean available() {
		Bridge b = bridge;
		return b != null && b.available();
	}

	/** O jogador esta conectado ao Simple Voice Chat (mod no cliente + conexao de voz estabelecida)? */
	public static boolean connected(UUID player) {
		Bridge b = bridge;
		return b != null && b.connected(player);
	}

	public static void forward(UUID from, Host.Player to, byte[] opus) {
		Bridge b = bridge;
		if (b != null) b.forward(from, to, opus);
	}

	public static void dropChannels(UUID player) {
		Bridge b = bridge;
		if (b != null) b.dropChannels(player);
	}

	public static boolean play(Host.Player p, List<byte[]> frames) {
		Bridge b = bridge;
		return b != null && b.play(p, frames);
	}

	public static void stop(UUID id) {
		Bridge b = bridge;
		if (b != null) b.stop(id);
	}
}
