package net.fabricmc.fabric.api.event;
/** STUB de teste: guarda os ouvintes registrados para os testes dispararem. */
public final class Event<T> {
	public final java.util.List<T> listeners = new java.util.ArrayList<>();
	public void register(T listener) { listeners.add(listener); }
}
