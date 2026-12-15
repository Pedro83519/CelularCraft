package com.celularcraft;

import com.celularcraft.cosmetics.Catalog;
import com.celularcraft.cosmetics.Limits;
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

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	/** Id de conversa privada: igual no cliente e no servidor. */
	public static String dmId(String a, String b) {
		return a.compareTo(b) < 0 ? "dm:" + a + ":" + b : "dm:" + b + ":" + a;
	}

	@Override
	public void onInitialize() {
		Path cfg = FabricLoader.getInstance().getConfigDir().resolve(MOD_ID);
		Limits.load(cfg.resolve("cosmetics.json"));
		Catalog.set(Catalog.load(cfg.resolve("packs"), cfg.resolve("trusted-creators.json")));
		PayloadTypeRegistry.playC2S().register(PhonePayloads.C2S.TYPE, PhonePayloads.C2S.CODEC);
		PayloadTypeRegistry.playS2C().register(PhonePayloads.S2C.TYPE, PhonePayloads.S2C.CODEC);
		PayloadTypeRegistry.playS2C().register(PhonePayloads.Sfx.TYPE, PhonePayloads.Sfx.CODEC);
		PayloadTypeRegistry.playC2S().register(PhonePayloads.FrameC2S.TYPE, PhonePayloads.FrameC2S.CODEC);
		PayloadTypeRegistry.playS2C().register(PhonePayloads.FrameS2C.TYPE, PhonePayloads.FrameS2C.CODEC);

		ServerPlayNetworking.registerGlobalReceiver(PhonePayloads.C2S.TYPE,
			(payload, context) -> PhoneManager.I.handle(context.player(), payload.json()));

		PayloadTypeRegistry.playC2S().register(PhonePayloads.PhotoC2S.TYPE, PhonePayloads.PhotoC2S.CODEC);
		PayloadTypeRegistry.playS2C().register(PhonePayloads.PhotoS2C.TYPE, PhonePayloads.PhotoS2C.CODEC);
		PayloadTypeRegistry.playS2C().register(PhonePayloads.Held.TYPE, PhonePayloads.Held.CODEC);

		ServerPlayNetworking.registerGlobalReceiver(PhonePayloads.PhotoC2S.TYPE,
			(payload, context) -> PhoneManager.I.onPhotoChunk(context.player(), payload.idx(), payload.data()));

		ServerPlayNetworking.registerGlobalReceiver(PhonePayloads.FrameC2S.TYPE,
			(payload, context) -> PhoneManager.I.onFrame(context.player(), payload.data()));

		ServerLifecycleEvents.SERVER_STARTED.register(PhoneManager.I::onServerStart);
		ServerLifecycleEvents.SERVER_STOPPING.register(PhoneManager.I::onServerStop);
		ServerTickEvents.END_SERVER_TICK.register(server -> PhoneManager.I.tick());
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> PhoneManager.I.onJoin(handler.getPlayer()));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> PhoneManager.I.onLeave(handler.getPlayer()));

		LOGGER.info("CelularCraft carregado");
	}
}
