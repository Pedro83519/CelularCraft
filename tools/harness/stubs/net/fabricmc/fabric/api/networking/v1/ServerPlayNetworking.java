package net.fabricmc.fabric.api.networking.v1;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
/** STUB de teste: entrega os bytes do CelularPayload ao "cliente" do jogador (ou os registra em leaked). */
public class ServerPlayNetworking {
	public interface Context { ServerPlayer player(); }
	public interface PlayPayloadHandler<T extends CustomPacketPayload> { void receive(T payload, Context context); }
	public static final java.util.Map<Object, Object> RECEIVERS = new java.util.HashMap<>();
	public static <T extends CustomPacketPayload> boolean registerGlobalReceiver(CustomPacketPayload.Type<T> type, PlayPayloadHandler<T> handler) { RECEIVERS.put(type, handler); return true; }
	public static void send(ServerPlayer p, CustomPacketPayload pl) { p.deliver(((com.celularcraft.CelularPayload) pl).data()); }
}
