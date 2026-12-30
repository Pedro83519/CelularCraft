package net.minecraft.client; import net.minecraft.client.multiplayer.*; import net.minecraft.client.player.LocalPlayer;
public class Minecraft { public static Minecraft I=new Minecraft(); public static Minecraft getInstance(){return I;} 
 public LocalPlayer player; public Object screen; public ClientPacketListener conn; public ServerData server;
 public Object lastScreen; public void setScreen(Object s){lastScreen=s;} public ClientPacketListener getConnection(){return conn;} public ServerData getCurrentServer(){return server;} }
