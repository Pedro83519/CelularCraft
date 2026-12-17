package net.minecraft.network.codec; import java.util.function.Function;
/** STUB de teste. */
public interface StreamCodec<B,T> {
 interface Decoder<B,T> { T decode(B buf); }
 T decode(B buf);
 void encode(B buf, T value);
 static <B,C,T1> StreamCodec<B,C> composite(StreamCodec<? super B,T1> c1, Function<C,T1> g1, Function<T1,C> f){return null;}
 static <B,C,T1,T2> StreamCodec<B,C> composite(StreamCodec<? super B,T1> c1, Function<C,T1> g1, StreamCodec<? super B,T2> c2, Function<C,T2> g2, java.util.function.BiFunction<T1,T2,C> f){return null;} }
