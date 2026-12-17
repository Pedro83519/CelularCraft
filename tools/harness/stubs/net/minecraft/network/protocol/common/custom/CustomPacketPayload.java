package net.minecraft.network.protocol.common.custom;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
/** STUB de teste: mesma forma de CustomPacketPayload.codec(writer, reader) do Minecraft 1.21.x. */
public interface CustomPacketPayload {
	Type<? extends CustomPacketPayload> type();
	record Type<T extends CustomPacketPayload>(net.minecraft.resources.Identifier id) {}
	interface FooterEncoder<T> { void encode(T value, FriendlyByteBuf buf); }
	static <B extends FriendlyByteBuf, T extends CustomPacketPayload> StreamCodec<B, T> codec(FooterEncoder<T> writer, StreamCodec.Decoder<B, T> reader) {
		return new StreamCodec<B, T>() {
			public T decode(B buf) { return reader.decode(buf); }
			public void encode(B buf, T v) { writer.encode(v, buf); }
		};
	}
}
