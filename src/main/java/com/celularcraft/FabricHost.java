package com.celularcraft;

import com.celularcraft.cosmetics.Catalog;
import com.celularcraft.cosmetics.Shapes;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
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

	/** Particula do item. "dust" usa a cor e o tamanho do item; as demais particulas tem cor propria. */
	public static ParticleOptions particle(Catalog.Item it) {
		if (it.particle.equals("dust")) return new DustParticleOptions(it.color & 0xFFFFFF, it.size);
		return switch (it.particle) {
			case "heart" -> ParticleTypes.HEART;
			case "note" -> ParticleTypes.NOTE;
			case "flame" -> ParticleTypes.FLAME;
			case "soul_fire_flame" -> ParticleTypes.SOUL_FIRE_FLAME;
			case "end_rod" -> ParticleTypes.END_ROD;
			case "enchant" -> ParticleTypes.ENCHANT;
			case "happy_villager" -> ParticleTypes.HAPPY_VILLAGER;
			case "snowflake" -> ParticleTypes.SNOWFLAKE;
			case "electric_spark" -> ParticleTypes.ELECTRIC_SPARK;
			case "glow" -> ParticleTypes.GLOW;
			case "witch" -> ParticleTypes.WITCH;
			case "crit" -> ParticleTypes.CRIT;
			case "soul" -> ParticleTypes.SOUL;
			case "cherry_leaves" -> ParticleTypes.CHERRY_LEAVES;
			case "firework" -> ParticleTypes.FIREWORK;
			default -> null;
		};
	}

	@Override
	public Shapes.Sink emitter(Host.Player owner, Catalog.Item item) {
		ParticleOptions po = particle(item);
		if (po == null || !(((FPlayer) owner).sp().level() instanceof ServerLevel sl)) return null;
		return (x, y, z) -> sl.sendParticles(po, x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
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
