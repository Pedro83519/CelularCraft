package net.minecraft.server.network;
import net.minecraft.server.level.ServerPlayer;
/** STUB de teste. */
public class ServerGamePacketListenerImpl {
	private final ServerPlayer player;
	public ServerGamePacketListenerImpl(ServerPlayer p) { this.player = p; }
	public ServerPlayer getPlayer() { return player; }
}
