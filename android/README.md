# Melo pour Android

Version Android de Melo : Kotlin, Jetpack Compose et Media3. Android 8.0 (API 26) ou plus récent.

## Ce qui manque par rapport à l'iPhone

Comparaison avec Melo 0.8.0 sur iPhone. Cocher une ligne quand la fonction arrive sur Android.

### Accueil et découverte

- [x] Premier lancement guidé : choisir un thème, importer une playlist, lancer un titre
- [x] Page d'accueil : carte « Reprendre », raccourcis, écoutes récentes, titres et artistes les plus écoutés
- [x] Recommandations : « Pour toi », « Tes mix », « Artistes à découvrir », « Parce que tu écoutes… »
- [x] Mix aléatoire d'un artiste
- [x] Artistes suivis et leurs nouvelles sorties
- [x] « Ne plus recommander » un titre ou un artiste

### Recherche

- [x] Suggestions pendant la saisie et recherches récentes
- [x] Filtres : tout, titres, vidéos, artistes, albums, playlists
- [x] 12 genres et ambiances à parcourir
- [x] Pages artiste : titres populaires, albums, singles, vidéos, artistes similaires, biographie
- [x] Pages album et playlist : lire, ajouter à la file, enregistrer dans une playlist

### Radios en direct

- [x] Stations du monde entier (Radio Browser), par pays, genre ou nom
- [x] Stations favorites et genres proposés selon le thème
- [x] Lecteur adapté au direct

### Lecture

- [x] Reprise du titre, de la position et de la file à la réouverture
- [x] Réorganiser la file par glisser-déposer, la vider, l'enregistrer comme playlist, annuler un retrait
- [x] Radio à partir d'un titre
- [x] Paroles synchronisées (LRCLIB) en plein écran, texte simple, taille réglable, extrait à partager en image
- [x] Clips vidéo dans le grand lecteur
- [x] Minuterie de veille : durées prédéfinies ou libre, fin du titre
- [x] Vitesse de lecture de ×0,5 à ×2
- [x] Fondu entre les titres, de 0 à 12 s, avec ou sans superposition
- [x] Normalisation du volume
- [x] Gestes : glisser la pochette pour changer de titre, glisser vers le bas pour fermer
- [x] Partage du lien YouTube Music d'un titre
- [x] Like depuis l'écran verrouillé

### Son et visualiseur

- [x] Égaliseur 5 bandes et ses préréglages
- [x] Booster : renfort du kick et de la puissance
- [x] Visualiseur dessiné selon le thème et mode rave à l'horizontale

### Bibliothèque et playlists

- [x] Filtre dans les titres likés
- [x] Playlists intelligentes : les plus écoutés, jamais écoutés, likés ce mois-ci
- [x] Dossiers, épingles et tri des playlists
- [x] Image et description d'une playlist
- [x] Recherche et tri dans une playlist
- [x] Réorganiser une playlist par glisser-déposer (Android a « Monter » et « Descendre » dans le menu)
- [x] Sélection de plusieurs titres à la fois
- [x] Suppression des doublons
- [x] Export en texte, CSV ou liens YouTube
- [x] Lecture de fichiers audio personnels (MP3, M4A, FLAC)
- [x] Sauvegarde et restauration de la bibliothèque dans un fichier
- [x] Blind test à partir des playlists

### Mon serveur

- [ ] Connexion à Navidrome, à un serveur compatible Subsonic ou à Jellyfin
- [ ] Playlists, albums récents et recherche dans la collection
- [ ] Titres du serveur à liker et à mélanger dans les playlists

### Hors ligne

- [x] Icône sur les titres téléchargés dans les listes
- [x] Supprimer en une fois les téléchargements d'une playlist, ou tous les téléchargements
- [x] Téléchargement automatique des nouveaux titres d'une playlist
- [x] Paroles enregistrées avec les titres téléchargés

### Import de playlists

- [x] Remplacer à la main une correspondance
- [x] Ajouter à une playlist existante, sans doublon
- [x] Synchroniser avec la playlist d'origine
- [x] Correspondances mémorisées pour réimporter plus vite
- [x] Import qui continue en arrière-plan, avec une notification à la fin

### Récap d'écoute

- [x] Récap sur 7 jours, 30 jours, l'année ou depuis le début : top 5, temps d'écoute, heures, série de jours
- [x] Comparaison avec la période précédente
- [x] Rétrospective de l'année en pages animées, partageable en image
- [x] Envoi des écoutes à ListenBrainz

### Thèmes et réglages

- [x] Thème **Hardtekk**
- [x] Réglages de lecture et données (normalisation, fondu, clips, sauvegarde, restauration, recommandations masquées)
- [x] Autres thèmes que Hardtekk et choix du thème (8 thèmes et 10 thèmes signature)
- [x] Éditeur de thèmes
- [x] Partage d'un thème par fichier, lien ou QR code, et galerie de thèmes
- [x] Thème automatique selon l'heure
- [x] Les 9 icônes d'app, qui peuvent suivre le thème
- [x] Choix du mode clair ou sombre (Android suit le téléphone) et de la couleur d'accent
- [x] Fond du lecteur, forme des pochettes, densité des listes, mini-lecteur flottant ou ancré
- [x] Fonds animés et retours haptiques
- [x] Page de réglages complète (choix du thème, fonds, densité…), vidage du cache des images, page « À propos »

### Widgets et système

- [x] Widget « En cours de lecture », en plusieurs tailles
- [x] Widget « Écoutés récemment »
- [x] Équivalent des actions Siri et Raccourcis : lire les titres likés, lire une playlist, lancer une radio
- [x] Bouton lecture/pause dans les réglages rapides, équivalent de celui du centre de contrôle

### Propre à l'iPhone

Ces fonctions n'ont pas d'équivalent direct sur Android : AirPlay, Dynamic Island et Live Activity, Liquid Glass.

## Compiler

Il faut un JDK 21 ou plus récent et le SDK Android avec la plateforme 37.2. Gradle utilise Java 25 et le télécharge au besoin.

```bash
cd android
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME="$HOME/Library/Android/sdk"
./gradlew testDebugUnitTest assembleDebug
```

APK : `app/build/outputs/apk/debug/app-debug.apk`. Pour l'installer sur un téléphone branché :

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`MELO_LIVE=1` active aussi `LiveTest`, qui interroge YouTube, Spotify et Deezer.

## Organisation

- `data/` : recherche YouTube Music, flux audio (HLS), base de données Room et import de playlists
- `offline/` : téléchargements et lecture hors ligne
- `playback/` : service de lecture en arrière-plan, file d'attente, ordre aléatoire
- `ui/` : écrans, thèmes et réglages
- `widget/` : widgets « En cours de lecture » et « Écoutés récemment »

Les tests du parseur utilisent les réponses de `MeloTests/Fixtures`, partagées avec l'app iOS.

`app/schemas/` contient le schéma de la base : à garder dans Git pour les futures migrations.

## GitHub Actions

`.github/workflows/android.yml` lance les tests et lint, puis compile l'APK à chaque push qui touche `android/`. L'APK se télécharge dans l'onglet Actions, en bas de la page d'une exécution (`melo-android-debug`).

## Publier une version

1. Changer `appVersion` dans `app/build.gradle.kts` et pousser le commit.
2. Pousser le tag du même numéro : `git tag android-v0.2.0 && git push origin android-v0.2.0`.

`.github/workflows/android-release.yml` lance les tests, signe l'APK et le publie dans les releases GitHub. La release n'est pas marquée « latest », pour que celle de l'iPhone le reste. `scripts/release.sh` joint aussi cet APK à la release iPhone : publier Android en premier.

L'app cherche les nouvelles versions sur GitHub à son ouverture, deux fois par jour au plus, et depuis la bibliothèque. Elle ne regarde que les tags `android-v*`, vérifie l'empreinte et la signature de `Melo.apk`, puis demande à Android de l'installer. Les versions de développement ne cherchent pas toutes seules : leur signature est différente, une version publiée ne peut pas les remplacer.

La clé de signature n'est pas dans Git. Elle se trouve dans `~/.melo-android/` et dans les secrets GitHub `MELO_KEYSTORE_BASE64` et `MELO_KEYSTORE_PASSWORD`. **Si elle est perdue, les apps installées ne pourront plus être mises à jour.**

Pour signer en local, avant `./gradlew assembleRelease` :

```bash
export MELO_KEYSTORE="$HOME/.melo-android/melo-release.p12"
export MELO_KEYSTORE_PASSWORD="$(cat ~/.melo-android/password.txt)"
```
