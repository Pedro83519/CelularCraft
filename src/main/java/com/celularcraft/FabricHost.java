package com.celularcraft;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Adaptador do nucleo para um servidor Fabric (inclui o servidor interno do singleplayer / LAN). */
public final class FabricHost implements Host {
	private final MinecraftServer server;

	public FabricHost(MinecraftServer server) {
		this.server = server;
	}

	/** Jogador Fabric visto pelo nucleo. */
	public record FPlayer(ServerPlayer sp) implements Host.Player {
		@Override public UUID uuid() { return sp.getUUID(); }
		@Override public String name() { return sp.getName().getString(); }
		@Override public int blockX() { return sp.getBlockX(); }
		@Override public int blockY() { return sp.getBlockY(); }
		@Override public int blockZ() { return sp.getBlockZ(); }
		@Override public double x() { return sp.getX(); }
		@Override public double y() { return sp.getY(); }
		@Override public double z() { return sp.getZ(); }
		@Override public float bodyYaw() { return sp.yBodyRot; }
		@Override public double height() { return sp.getBbHeight(); }
		@Override public boolean spectator() { return sp.isSpectator(); }
		@Override public boolean invisible() { return sp.isInvisible(); }
		@Override public boolean dead() { return sp.isDeadOrDying(); }
		@Override public void actionBar(String text) { sp.displayClientMessage(Component.literal(text), true); }
		@Override public Object voiceLevel() { return sp.level(); }
	}

	@Override
	public List<? extends Host.Player> players() {
		List<FPlayer> out = new ArrayList<>();
		for (ServerPlayer p : server.getPlayerList().getPlayers()) out.add(new FPlayer(p));
		return out;
	}

	@Override
	public Host.Player player(UUID id) {
		ServerPlayer p = id == null ? null : server.getPlayerList().getPlayer(id);
		return p == null ? null : new FPlayer(p);
	}

	@Override
	public Path dataDir() {
		return server.getWorldPath(LevelResource.ROOT).resolve("celularcraft");
	}

	@Override
	public void send(Host.Player p, byte[] frame) {
		ServerPlayNetworking.send(((FPlayer) p).sp(), new CelularPayload(frame));
	}

	@Override
	public String implName() {
		return "fabric";
	}

	@Override
	public String implVersion() {
		return FabricLoader.getInstance().getModContainer(CelularCraft.MOD_ID)
			.map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?");
	}
}
