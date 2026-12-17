package com.celularcraft;

/**
 * Log minimo e independente de plataforma (o modulo comum nao conhece SLF4J nem java.util.logging do Bukkit).
 * Cada plataforma instala um {@link Sink} no inicio; sem sink, escreve em System.err. Formato "{}" como no SLF4J.
 */
public final class Log {
	private Log() {}

	public interface Sink {
		void log(String level, String message, Throwable t);
	}

	private static volatile Sink sink = (lv, m, t) -> {
		System.err.println("[CelularCraft/" + lv + "] " + m);
		if (t != null) t.printStackTrace();
	};

	public static void setSink(Sink s) {
		sink = s == null ? sink : s;
	}

	public static void info(String fmt, Object... a) {
		emit("INFO", fmt, a);
	}

	public static void warn(String fmt, Object... a) {
		emit("WARN", fmt, a);
	}

	public static void error(String fmt, Object... a) {
		emit("ERROR", fmt, a);
	}

	private static void emit(String level, String fmt, Object[] a) {
		Throwable t = null;
		int n = a == null ? 0 : a.length;
		int placeholders = 0;
		for (int i = fmt.indexOf("{}"); i >= 0; i = fmt.indexOf("{}", i + 2)) placeholders++;
		if (n > placeholders && a[n - 1] instanceof Throwable th) t = th;
		StringBuilder sb = new StringBuilder();
		int from = 0, k = 0;
		for (int i = fmt.indexOf("{}"); i >= 0 && k < n; i = fmt.indexOf("{}", from)) {
			sb.append(fmt, from, i).append(a[k++]);
			from = i + 2;
		}
		sb.append(fmt.substring(from));
		sink.log(level, sb.toString(), t);
	}
}
