package dev.matchpoint;

import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The threads that work out how bright it is. The game lets light wait in the same line as making new land, so the
 * shadows on a new map came seconds after the map.
 */
public final class LightThreads {
	private static final AtomicInteger COUNT = new AtomicInteger();
	/** One that hands the work out, and one that does it. */
	public static final Executor OWN = threads();

	private static Executor threads() {
		ThreadPoolExecutor pool = new ThreadPoolExecutor(2, 2, 20, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), work -> {
			Thread thread = new Thread(work, "Matchpoint light " + COUNT.incrementAndGet());
			thread.setDaemon(true);
			return thread;
		});
		pool.allowCoreThreadTimeOut(true);
		return pool;
	}

	private LightThreads() {
	}
}
