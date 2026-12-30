package dev.matchpoint.test;

import java.util.HashMap;
import java.util.Map;

/** Only for the try-out branch: where the time goes. */
final class Sampler {
	private static final Map<String, Integer> SEEN = new HashMap<>();
	private static int samples;

	static void start() {
		Thread t = new Thread(() -> {
			while (true) {
				try {
					Thread.sleep(20);
				} catch (InterruptedException e) {
					return;
				}
				samples++;
				for (var e : Thread.getAllStackTraces().entrySet()) {
					String name = e.getKey().getName();
					if (!name.equals("Render thread") && !name.equals("Server thread") && !name.equals("Test thread")) continue;
					StringBuilder path = new StringBuilder(name).append(": ");
					StackTraceElement[] s = e.getValue();
					int shown = 0;
					String last = "";
					for (int i = s.length - 1; i >= 0 && shown < 16; i--) {
						String c = s[i].getClassName();
						if (c.startsWith("java.") || c.startsWith("jdk.") || c.contains("fabricmc.loader") || c.contains("devlaunch")) continue;
						String at = c.substring(c.lastIndexOf('.') + 1) + "." + s[i].getMethodName();
						if (at.equals(last) || at.contains("lambda") || at.contains("mixinextras") || at.contains("Profiler")) continue;
						last = at;
						path.append(at).append(" > ");
						shown++;
						SEEN.merge(path.toString(), 1, Integer::sum);
					}
				}
				if (samples % 1500 == 0) {
					StringBuilder all = new StringBuilder("SAMPLES " + samples);
					SEEN.entrySet().stream().filter(x -> x.getValue() > samples / 40).sorted(Map.Entry.comparingByKey()).forEach(x -> all.append("\nSAMPLE ").append(x.getValue() * 100 / samples).append("% ").append(x.getKey().length() > 210 ? x.getKey().substring(0, x.getKey().indexOf(':') + 1) + " ... " + x.getKey().substring(x.getKey().length() - 170) : x.getKey()));
					dev.matchpoint.Matchpoint.LOGGER.info(all.toString());
				}
			}
		}, "sampler");
		t.setDaemon(true);
		t.start();
	}
}
