package com.celularcraft.voice;

import com.celularcraft.Host;
import com.celularcraft.PhoneManager;
import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.audiochannel.StaticAudioChannel;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStoppedEvent;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/** Ponte com o Simple Voice Chat: roteia a voz das chamadas e toca audios gravados. */
public class PhoneVoicePlugin implements VoicechatPlugin {
	private static volatile VoicechatServerApi api;
	private static final Map<String, StaticAudioChannel> CHANNELS = new ConcurrentHashMap<>();
	private static final Map<UUID, ScheduledFuture<?>> PLAYING = new ConcurrentHashMap<>();
	private static final ScheduledExecutorService POOL = Executors.newScheduledThreadPool(2, r -> {
		Thread t = new Thread(r, "celularcraft-audio");
		t.setDaemon(true);
		return t;
	});

	@Override
	public String getPluginId() {
		return "celularcraft";
	}

	@Override
	public void initialize(VoicechatApi voicechatApi) {
	}

	@Override
	public void registerEvents(EventRegistration registration) {
		registration.registerEvent(VoicechatServerStartedEvent.class, e -> api = e.getVoicechat());
		registration.registerEvent(VoicechatServerStoppedEvent.class, e -> api = null);   // voz indisponivel de novo: F_VOICE deixa de ser anunciado
		registration.registerEvent(MicrophonePacketEvent.class, PhoneVoicePlugin::onMic);
	}

	private static void onMic(MicrophonePacketEvent e) {
		VoicechatConnection con = e.getSenderConnection();
		if (con == null || con.getPlayer() == null) return;
		UUID id = con.getPlayer().getUuid();
		byte[] data = e.getPacket().getOpusEncodedData();
		if (PhoneManager.I.onMic(id, data)) {
			e.cancel(); // em chamada/gravando: ninguem por perto ouve
		}
	}

	public static boolean available() {
		return api != null;
	}

	public static boolean connected(UUID player) {
		VoicechatServerApi a = api;
		return a != null && a.getConnectionOf(player) != null;
	}

	/** Reenvia um pacote de voz de "from" diretamente para "to" (sem distancia). */
	public static void forward(UUID from, Host.Player to, byte[] opus) {
		VoicechatServerApi a = api;
		if (a == null) return;
		String key = from + ">" + to.uuid();
		StaticAudioChannel ch = CHANNELS.get(key);
		if (ch == null) {
			VoicechatConnection con = a.getConnectionOf(to.uuid());
			if (con == null) return;
			ch = a.createStaticAudioChannel(UUID.randomUUID(), a.fromServerLevel(to.voiceLevel()), con);
			if (ch == null) return;
			CHANNELS.put(key, ch);
		}
		ch.send(opus);
	}

	public static void dropChannels(UUID player) {
		String s = player.toString();
		CHANNELS.keySet().removeIf(k -> k.contains(s));
	}

	/** Toca uma lista de frames opus (20 ms cada) so para o jogador. */
	public static boolean play(Host.Player p, List<byte[]> frames) {
		VoicechatServerApi a = api;
		if (a == null || frames.isEmpty()) return false;
		VoicechatConnection con = a.getConnectionOf(p.uuid());
		if (con == null) return false;
		StaticAudioChannel ch = a.createStaticAudioChannel(UUID.randomUUID(), a.fromServerLevel(p.voiceLevel()), con);
		if (ch == null) return false;
		stop(p.uuid());
		final UUID id = p.uuid();
		final int[] i = {0};
		final ScheduledFuture<?>[] f = new ScheduledFuture<?>[1];
		f[0] = POOL.scheduleAtFixedRate(() -> {
			try {
				if (i[0] >= frames.size()) {
					f[0].cancel(false);
					PLAYING.remove(id);
					return;
				}
				ch.send(frames.get(i[0]++));
			} catch (Exception ex) {
				f[0].cancel(false);
				PLAYING.remove(id);
			}
		}, 40, 20, TimeUnit.MILLISECONDS);
		PLAYING.put(id, f[0]);
		return true;
	}

	public static void stop(UUID id) {
		ScheduledFuture<?> f = PLAYING.remove(id);
		if (f != null) f.cancel(false);
	}
}
