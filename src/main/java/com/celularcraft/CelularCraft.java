package com.celularcraft;

import com.celularcraft.cosmetics.Catalog;
import com.celularcraft.cosmetics.Limits;
import com.celularcraft.voice.Voice;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.Identifier;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CelularCraft implements ModInitializer {
	public static final String MOD_ID = "celularcraft";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	private static volatile Host host;

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	/** Id de conversa privada: igual no cliente e no servidor. */
	public static String dmId(String a, String b) {
		return Protocol.dmId(a, b);
	}

	@Override
	public void onInitialize() {
		Path cfg = FabricLoader.getInstance().getConfigDir().resolve(MOD_ID);
		Log.setSink((lv, m, t) -> {
			switch (lv) {
				case "ERROR" -> LOGGER.error(m, t);
				case "WARN" -> LOGGER.warn(m);
				default -> LOGGER.info(m);
			}
		});
		Limits.load(cfg.resolve("cosmetics.json"));
		Catalog.set(Catalog.load(cfg.resolve("packs"), cfg.resolve("trusted-creators.json")));
		PayloadTypeRegistry.playC2S().register(CelularPayload.TYPE, CelularPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(CelularPayload.TYPE, CelularPayload.CODEC);

		// Todo o protocolo passa por celularcraft:main (mesmo formato do plugin Paper). O handshake HELLO/WELCOME
		// substitui o antigo canSend: so quem completou o handshake e tratado como cliente com o mod.
		ServerPlayNetworking.registerGlobalReceiver(CelularPayload.TYPE, (payload, context) ->
			ServerProtocol.receive(host, new FabricHost.FPlayer(context.player()), payload.data(), System.currentTimeMillis()));

		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			Voice.setLoaded(FabricLoader.getInstance().isModLoaded("voicechat"));
			host = new FabricHost(server);
			ServerProtocol.reset();
			PhoneManager.I.onServerStart(host);
		});
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			PhoneManager.I.onServerStop();
			host = null;
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> PhoneManager.I.tick());
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> PhoneManager.I.onJoin(new FabricHost.FPlayer(handler.getPlayer())));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			ServerProtocol.forget(handler.getPlayer().getUUID());
			PhoneManager.I.onLeave(new FabricHost.FPlayer(handler.getPlayer()));
		});

		LOGGER.info("CelularCraft carregado");
	}
}
