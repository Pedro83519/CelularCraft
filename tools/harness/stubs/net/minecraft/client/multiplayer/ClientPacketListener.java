package net.minecraft.client.multiplayer; import java.util.*;
public class ClientPacketListener { public final List<String> commands=new ArrayList<>(); public List<String> online=new ArrayList<>();
 public void sendCommand(String c){commands.add(c);} public Sugg getSuggestionsProvider(){return new Sugg();} public class Sugg { public Collection<String> getOnlinePlayerNames(){return online;} } }
