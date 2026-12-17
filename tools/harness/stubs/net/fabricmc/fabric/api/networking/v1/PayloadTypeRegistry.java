package net.fabricmc.fabric.api.networking.v1;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
/** STUB de teste (forma de PayloadTypeRegistry.playC2S()/playS2C().register(type, codec)). */
public final class PayloadTypeRegistry<B extends net.minecraft.network.FriendlyByteBuf> {
	public static final java.util.List<String> REGISTERED = new java.util.ArrayList<>();
	private final String dir;
	private PayloadTypeRegistry(String dir) { this.dir = dir; }
	public static PayloadTypeRegistry<RegistryFriendlyByteBuf> playC2S() { return new PayloadTypeRegistry<>("c2s"); }
	public static PayloadTypeRegistry<RegistryFriendlyByteBuf> playS2C() { return new PayloadTypeRegistry<>("s2c"); }
	public <T extends CustomPacketPayload> void register(CustomPacketPayload.Type<T> type, StreamCodec<? super B, T> codec) { REGISTERED.add(dir + ":" + type.id()); }
}
