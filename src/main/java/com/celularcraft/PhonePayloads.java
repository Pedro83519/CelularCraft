package com.celularcraft;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Dois pacotes simples (cliente->servidor e servidor->cliente) que carregam JSON. */
public final class PhonePayloads {
	private PhonePayloads() {}

	public record C2S(String json) implements CustomPacketPayload {
		public static final Type<C2S> TYPE = new Type<>(CelularCraft.id("c2s"));
		public static final StreamCodec<RegistryFriendlyByteBuf, C2S> CODEC =
			StreamCodec.composite(ByteBufCodecs.stringUtf8(30000), C2S::json, C2S::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public record S2C(String json) implements CustomPacketPayload {
		public static final Type<S2C> TYPE = new Type<>(CelularCraft.id("s2c"));
		public static final StreamCodec<RegistryFriendlyByteBuf, S2C> CODEC =
			StreamCodec.composite(ByteBufCodecs.stringUtf8(500000), S2C::json, S2C::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}
}
