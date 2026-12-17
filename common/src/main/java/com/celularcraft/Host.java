package com.celularcraft;

import com.celularcraft.cosmetics.Catalog;
import com.celularcraft.cosmetics.Shapes;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

/**
 * Tudo que o nucleo do servidor (PhoneManager) precisa da plataforma. Duas implementacoes:
 * FabricHost (servidor Fabric com o mod) e PaperHost (plugin Paper/Purpur). O nucleo nunca importa classes do Minecraft,
 * Fabric ou Bukkit.
 */
public interface Host {
	/** Um jogador online, visto pelo nucleo. Todos os metodos sao chamados na thread principal do servidor. */
	interface Player {
		UUID uuid();

		/** Nome fornecido pelo servidor (identidade autenticada pelo proprio Minecraft). */
		String name();

		int blockX();

		int blockY();

		int blockZ();

		double x();

		double y();

		double z();

		/** Rotacao do corpo em graus. */
		float bodyYaw();

		double height();

		boolean spectator();

		boolean invisible();

		boolean dead();

		/** Mensagem curta na barra de acao (unico canal que clientes SEM o mod tambem enxergam). */
		void actionBar(String text);

		/** Objeto "mundo" nativo, entregue a API do Simple Voice Chat (ServerLevel no Fabric, org.bukkit.World no Paper). */
		Object voiceLevel();
	}

	List<? extends Player> players();

	/** Jogador online com esse UUID, ou null. */
	Player player(UUID id);

	/** Pasta de dados do CelularCraft (data.json, photos/, audio/). */
	Path dataDir();

	/** Envia um quadro do protocolo (ja com no maximo {@link Protocol#MAX_WIRE} bytes) pelo canal celularcraft:main. */
	void send(Player p, byte[] frame);

	/** Gerador de particulas para o item; null se a plataforma nao conhece a particula. Cada chamada emite UMA particula. */
	Shapes.Sink emitter(Player owner, Catalog.Item item);

	/** Nome da implementacao, informado no WELCOME (ex.: "paper", "fabric"). */
	String implName();

	/** Versao do componente do servidor. */
	String implVersion();

	// Nota: o Host NAO informa se ha voz. A unica fonte de verdade e Voice.available() (integracao realmente inicializada:
	// plugin/mod do Simple Voice Chat presente E registro do CelularCraft E servidor de voz iniciado). Presenca do
	// plugin/mod isoladamente nao basta.
}
