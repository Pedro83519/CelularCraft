package net.minecraft.server.level; import java.util.*; import net.minecraft.network.chat.Component; import com.celularcraft.client.Ev;
/**
 * STUB de teste. "declaresMod" = o cliente deste jogador TEM o CelularCraft (registra o canal e faz o handshake);
 * sem ele, qualquer quadro que o servidor tente entregar vai para "leaked" (o jogo real o descartaria, mas o servidor
 * nunca deveria tentar enviar nada especifico do CelularCraft a esse jogador).
 */
public class ServerPlayer { final UUID id; final String name; public boolean declaresMod; public final List<Object> inbox=new ArrayList<>(); public final List<String> notices=new ArrayList<>();
 public final List<String> heldLooks=new ArrayList<>(); public final List<byte[]> leaked=new ArrayList<>(); public final com.celularcraft.ClientProtocol cp=new com.celularcraft.ClientProtocol();
 public ServerPlayer(UUID i,String n,boolean mod){id=i;name=n;declaresMod=mod;}
 public int maxFrame, frames;
 public void deliver(byte[] frame){
  frames++; maxFrame=Math.max(maxFrame, frame.length);
  if(!declaresMod){ leaked.add(frame); return; }
  cp.receive(frame, new com.celularcraft.ClientProtocol.Listener(){
   public void welcome(com.celularcraft.Protocol.Welcome w){inbox.add(new Ev.Welcome(w));}
   public void incompat(com.celularcraft.Protocol.Incompat i){inbox.add(new Ev.Incompat(i));}
   public void json(String j){inbox.add(new Ev.State(j));}
   public void sfx(int k,int v){inbox.add(new Ev.Sfx(k,v));}
   public void frame(byte[] p){inbox.add(new Ev.Frame(p));}
   public void photo(String i,byte[] p){inbox.add(new Ev.Photo(i,p));}
   public void held(String i,boolean on){inbox.add(new Ev.Held(i,on));}
   public void held(String i,boolean on,String look){heldLooks.add(look); held(i,on);}
  });
 }
 public UUID getUUID(){return id;} public Component getName(){return Component.literal(name);} public final ServerLevel lvl=new ServerLevel(); public boolean spectator, invisible; public double x,y,z; public float yBodyRot; public boolean dead; public ServerLevel level(){return lvl;} public boolean isSpectator(){return spectator;} public boolean isInvisible(){return invisible;} public double getX(){return x;} public double getY(){return y;} public double getZ(){return z;} public int getBlockX(){return (int)Math.floor(x);} public int getBlockY(){return (int)Math.floor(y);} public int getBlockZ(){return (int)Math.floor(z);} public boolean isDeadOrDying(){return dead;} public float getBbHeight(){return 1.8f;}
 public void displayClientMessage(Component c, boolean overlay){notices.add(c.getString());} }
