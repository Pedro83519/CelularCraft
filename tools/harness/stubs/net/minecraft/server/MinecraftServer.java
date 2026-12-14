package net.minecraft.server; import java.nio.file.Path; import net.minecraft.server.players.PlayerList;
public class MinecraftServer { public final PlayerList list=new PlayerList(); final Path root; public MinecraftServer(Path r){root=r;}
 public Path getWorldPath(net.minecraft.world.level.storage.LevelResource r){return root;} public PlayerList getPlayerList(){return list;} }
