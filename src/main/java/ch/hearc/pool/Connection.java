package ch.hearc.pool;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** Connexion simulée fournie, sans accès à une base de données. */
public final class Connection implements AutoCloseable {
	
    private static final AtomicInteger IDS = new AtomicInteger();
    private final int id = IDS.incrementAndGet();
    private final AtomicBoolean closed = new AtomicBoolean();

    @Override public void close() { closed.set(true); }
    public boolean isClosed() { return closed.get(); }
   
    @Override public String toString() {
        return "Connexion-" + id + (isClosed() ? " (fermée)" : "");
    }
}
