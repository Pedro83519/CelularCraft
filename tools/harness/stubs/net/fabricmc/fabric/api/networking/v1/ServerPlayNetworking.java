package net.fabricmc.fabric.api.networking.v1; import net.minecraft.server.level.ServerPlayer; import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
public class ServerPlayNetworking { public static void send(ServerPlayer p, CustomPacketPayload pl){ p.inbox.add(pl);} 
 public static boolean canSend(ServerPlayer p, CustomPacketPayload.Type<?> t){ return p.declaresMod; } }
