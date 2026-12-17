package org.bukkit; public interface Registry<T> { T get(NamespacedKey k); Registry<Particle> PARTICLE_TYPE = k -> Particle.DUST; }
