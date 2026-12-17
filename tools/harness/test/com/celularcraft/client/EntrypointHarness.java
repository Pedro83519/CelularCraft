package com.celularcraft.client;

import com.celularcraft.CelularCraft;
import com.celularcraft.CelularPayload;
import com.celularcraft.FabricHost;
import com.celularcraft.PhoneManager;
import com.celularcraft.Protocol;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

import java.nio.file.Files;
import java.util.UUID;

import static com.celularcraft.client.Harness.check;

/**
 * Compila e executa a inicializacao Fabric REAL (src/main/java/com/celularcraft/CelularCraft.java) contra os stubs do Fabric
 * e o nucleo compartilhado REAL (common/): registro do payload, ciclo de vida do servidor, JOIN/DISCONNECT, handshake pelo
 * receptor registrado. Prova que a integracao Fabric usa o contrato atual de common/ (Voice.setLoaded, PhoneManager.onServerStart(Host),
 * Host.Player via FabricHost.FPlayer...). Stubs: NAO prova compatibilidade com o Fabric API real.
 */
public final class EntrypointHarness {
	private EntrypointHarness() {}

	@SuppressWarnings("unchecked")
	static void run() throws Exception {
		System.out.println("== ENTRYPOINT Fabric (CelularCraft.java real + common/ real; stubs so no Minecraft/Fabric) ==");
		FabricLoader.CONFIG = Files.createTempDirectory("ccentry");
		FabricLoader.VOICECHAT = true;   // SVC "instalado": a integracao so vale com a ponte real iniciada (nao e o caso aqui)
		new CelularCraft().onInitialize();

		check("payload celularcraft:main registrado nos dois sentidos (C2S e S2C)",
			PayloadTypeRegistry.REGISTERED.stream().anyMatch(s -> s.startsWith("c2s:") && s.endsWith("celularcraft:main"))
				&& PayloadTypeRegistry.REGISTERED.stream().anyMatch(s -> s.startsWith("s2c:") && s.endsWith("celularcraft:main")));
		ServerPlayNetworking.PlayPayloadHandler<CelularPayload> rx =
			(ServerPlayNetworking.PlayPayloadHandler<CelularPayload>) ServerPlayNetworking.RECEIVERS.get(CelularPayload.TYPE);
		check("um unico receptor global para o payload", rx != null && ServerPlayNetworking.RECEIVERS.size() == 1);
		check("ganchos de ciclo de vida, tique, JOIN e DISCONNECT registrados",
			ServerLifecycleEvents.SERVER_STARTED.listeners.size() == 1 && ServerLifecycleEvents.SERVER_STOPPING.listeners.size() == 1
				&& ServerTickEvents.END_SERVER_TICK.listeners.size() == 1 && ServerPlayConnectionEvents.JOIN.listeners.size() == 1
				&& ServerPlayConnectionEvents.DISCONNECT.listeners.size() == 1);

		MinecraftServer srv = new MinecraftServer(Files.createTempDirectory("ccentry-world"));
		ServerPlayer a = new ServerPlayer(UUID.randomUUID(), "Alice", true);
		ServerPlayer v = new ServerPlayer(UUID.randomUUID(), "Vanilla", false);
		srv.getPlayerList().players.add(a);
		srv.getPlayerList().players.add(v);

		ServerLifecycleEvents.SERVER_STARTED.listeners.get(0).onServerStarted(srv);
		ServerPlayConnectionEvents.JOIN.listeners.get(0).onPlayReady(new ServerGamePacketListenerImpl(a), null, srv);
		ServerPlayConnectionEvents.JOIN.listeners.get(0).onPlayReady(new ServerGamePacketListenerImpl(v), null, srv);
		check("antes do handshake ninguem e 'com mod' e nada foi enviado ao jogador sem o mod",
			!PhoneManager.I.isModded(new FabricHost.FPlayer(a)) && v.leaked.isEmpty() && v.inbox.isEmpty());

		// o "cliente" de Alice envia o HELLO pelo receptor registrado, como o Fabric faria
		rx.receive(new CelularPayload(Protocol.hello(Protocol.VERSION, Protocol.MIN_VERSION, Protocol.CLIENT_FEATURES, "entry")), () -> a);
		Ev.Welcome w = (Ev.Welcome) a.inbox.stream().filter(o -> o instanceof Ev.Welcome).findFirst().orElse(null);
		check("HELLO pelo receptor Fabric: WELCOME fabric entregue e Alice vira 'com mod'",
			w != null && w.w().impl().equals("fabric") && PhoneManager.I.isModded(new FabricHost.FPlayer(a)));
		check("SVC presente mas a integracao nao iniciou: WELCOME sem F_VOICE", (w.w().features() & Protocol.F_VOICE) == 0);
		check("Alice recebeu o estado inicial", a.inbox.stream().anyMatch(o -> o instanceof Ev.State));
		check("o jogador sem o mod continua sem receber nada", v.leaked.isEmpty() && v.inbox.isEmpty());

		ServerTickEvents.END_SERVER_TICK.listeners.get(0).onEndTick(srv);   // nao pode lancar
		ServerPlayConnectionEvents.DISCONNECT.listeners.get(0).onPlayDisconnect(new ServerGamePacketListenerImpl(a), srv);
		check("DISCONNECT: Alice deixa de ser 'com mod'", !PhoneManager.I.isModded(new FabricHost.FPlayer(a)));
		rx.receive(new CelularPayload(Protocol.json(Protocol.JSON_C2S, "{\"a\":\"sync\"}")), () -> a);
		check("depois de sair, quadros dela sao ignorados (novo handshake exigido)", !PhoneManager.I.isModded(new FabricHost.FPlayer(a)));

		check("com o servidor iniciado, o nucleo esta rodando", PhoneManager.I.running());
		ServerLifecycleEvents.SERVER_STOPPING.listeners.get(0).onServerStopping(srv);
		check("SERVER_STOPPING para o nucleo (dados salvos)", !PhoneManager.I.running());
		Throwable late = null;
		try {
			rx.receive(new CelularPayload(Protocol.hello(1, 1, Protocol.CLIENT_FEATURES, "tarde")), () -> a);   // host nulo apos o parar
		} catch (Throwable t) {
			late = t;
		}
		check("quadro tardio (apos parar) nao derruba o servidor com excecao", late == null && !PhoneManager.I.isModded(new FabricHost.FPlayer(a)));
		FabricLoader.VOICECHAT = false;
	}
}
