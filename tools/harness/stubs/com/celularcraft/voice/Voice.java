package com.celularcraft.voice; import java.util.*; import net.minecraft.server.level.ServerPlayer;
public final class Voice { public static boolean AVAILABLE=true; public static final Set<UUID> CONNECTED=new HashSet<>(); public static final List<String> LOG=new ArrayList<>();
 public static boolean available(){return AVAILABLE;} public static boolean connected(UUID id){return AVAILABLE && CONNECTED.contains(id);} 
 public static void forward(UUID from, ServerPlayer to, byte[] opus){LOG.add("fwd "+from+">"+to.getUUID());} public static void dropChannels(UUID p){LOG.add("drop "+p);}
 public static boolean play(ServerPlayer p, List<byte[]> f){LOG.add("play "+f.size()); return true;} public static void stop(UUID id){} }
