package com.celularcraft.client;

import com.celularcraft.CelularCraft;
import com.celularcraft.CelularPayload;
import com.celularcraft.ClientProtocol;
import com.celularcraft.Protocol;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Ponte do cliente com o canal celularcraft:main. Nao consulta canSend(): em Paper/Purpur quem decide se o servidor
 * entende o protocolo e o handshake HELLO/WELCOME (ver {@link ServerSupport}), nao o registro de canais do Fabric.
 */
public final class ClientNet {
	private ClientNet() {}

	static final ClientProtocol PROTO = new ClientProtocol();

	public static String modVersion() {
		return FabricLoader.getInstance().getModContainer(CelularCraft.MOD_ID)
			.map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?");
	}

	/** Envia um quadro; false se nao ha conexao no momento. Nunca lanca. */
	public static boolean send(byte[] frame) {
		if (frame == null || frame.length > Protocol.MAX_WIRE) return false;
		try {
			ClientPlayNetworking.send(new CelularPayload(frame));
			return true;
		} catch (RuntimeException e) {
			return false;
		}
	}

	/** Comando JSON do celular (so apos o handshake: quem decide e o chamador, via ServerSupport). */
	public static boolean sendJson(String json) {
		if (json.length() > Protocol.MAX_JSON_C2S) return false;
		return send(Protocol.json(Protocol.JSON_C2S, json));
	}

	public static boolean sendHello() {
		return send(Protocol.hello(Protocol.VERSION, Protocol.MIN_VERSION, Protocol.CLIENT_FEATURES, modVersion()));
	}

	public static void receive(byte[] data, ClientProtocol.Listener l) {
		PROTO.receive(data, l);
	}

	public static void reset() {
		PROTO.reset();
	}
}
