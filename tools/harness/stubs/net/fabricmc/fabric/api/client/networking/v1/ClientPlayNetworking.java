package net.fabricmc.fabric.api.client.networking.v1; import net.minecraft.network.protocol.common.custom.CustomPacketPayload; import java.util.*;
public class ClientPlayNetworking { public static boolean channel; public static final List<CustomPacketPayload> SENT=new ArrayList<>();
 public static boolean canSend(CustomPacketPayload.Type<?> t){return channel;} public static void send(CustomPacketPayload p){SENT.add(p);} }
