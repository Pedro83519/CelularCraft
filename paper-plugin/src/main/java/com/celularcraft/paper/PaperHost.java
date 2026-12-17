package com.celularcraft.paper;

import com.celularcraft.Host;
import com.celularcraft.Protocol;
import com.celularcraft.cosmetics.Catalog;
import com.celularcraft.cosmetics.Shapes;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Adaptador do nucleo para Paper/Purpur. Mantem um mapa proprio de jogadores online (atualizado nos eventos de
 * entrada/saida, na thread principal) para que as consultas feitas pela thread de voz do Simple Voice Chat nao
 * toquem em estruturas internas do servidor.
 */
public final class PaperHost implements Host {
	// Atencao: aqui "Player" sem qualificador seria Host.Player (tipo membro herdado de Host), nao o do Bukkit.
	private final Plugin plugin;
	private final Path dataDir;
	private final Map<UUID, PPlayer> online = new ConcurrentHashMap<>();

	public PaperHost(Plugin plugin, Path dataDir) {
		this.plugin = plugin;
		this.dataDir = dataDir;
	}

	/** Jogador Paper visto pelo nucleo. */
	public record PPlayer(org.bukkit.entity.Player p) implements Host.Player {
		@Override public UUID uuid() { return p.getUniqueId(); }
		@Override public String name() { return p.getName(); }
		@Override public int blockX() { return p.getLocation().getBlockX(); }
		@Override public int blockY() { return p.getLocation().getBlockY(); }
		@Override public int blockZ() { return p.getLocation().getBlockZ(); }
		@Override public double x() { return p.getLocation().getX(); }
		@Override public double y() { return p.getLocation().getY(); }
		@Override public double z() { return p.getLocation().getZ(); }
		/** A API do Bukkit nao expoe a rotacao do corpo; usa a da cabeca (a mesma convencao: 0 = +Z). */
		@Override public float bodyYaw() { return p.getLocation().getYaw(); }
		@Override public double height() { return p.getHeight(); }
		@Override public boolean spectator() { return p.getGameMode() == GameMode.SPECTATOR; }
		@Override public boolean invisible() { return p.isInvisible(); }
		@Override public boolean dead() { return p.isDead(); }
		@Override public void actionBar(String text) { p.sendActionBar(Component.text(text)); }
		@Override public Object voiceLevel() { return p.getWorld(); }
	}

	/** Registra o jogador (evento de entrada) e devolve o wrapper. */
	public PPlayer join(org.bukkit.entity.Player p) {
		PPlayer w = new PPlayer(p);
		online.put(p.getUniqueId(), w);
		return w;
	}

	public PPlayer quit(org.bukkit.entity.Player p) {
		PPlayer w = online.remove(p.getUniqueId());
		return w != null ? w : new PPlayer(p);
	}

	public PPlayer wrap(org.bukkit.entity.Player p) {
		PPlayer w = online.get(p.getUniqueId());
		return w != null ? w : join(p);
	}

	public void clear() {
		online.clear();
	}

	@Override
	public List<? extends Host.Player> players() {
		return new ArrayList<>(online.values());
	}

	@Override
	public Host.Player player(UUID id) {
		return id == null ? null : online.get(id);
	}

	@Override
	public Path dataDir() {
		return dataDir;
	}

	@Override
	public void send(Host.Player p, byte[] frame) {
		// Paper so entrega se o cliente registrou o canal (minecraft:register) - o mod Fabric faz isso ao entrar.
		((PPlayer) p).p().sendPluginMessage(plugin, Protocol.CHANNEL, frame);
	}

	@Override
	public Shapes.Sink emitter(Host.Player owner, Catalog.Item item) {
		// Os nomes do catalogo sao os ids vanilla das particulas (heart, note, dust, ...): busca direto no registro.
		Particle particle = Registry.PARTICLE_TYPE.get(NamespacedKey.minecraft(item.particle));
		if (particle == null) return null;
		World w = ((PPlayer) owner).p().getWorld();
		final Object data = item.particle.equals("dust")
			? new Particle.DustOptions(Color.fromRGB(item.color & 0xFFFFFF), item.size) : null;
		return (x, y, z) -> w.spawnParticle(particle, x, y, z, 1, 0.0, 0.0, 0.0, 0.0, data);
	}

	@Override
	public String implName() {
		return plugin.getServer().getName().toLowerCase();   // "Paper", "Purpur", ...
	}

	@Override
	public String implVersion() {
		return plugin.getPluginMeta().getVersion();
	}

	/** Usado por /celularcraft status. */
	public int onlineCount() {
		return online.size();
	}
}
