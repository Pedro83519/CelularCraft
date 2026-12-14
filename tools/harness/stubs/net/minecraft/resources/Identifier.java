package net.minecraft.resources;
public class Identifier { public final String ns, path; Identifier(String n,String p){ns=n;path=p;}
 public static Identifier fromNamespaceAndPath(String n,String p){return new Identifier(n,p);} public String toString(){return ns+":"+path;} }
