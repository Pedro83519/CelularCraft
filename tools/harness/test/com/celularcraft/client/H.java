package com.celularcraft.client;

import com.celularcraft.FabricHost;
import com.celularcraft.Host;
import com.celularcraft.PhoneManager;
import com.celularcraft.Protocol;
import com.celularcraft.ServerProtocol;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Cola dos testes com o codigo real: FabricHost + ServerProtocol + PhoneManager sobre os stubs do Minecraft.
 * Todo comando do "cliente" passa pelo protocolo de verdade (quadro celularcraft:main), nunca direto no PhoneManager.
 */
public final class H {
	private H() {}

	static FabricHost host;
	/** Relogio falso do protocolo (ms): cada quadro avanca 20 ms, entao o limite de quadros por segundo e deterministico. */
	static long now = 1_000_000;

	static FabricHost.FPlayer w(ServerPlayer p) { return new FabricHost.FPlayer(p); }

	static void start(MinecraftServer srv) {
		host = new FabricHost(srv);
		ServerProtocol.reset();
		FakeVoice.install();
		PhoneManager.I.onServerStart(host);
	}

	static void stop() { PhoneManager.I.onServerStop(); }

	/** Entra no servidor; se o cliente deste jogador tem o mod, ele faz o handshake logo em seguida (como no jogo real). */
	static void join(ServerPlayer p) {
		PhoneManager.I.onJoin(w(p));
		if (p.declaresMod) hello(p);
	}

	static void leave(ServerPlayer p) {
		ServerProtocol.forget(p.getUUID());
		PhoneManager.I.onLeave(w(p));
	}

	static void hello(ServerPlayer p) {
		ServerProtocol.receive(host, w(p), Protocol.hello(Protocol.VERSION, Protocol.MIN_VERSION, Protocol.CLIENT_FEATURES, "test"), (now += 20));
	}

	static void raw(ServerPlayer p, byte[] frame) {
		ServerProtocol.receive(host, w(p), frame, (now += 20));
	}

	static void handle(ServerPlayer p, String json) { raw(p, Protocol.json(Protocol.JSON_C2S, json)); }

	static void frame(ServerPlayer p, byte[] png) { raw(p, Protocol.frame(Protocol.FRAME_C2S, png)); }

	static void chunk(ServerPlayer p, int idx, byte[] data) { raw(p, Protocol.photoChunk(idx, data)); }
}
