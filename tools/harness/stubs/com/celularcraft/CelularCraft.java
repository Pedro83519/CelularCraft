package com.celularcraft;
public class CelularCraft { public static final String MOD_ID = "celularcraft"; public static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("celularcraft");
 public static net.minecraft.resources.Identifier id(String s){return net.minecraft.resources.Identifier.fromNamespaceAndPath("celularcraft",s);}
 public static String dmId(String a, String b) { return a.compareTo(b) < 0 ? "dm:" + a + ":" + b : "dm:" + b + ":" + a; } }
