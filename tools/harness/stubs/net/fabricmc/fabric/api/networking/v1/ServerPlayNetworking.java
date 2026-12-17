package net.fabricmc.fabric.api.networking.v1; import net.minecraft.server.level.ServerPlayer; import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
/** STUB de teste: entrega os bytes do CelularPayload ao "cliente" do jogador (ou os registra em leaked). */
public class ServerPlayNetworking { public static void send(ServerPlayer p, CustomPacketPayload pl){ p.deliver(((com.celularcraft.CelularPayload) pl).data()); } }
