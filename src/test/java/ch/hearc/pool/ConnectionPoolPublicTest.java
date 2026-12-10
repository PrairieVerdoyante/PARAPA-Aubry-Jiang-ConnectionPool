package ch.hearc.pool;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Tests publics de démarrage, non exhaustifs. */
class ConnectionPoolPublicTest {
    @Test
    void empruntEtRestitution() throws InterruptedException {
        ConnectionPool pool = new ConnectionPool(1);
        try {
            Connection c = pool.acquire(1000);
            assertNotNull(c);
            assertNull(pool.acquire(50));
            pool.release(c);
            Connection again = pool.acquire(1000);
            assertSame(c, again);
            pool.release(again);
        } finally {
            pool.shutdown();
        }
    }

    @Test
    void parametresEtArret() throws InterruptedException {
        assertThrows(IllegalArgumentException.class,
            () -> new ConnectionPool(-1));
        ConnectionPool pool = new ConnectionPool(1);
        try {
            assertThrows(IllegalArgumentException.class, () -> pool.acquire(-1));
            assertThrows(IllegalArgumentException.class, () -> pool.resize(-1));
        } finally {
            pool.shutdown();
        }
        assertTrue(pool.isShutdown());
        assertNull(pool.acquire(0));
    }

    @Test
    void invalidationDefinitive() throws InterruptedException {
        ConnectionPool pool = new ConnectionPool(1);
        try {
            Connection c = pool.acquire(1000);
            assertNotNull(c);
            pool.invalidate(c);
            assertTrue(c.isClosed());
            Connection replacement = pool.acquire(1000);
            assertNotNull(replacement);
            assertNotSame(c, replacement);
            pool.release(replacement);
        } finally {
            pool.shutdown();
        }
    }
}
