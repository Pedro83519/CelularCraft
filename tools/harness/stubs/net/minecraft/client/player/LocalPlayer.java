package net.minecraft.client.player; import java.util.*; import net.minecraft.network.chat.Component;
public class LocalPlayer { final String name; public final List<String> notices=new ArrayList<>(); public LocalPlayer(String n){name=n;}
 public Component getName(){return Component.literal(name);} public void displayClientMessage(Component c, boolean o){notices.add(c.getString());} }
