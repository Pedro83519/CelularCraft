package net.fabricmc.loader.api; import java.nio.file.*; import java.util.Optional;
/** STUB de teste. */
public class FabricLoader { public static Path CONFIG; public static boolean VOICECHAT; static FabricLoader I=new FabricLoader(); public static FabricLoader getInstance(){return I;} public Path getConfigDir(){return CONFIG;}
 public boolean isModLoaded(String id){ return id.equals("voicechat") && VOICECHAT; }
 public Optional<ModContainer> getModContainer(String id){ return Optional.of(new ModContainer()); } }
