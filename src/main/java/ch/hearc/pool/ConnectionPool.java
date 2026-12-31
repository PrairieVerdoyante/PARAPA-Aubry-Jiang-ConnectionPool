package ch.hearc.pool;

import java.util.*;
import java.util.concurrent.Semaphore;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Pool concurrent à implémenter.
 *
 *
 */
public final class ConnectionPool {

    // Permis représentant les créneaux disponibles pour acquérir ou créer une connexion
    private final Semaphore permits;

    // Capacité cible actuelle (modifiable par resize ; peut être temporairement dépassée à la baisse)
    private int targetCapacity;

    // Nombre de créations réservées en cours hors verrou (pas encore ajoutées à connections)
    private int pendingCreations;

    // Nombre de créneaux excédentaires à absorber suite à une réduction de capacité
    private int pendingRemovals;

    // Indique si le pool est définitivement arrêté
    private boolean shutdown;

    // Verrou protégeant l'accès exclusif à l'état interne du pool
    private final Lock lock = new ReentrantLock();

    // Condition signalée lors de tout changement d'état (release, invalidate, resize, shutdown)
    // Réveille les processus qui attendent qu'une place se libère ou bien qu'un shutdown a lieu
    private final Condition poolStateChanged = lock.newCondition();

    // Connexions ouvertes appartenant au pool, comparées par identité (==)
    // Valeur : true = libre, false = empruntée
    private final Map<Connection, Boolean> connections = new IdentityHashMap<>();

    /**
     * Pool de connexions
     *
     * @param initialCapacity capacité initiale qui peut changer dynamiquement
     */
    public ConnectionPool(int initialCapacity) {
        if (initialCapacity < 0) {
            throw new IllegalArgumentException("Capacité négative : " + initialCapacity);
        }
        this.targetCapacity = initialCapacity;
        this.permits = new Semaphore(initialCapacity);
    }

    /**
     * Acquiert une connexion dans un délai donné
     *
     * @param timeoutMillis délai dans lequel l'acquisition doit se faire
     * @return une connexion exclusivement empruntée, ou null si le délai expire ou si le pool est arrêté
     * @throws IllegalArgumentException si le délai est négatif
     * @throws InterruptedException     si une interruption survient pendant l'attente
     */
    public Connection acquire(long timeoutMillis)
    // Un thread ne dort sur poolStateChanged que lorsqu'aucune connexion n'est libre
    // ET qu'aucune nouvelle création n'est autorisée (capacité atteinte ou réduction
    // en cours).
            throws InterruptedException {
        // TODO : exclusivité, timeout global, interruptions et shutdown.
        throw new IllegalArgumentException("Délai négatif.");
    }

    /**
     * Vérifie qu'une connexion appartient au pool et qu'elle est actuellement empruntée.
     */
    private void validateConnection(Connection connection) {
        // IdentityHashMap accepte la clé null, ce qui couvre aussi le cas connection == null
        if (!connections.containsKey(connection)) {
            throw new IllegalArgumentException("Connexion nulle ou étrangère.");
        }

        // true = libre : la connexion a déjà été restituée ou n'est pas empruntée
        if (Boolean.TRUE.equals(connections.get(connection))) {
            throw new IllegalStateException("Connexion déjà restituée ou retirée.");
        }
    }

    /**
     * Rend une connexion empruntée disponible, ou la ferme si le pool est arrêté
     * ou en cours de réduction de capacité.
     *
     * @param connection Connexion à restituer
     * @throws IllegalArgumentException si la connexion est nulle ou étrangère
     * @throws IllegalStateException    si la connexion est déjà restituée ou retirée
     */
    public void release(Connection connection) {
        boolean mustClose = false;

        lock.lock();
        try {
            validateConnection(connection);

            if (shutdown || pendingRemovals > 0) {
                // Retrait définitif : arrêt du pool ou réduction de capacité en cours
                connections.remove(connection);
                if (pendingRemovals > 0) {
                    // On absorbe le créneau excédentaire sans relâcher de permis
                    pendingRemovals--;
                }
                mustClose = true;
            } else {
                // Restitution normale : la connexion redevient libre et un permis est libéré
                connections.put(connection, Boolean.TRUE);
                permits.release();
            }

            // Réveille les threads en attente dans acquire() pour qu'ils réévaluent l'état
            poolStateChanged.signalAll();
        } finally {
            lock.unlock();
        }

        // Fermeture hors verrou pour ne pas bloquer les autres opérations du pool
        if (mustClose && !connection.isClosed()) {
            connection.close();
        }
    }

    /**
     * Retire et ferme définitivement une connexion empruntée défectueuse.
     * Une connexion invalidée ne doit jamais être redistribuée.
     *
     * @param connection Connexion à invalider
     * @throws IllegalArgumentException si la connexion est nulle ou étrangère
     * @throws IllegalStateException    si la connexion est déjà restituée ou retirée
     */
    public void invalidate(Connection connection) {
        lock.lock();
        try {
            validateConnection(connection);

            // Retrait définitif : elle ne pourra jamais être redistribuée
            connections.remove(connection);

            // Une place libérée est soit supprimée, soit recyclée
            if (pendingRemovals > 0) {
                // On absorbe une réduction de capacité en attente sans relâcher de permis
                pendingRemovals--;
            } else if (!shutdown) {
                // Libère la place pour permettre la création d'une nouvelle connexion
                permits.release();
            }

            // Réveille les threads en attente dans acquire() pour réévaluer l'état
            poolStateChanged.signalAll();
        } finally {
            lock.unlock();
        }

        // Fermeture définitive hors verrou pour ne pas bloquer le pool
        if (!connection.isClosed()) {
            connection.close();
        }
    }

    /**
     * Modifie la capacité cible du pool.
     * Une augmentation permet de nouvelles acquisitions (en compensant d'abord
     * d'éventuelles réductions en attente).
     * Une réduction ferme d'abord les connexions libres excédentaires hors verrou,
     * puis laisse les connexions empruntées se fermer progressivement à leur retour.
     *
     * @param newCapacity Nouvelle capacité du serveur. Valeur négative interdite, 0 autorisé.
     * @throws IllegalArgumentException si newCapacity est négative
     */
    public void resize(int newCapacity) {
        if (newCapacity < 0) {
            throw new IllegalArgumentException("La capacité doit être au moins 0.");
        }

        List<Connection> toClose = new ArrayList<>();

        lock.lock();
        try {
            if (shutdown) {
                return;
            }
            int oldCapacity = targetCapacity;
            targetCapacity = newCapacity;

            // Éviter de créer de nouvelles connexions alors qu'il y en a déjà trop d'actives
            if (newCapacity > oldCapacity) {
                int delta = newCapacity - oldCapacity;

                // On annule d'abord d'éventuelles réductions encore en attente
                int compensated = Math.min(delta, pendingRemovals);
                pendingRemovals -= compensated;

                // Après avoir remboursé la dette de pendingRemovals, ai-je encore des places à libérer ?
                int remainingToRelease = delta - compensated;
                if (remainingToRelease > 0) {
                    permits.release(remainingToRelease);
                }

                poolStateChanged.signalAll();
            } else if (newCapacity < oldCapacity) {
                int reduction = oldCapacity - newCapacity; // nombre total de places qu'on veut supprimer

                int excessOpen = (connections.size() + pendingCreations) - newCapacity;
                if (excessOpen > 0) {
                    Iterator<Map.Entry<Connection, Boolean>> it = connections.entrySet().iterator();
                    while (it.hasNext() && toClose.size() < excessOpen) {
                        Map.Entry<Connection, Boolean> entry = it.next();
                        if (Boolean.TRUE.equals(entry.getValue())) {
                            toClose.add(entry.getKey());
                            it.remove();
                        }
                    }
                }

                // Le nombre de permis qu'on peut supprimer tout de suite :
                // on ne peut pas en prendre plus que ce qui est disponible, ni plus que la réduction demandée
                int absorbed = Math.min(reduction, permits.availablePermits());
                if (absorbed > 0) {
                    permits.tryAcquire(absorbed); // "Suppression" de places
                }

                // Ce qu'on n'a pas pu supprimer tout de suite, parce que des clients détiennent encore
                pendingRemovals += (reduction - absorbed);

                poolStateChanged.signalAll();
            }
        } finally {
            lock.unlock();
        }
        for (Connection conn : toClose) {
            if (!conn.isClosed()) {
                conn.close();
            }
        }
    }

    /**
     * Réveille rapidement les clients en attente
     * Interdit toute nouvelle attribution ou redémarrage par resize()
     * Ferme les connexions disponibles
     * Les connexions empruntées sont fermées pendant leur restitution
     */
    public void shutdown() {
        // TODO : arrêt définitif et réveil des threads en attente.
        throw new UnsupportedOperationException("À implémenter");
    }

    /**
     * Indique l'état d'arrêt du pool
     *
     * @return un booléen indiquant l'état d'arrêt
     */
    public boolean isShutdown() {
        // TODO : retourner l'état d'arrêt.
        throw new UnsupportedOperationException("À implémenter");
    }
}
