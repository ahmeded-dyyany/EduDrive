# EduDrive pour Android

Application commune, espaces élève et moniteur. Le suivi est dans [SUIVI.md](../docs/p2/SUIVI.md) et les explications dans [ORAL.md](../docs/p2/ORAL.md).

## Lancer la démo

Double-cliquer sur le raccourci « EduDrive » du Bureau, ou exécuter depuis `mobile` :

```powershell
powershell -ExecutionPolicy Bypass -File outils\demo.ps1
```

Le script lance le backend P1, l'émulateur et l'application. Il prend le port 8081 si 8080 est occupé.

## Choisir le mode

| Mode | Dans l'application | En ligne de commande |
|---|---|---|
| Vraie API | Réglages, « Fausses données » désactivé | `flutter run --dart-define=API_URL=http://10.0.2.2:8080` |
| Fausses données | Réglages, « Fausses données » activé | `flutter run --dart-define=MODE=fausses` |
| Prototype des deux leçons, backend sans profil | — | `flutter run --dart-define=MODE=prototype` |

Un choix fait dans les Réglages est gardé et passe avant la ligne de commande.

En fausses données, le code d'activation et de mot de passe oublié est `123456`. Avec le vrai backend de démo, il s'affiche dans la console du serveur.

## Vrai téléphone

**Par câble USB (conseillé).** Le backend reste privé sur le PC. Avec le backend sur le port 8081 :

```powershell
adb reverse tcp:8081 tcp:8081
```

Dans l'application, Réglages puis `http://127.0.0.1:8081`.

**Par Wi-Fi.** Le profil `p1` n'écoute que le PC. Il faut lancer le backend avec `$env:SERVER_ADDRESS = '0.0.0.0'` et autoriser Java dans le pare-feu, uniquement sur un réseau de confiance. Dans Réglages, saisir `http://ADRESSE_IP_DU_PC:PORT`.

## Tests

```powershell
flutter analyze
flutter test
flutter test test_api/contrat_test.dart --dart-define=API_URL=http://127.0.0.1:8080   # backend p1 ou postgres, base neuve
```

`test_api/gestion_test.dart` demande le profil `postgres`, le mot de passe de démo `DemoEdu!26` et `--dart-define=TOTP_SECRET=` avec la valeur de `EDUDRIVE_TOTP_SECRET`.

## Raccorder les écrans de P4

Remplir `entreesP4` dans `lib/main.dart`. Les écrans reçoivent le client déjà connecté : `lire`, `envoyer` (POST), `modifier` (PUT), `supprimer` (DELETE), `envoyerFichier`, `lireOctets`. Les erreurs sont des `EchecApi`, à afficher avec `messageErreur(e)`.
