package com.celularcraft.paper;

import com.celularcraft.Log;
import com.celularcraft.PhoneManager;
import com.celularcraft.Protocol;
import com.celularcraft.ServerProtocol;
import com.celularcraft.cosmetics.Catalog;
import com.celularcraft.cosmetics.FxEngine;
import com.celularcraft.cosmetics.Limits;
import com.celularcraft.voice.Voice;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;

import java.nio.file.Path;
import java.util.List;
import java.util.logging.Level;

/**
 * CelularCraft para servidores Paper/Purpur (sem Fabric no servidor). Fala o protocolo celularcraft:main
 * (PROTOCOLO.md) com os clientes que tem o mod Fabric; jogadores sem o mod entram normalmente e nao recebem nada
 * especifico do CelularCraft, alem dos avisos de barra de acao (mensagens/chamadas) e das particulas dos cosmeticos.
 */
public final class CelularCraftPlugin extends JavaPlugin implements Listener, PluginMessageListener {
	private PaperHost host;
	private boolean voiceRegistered;
	private boolean voiceError;

	/** Estado real da voz, para log e /celularcraft status. */
	private String voiceState() {
		if (Voice.available()) return "integrado (anunciando F_VOICE)";
		if (voiceRegistered) return "registrado, aguardando o servidor de voz iniciar (sem F_VOICE por enquanto)";
		return voiceError ? "com erro (voz desativada)" : "ausente";
	}

	@Override
	public void onEnable() {
		Log.setSink((lv, m, t) -> {
			Level l = switch (lv) {
				case "ERROR" -> Level.SEVERE;
				case "WARN" -> Level.WARNING;
				default -> Level.INFO;
			};
			if (t != null) getLogger().log(l, m, t);
			else getLogger().log(l, m);
		});
		Path root = getDataFolder().toPath();
		loadCosmetics(root);

		boolean svc = getServer().getPluginManager().isPluginEnabled("voicechat");
		host = new PaperHost(this, root.resolve("data"));
		// Presenca do plugin NAO e integracao: F_VOICE so e anunciado quando Voice.available() (registro feito E servidor
		// de voz iniciado, ver PhoneVoicePlugin). Qualquer falha deixa a voz desligada e o resto do plugin funcionando.
		voiceRegistered = false;
		voiceError = false;
		if (svc) {
			try {
				voiceRegistered = VoiceHook.register(this);
			} catch (Throwable t) {   // API do Simple Voice Chat incompativel: o resto do plugin segue funcionando
				voiceError = true;
				getLogger().log(Level.WARNING, "Nao foi possivel integrar com o Simple Voice Chat; chamadas de voz desativadas", t);
			}
			if (!voiceRegistered && !voiceError) {
				voiceError = true;
				getLogger().warning("Simple Voice Chat presente, mas o servico da API nao esta disponivel; chamadas de voz desativadas");
			}
		}
		Voice.setLoaded(voiceRegistered);

		getServer().getMessenger().registerOutgoingPluginChannel(this, Protocol.CHANNEL);
		getServer().getMessenger().registerIncomingPluginChannel(this, Protocol.CHANNEL, this);
		getServer().getPluginManager().registerEvents(this, this);

		ServerProtocol.reset();
		PhoneManager.I.onServerStart(host);
		for (Player p : getServer().getOnlinePlayers()) PhoneManager.I.onJoin(host.join(p));   // /reload
		getServer().getScheduler().runTaskTimer(this, PhoneManager.I::tick, 1L, 1L);

		getLogger().info("CelularCraft " + getPluginMeta().getVersion() + " ativo: protocolo " + Protocol.VERSION
			+ ", canal " + Protocol.CHANNEL + ", Simple Voice Chat: " + voiceState());
	}

	private void loadCosmetics(Path root) {
		Limits.load(root.resolve("cosmetics.json"));
		Catalog.set(Catalog.load(root.resolve("packs"), root.resolve("trusted-creators.json")));
	}

	@Override
	public void onDisable() {
		getServer().getScheduler().cancelTasks(this);
		getServer().getMessenger().unregisterIncomingPluginChannel(this);
		getServer().getMessenger().unregisterOutgoingPluginChannel(this);
		PhoneManager.I.onServerStop();   // salva os dados
		if (host != null) host.clear();
		ServerProtocol.reset();
	}

	// ------------------------------------------------------------------ eventos
	@EventHandler(priority = EventPriority.MONITOR)
	public void onJoin(PlayerJoinEvent e) {
		PhoneManager.I.onJoin(host.join(e.getPlayer()));
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onQuit(PlayerQuitEvent e) {
		ServerProtocol.forget(e.getPlayer().getUniqueId());
		PhoneManager.I.onLeave(host.quit(e.getPlayer()));
	}

	/** Mensagem de plugin recebida do cliente (thread principal). So o nosso canal e tratado. */
	@Override
	public void onPluginMessageReceived(String channel, Player player, byte[] message) {
		if (!Protocol.CHANNEL.equals(channel) || host == null) return;
		ServerProtocol.receive(host, host.wrap(player), message, System.currentTimeMillis());
	}

	// ------------------------------------------------------------------ /celularcraft
	@Override
	public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
		if (!s.hasPermission("celularcraft.admin")) {
			s.sendMessage("Sem permissao.");
			return true;
		}
		String sub = a.length == 0 ? "status" : a[0].toLowerCase();
		switch (sub) {
			case "status" -> {
				s.sendMessage("CelularCraft " + getPluginMeta().getVersion() + " - protocolo " + Protocol.MIN_VERSION + "-" + Protocol.VERSION
					+ " (" + Protocol.CHANNEL + ")");
				s.sendMessage("Jogadores online: " + host.onlineCount() + ", com o mod: " + PhoneManager.I.moddedCount());
				s.sendMessage("Quadros aceitos/descartados: " + ServerProtocol.accepted + "/" + ServerProtocol.dropped);
				s.sendMessage("Simple Voice Chat: " + voiceState());
				s.sendMessage("Cosmeticos: " + Catalog.get().collections().size() + " colecoes, " + Catalog.get().items().size() + " itens; "
					+ "ultimo passo: " + FxEngine.lastStepPoints + " pontos, " + FxEngine.lastStepPlayers + " jogadores");
			}
			case "reload" -> {
				loadCosmetics(getDataFolder().toPath());
				s.sendMessage("Cosmeticos recarregados: " + Catalog.get().items().size() + " itens. (Dados de jogadores nao mudam.)");
			}
			default -> s.sendMessage("Uso: /" + label + " <status|reload>");
		}
		return true;
	}

	@Override
	public List<String> onTabComplete(CommandSender s, Command c, String alias, String[] a) {
		return a.length == 1 ? List.of("status", "reload") : List.of();
	}
}
