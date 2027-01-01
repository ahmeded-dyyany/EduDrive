# EduDrive Manager

Pour la remise du backend, suivre le [guide de livraison P1](docs/p1/Livraison-P1.md). Il décrit le profil `livraison`, la configuration PostgreSQL, le premier administrateur et les contrats pour P2 et P4.

Le profil par défaut permet de lancer le prototype Android avec deux leçons.
Le profil local `p1` permet de tester l’API avec inscription, authentification,
forfaits, réservation, report, planning par rôle et évaluation. Voir le [guide P1](docs/p1/Guide-P1.md) et
le [contrat d’intégration](docs/p1/Contrat-P1.md).

## 1. Démarrer l’API

Avec Java 21, ouvrir PowerShell dans le dossier `EduDrive`.

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

Ouvrir [la liste des leçons](http://localhost:8080/lecons) ou exécuter
[edudrive.http](backend/edudrive.http) dans IntelliJ. Le premier résultat attendu
est une leçon de circuit de 30 minutes à 09:30.

La base H2 en mémoire recharge [les deux exemples](backend/src/main/resources/data.sql)
à chaque démarrage. Pour essayer les comptes et la réservation, lancer le profil
`p1` depuis `backend` avec `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=p1"`.
Dans ce profil, le planning exige un jeton Bearer. Les données H2 disparaissent à l’arrêt.
Le profil `postgres` reprend les routes P1 avec persistance, migrations Flyway et démonstration Docker Compose. Voir le [guide P3](docs/p3/Guide-P3.md) et les [tests PostgreSQL](docs/p3/Tests-P3.md).

## 2. Lancer l’application Android

Démarrer un émulateur Android dans Android Studio. Ouvrir un deuxième terminal
PowerShell dans `EduDrive`. Si la commande `flutter` est introuvable, ajouter le SDK
local au PATH pour ce terminal uniquement.

```powershell
$env:Path = "$HOME\Downloads\flutter_windows_3.50.1-stable\flutter\bin;$env:Path"
```

Lancer ensuite l’application.

```powershell
cd mobile
flutter pub get
flutter run
```

En mode debug, l’émulateur joint le PC via `http://10.0.2.2:8080`.
Pour changer l’adresse, utiliser `flutter run --dart-define=API_URL=http://ADRESSE_DU_PC:8080`.

## Suivre une requête

- Dans [le module Java](backend/src/main/java/ma/ensmr/edudrive/lecon), le contrôleur appelle le service. Le repository lit les entités triées et le mapper les convertit en DTO pour la réponse JSON.
- Dans [le module Flutter](mobile/lib/lecons), `data` lit le JSON, `domain` définit une leçon et `presentation` affiche la liste.

## Tests

Dans `backend`, lancer `.\mvnw.cmd test`. Dans `mobile`, lancer `flutter analyze` puis `flutter test`.
