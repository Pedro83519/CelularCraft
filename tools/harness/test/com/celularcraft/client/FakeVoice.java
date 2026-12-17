package com.celularcraft.client;

import com.celularcraft.Host;
import com.celularcraft.voice.Voice;

import java.util.*;

/** Ponte de voz falsa (registra o que o servidor faria no Simple Voice Chat). So para testes. */
public final class FakeVoice implements Voice.Bridge {
	public static final Set<UUID> CONNECTED = new HashSet<>();
	public static final List<String> LOG = new ArrayList<>();
	public static boolean AVAILABLE = true;

	public static void install() {
		CONNECTED.clear();
		LOG.clear();
		AVAILABLE = true;
		Voice.setBridge(new FakeVoice());
	}

	@Override public boolean available() { return AVAILABLE; }
	@Override public boolean connected(UUID p) { return CONNECTED.contains(p); }
	@Override public void forward(UUID from, Host.Player to, byte[] opus) { LOG.add("fwd " + from + ">" + to.uuid()); }
	@Override public void dropChannels(UUID p) { LOG.add("drop " + p); }
	@Override public boolean play(Host.Player p, List<byte[]> frames) { LOG.add("play " + frames.size()); return true; }
	@Override public void stop(UUID id) { }
}
