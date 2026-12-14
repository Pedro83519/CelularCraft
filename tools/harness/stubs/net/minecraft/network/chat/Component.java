package net.minecraft.network.chat;
public class Component { final String text; final ComponentContents contents; Component(String t, ComponentContents c){text=t;contents=c;}
 public static Component literal(String s){return new Component(s,null);} 
 public static Component translatable(String key, Object... a){return new Component(key, new net.minecraft.network.chat.contents.TranslatableContents(key,a));}
 public String getString(){return text;} public ComponentContents getContents(){return contents;} }
