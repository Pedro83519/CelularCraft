package net.fabricmc.fabric.api.event.lifecycle.v1;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.server.MinecraftServer;
/** STUB de teste (formas de ServerLifecycleEvents.ServerStarted/ServerStopping). */
public final class ServerLifecycleEvents {
	public interface ServerStarted { void onServerStarted(MinecraftServer server); }
	public interface ServerStopping { void onServerStopping(MinecraftServer server); }
	public static final Event<ServerStarted> SERVER_STARTED = new Event<>();
	public static final Event<ServerStopping> SERVER_STOPPING = new Event<>();
}
