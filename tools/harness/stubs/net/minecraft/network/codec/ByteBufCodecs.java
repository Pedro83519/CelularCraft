package net.minecraft.network.codec; import net.minecraft.network.FriendlyByteBuf;
public class ByteBufCodecs { public static StreamCodec<FriendlyByteBuf,String> stringUtf8(int n){return null;} public static StreamCodec<FriendlyByteBuf,byte[]> byteArray(int n){return null;}
 public static final StreamCodec<FriendlyByteBuf,Integer> VAR_INT = null; public static final StreamCodec<FriendlyByteBuf,Boolean> BOOL = null; }
