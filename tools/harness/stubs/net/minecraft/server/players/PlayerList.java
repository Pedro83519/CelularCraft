package net.minecraft.server.players; import java.util.*; import net.minecraft.server.level.ServerPlayer;
public class PlayerList { public final List<ServerPlayer> players=new ArrayList<>(); public List<ServerPlayer> getPlayers(){return players;}
 public ServerPlayer getPlayer(UUID id){for(ServerPlayer p:players) if(p.getUUID().equals(id)) return p; return null;} }
