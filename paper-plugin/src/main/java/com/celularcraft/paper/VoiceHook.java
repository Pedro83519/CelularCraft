package com.celularcraft.paper;

import com.celularcraft.voice.PhoneVoicePlugin;
import de.maxhenkel.voicechat.api.BukkitVoicechatService;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Isolada em uma classe propria: so e carregada quando o plugin "voicechat" esta presente, para que o CelularCraft
 * funcione normalmente (mensagens, grupos, fotos...) em servidores sem o Simple Voice Chat.
 */
final class VoiceHook {
	private VoiceHook() {}

	static boolean register(JavaPlugin plugin) {
		BukkitVoicechatService service = plugin.getServer().getServicesManager().load(BukkitVoicechatService.class);
		if (service == null) return false;
		service.registerPlugin(new PhoneVoicePlugin());
		return true;
	}
}
