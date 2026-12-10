package ch.hearc.pool;

/** Démonstration facultative : le main simule l'auto-scaler. */
public final class Demo {
    private Demo() {}

    public static void main(String[] args) throws InterruptedException {
        ConnectionPool pool = new ConnectionPool(2);

        // Cette démonstration fonctionne une fois ConnectionPool implémenté.
        Connection c1 = pool.acquire(1000);
        Connection c2 = pool.acquire(1000);
        System.out.println("Emprunts : " + c1 + ", " + c2);
        pool.resize(1); // le main simule une décision de l'auto-scaler
        pool.release(c1);
        pool.release(c2);
        pool.shutdown();
    }
}
