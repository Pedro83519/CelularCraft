package net.fabricmc.fabric.api.networking.v1;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
/** STUB de teste (formas de ServerPlayConnectionEvents.Join/Disconnect). */
public final class ServerPlayConnectionEvents {
	public interface Join { void onPlayReady(ServerGamePacketListenerImpl handler, PacketSender sender, MinecraftServer server); }
	public interface Disconnect { void onPlayDisconnect(ServerGamePacketListenerImpl handler, MinecraftServer server); }
	public static final Event<Join> JOIN = new Event<>();
	public static final Event<Disconnect> DISCONNECT = new Event<>();
}
