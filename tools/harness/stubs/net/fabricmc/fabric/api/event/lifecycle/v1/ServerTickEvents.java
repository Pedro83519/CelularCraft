package net.fabricmc.fabric.api.event.lifecycle.v1;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.server.MinecraftServer;
/** STUB de teste (forma de ServerTickEvents.EndTick). */
public final class ServerTickEvents {
	public interface EndTick { void onEndTick(MinecraftServer server); }
	public static final Event<EndTick> END_SERVER_TICK = new Event<>();
}
