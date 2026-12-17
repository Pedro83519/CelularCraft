package de.maxhenkel.voicechat.api.events;
public interface Event { default boolean isCancellable() { return false; } default void cancel() {} }
