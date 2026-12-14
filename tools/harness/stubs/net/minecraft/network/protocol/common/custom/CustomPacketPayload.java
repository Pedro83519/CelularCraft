package net.minecraft.network.protocol.common.custom;
public interface CustomPacketPayload { Type<? extends CustomPacketPayload> type(); record Type<T extends CustomPacketPayload>(net.minecraft.resources.Identifier id){} }
