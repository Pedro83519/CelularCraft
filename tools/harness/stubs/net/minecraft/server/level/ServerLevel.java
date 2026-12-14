package net.minecraft.server.level; import net.minecraft.core.particles.ParticleOptions; import java.util.*;
public class ServerLevel { public final List<double[]> sent=new ArrayList<>(); public final List<Object> kinds=new ArrayList<>();
 public <T extends ParticleOptions> int sendParticles(T o,double x,double y,double z,int c,double dx,double dy,double dz,double sp){sent.add(new double[]{x,y,z,c}); kinds.add(o); return c;} }
