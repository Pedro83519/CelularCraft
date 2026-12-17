package net.minecraft.network;
/** STUB de teste: buffer simples sobre byte[] (so os metodos usados pelo mod). */
public class FriendlyByteBuf {
	private byte[] b = new byte[0]; private int r;
	public FriendlyByteBuf() {}
	public FriendlyByteBuf(byte[] data) { b = data.clone(); }
	public FriendlyByteBuf writeBytes(byte[] d) { byte[] n = java.util.Arrays.copyOf(b, b.length + d.length); System.arraycopy(d, 0, n, b.length, d.length); b = n; return this; }
	public int readableBytes() { return b.length - r; }
	public FriendlyByteBuf readBytes(byte[] d) { System.arraycopy(b, r, d, 0, d.length); r += d.length; return this; }
	public FriendlyByteBuf skipBytes(int n) { r += n; return this; }
	public byte[] bytes() { return b.clone(); }
}
