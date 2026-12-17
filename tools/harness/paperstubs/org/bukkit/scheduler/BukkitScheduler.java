package org.bukkit.scheduler; public interface BukkitScheduler { void runTaskTimer(org.bukkit.plugin.Plugin p, Runnable r, long d, long per); void cancelTasks(org.bukkit.plugin.Plugin p); }
