# Laboratoire HE-Arc — ConnectionPool (étudiants)

Java 17+, Maven, JUnit 5.

## Contrat
Le constructeur est `ConnectionPool(int initialCapacity)`.
Créer les connexions avec `new Connection()`. Cette classe est fournie.
Le cahier des charges sans fournisseur est la référence. La création simulée
et la fermeture ne comportent pas de scénario de panne injectée.

## Fichiers
- `Connection.java` : classe concrète simulée fournie, avec `isClosed()` pour les tests.
- `ConnectionPool.java` : classe à réaliser (TODO).
- `Demo.java` : exemple facultatif ; `main` simule l'auto-scaler.
- `ConnectionPoolPublicTest.java` : quelques tests publics, non exhaustifs.

## Exécution
- Eclipse : File > Import > Maven > Existing Maven Projects.
- Tests : `mvn test`.
- Démonstration : lancer `Demo` comme Java Application.

La démonstration et les tests échouent normalement tant que `ConnectionPool` n'est pas implémenté.
Les étudiants doivent également produire leurs propres tests et justifier
leurs choix de synchronisation.
