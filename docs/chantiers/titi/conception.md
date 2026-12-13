# TITI — conception

Base validée par le propriétaire : `docs/superpowers/specs/2026-12-13-titi-design.md` (approche A). Ce document fixe
les décisions de réalisation.

## 1. Approches

| Critère | A. Appli neuve, guide sur mesure (retenue) | B. Copie allégée d'IPI.TIVI | C. Tout en Compose |
|---|---|---|---|
| Simplicité | moyenne (vue guide à écrire) | faible (architecture lourde héritée) | forte |
| Vitesse sur box | forte (dessin direct, recyclage) | faible | risquée (guide 400 chaînes jamais inactif sous Compose 1.13 dans IPI.TIVI) |
| Coût | élevé | moyen au départ, élevé ensuite | moyen |
| Sécurité | identique | identique | identique |
| Existant réutilisé | analyseurs d'IPI.TIVI si assez rapides | tout | analyseurs |

## 2. Décisions

- D-1 : Android natif Kotlin 2.x, AGP récent, JDK 21 ; minSdk 23, targetSdk le plus récent (H-5).
- D-2 : Modules Gradle `app`, `core:model`, `core:parse`, `core:data`, `core:player`, `core:cloud`, `feature:epg` ; dépendances par catalogue `gradle/libs.versions.toml`. Raison : limiter la recompilation et isoler la vue guide.
- D-3 : Lecture Media3 ExoPlayer (HLS, MPEG-TS, DASH) + extension FFmpeg audio si le décodeur matériel manque (AC3/EAC3), limitée aux ABI arm64-v8a et armeabi-v7a. Raison : standard, maîtrisé sur IPI.TIVI.
- D-4 : Base Room (SQLite) avec FTS4 pour la recherche ; import des listes en flux (Okio + analyseur à la main pour M3U, JsonReader pour Xtream, XmlPullParser pour XMLTV) par transactions de 2 000 lignes.
- D-5 : Guide TV et liste des chaînes = vues Android personnalisées (`Canvas`, recyclage, allocations au dessin mesurées et tenues au minimum), intégrées aux écrans Compose par `AndroidView`. Reste de l'interface en Compose for TV (`androidx.tv:tv-material`).
- D-6 : Injection de dépendances manuelle (un `AppGraph`), sans Hilt. Raison : démarrage plus rapide, moins de génération de code.
- D-7 : Réseau OkHttp (cache disque pour logos, `Coil` pour les images).
- D-8 : Enregistrement = copie du flux en tâche de premier plan (`ForegroundService`), planifié par `AlarmManager.setExactAndAllowWhileIdle` ; SMB via `smbj` (lot final).
- D-9 : Préférences par DataStore ; sauvegarde = export JSON (préférences + favoris + groupes + positions) chiffré par mot de passe optionnel.
- D-10 : **Compilation et tests sur GitHub Actions** (dépôt privé), jamais sur le Mac (chargeur 30 W) ; tests JVM (JUnit5 + Robolectric) à chaque push, tests instrumentés sur émulateur Android TV (API 34, KVM) à chaque release (D-28). **Corrige H-3** : consigne du propriétaire, plus de machine IA.
- D-11 : Signature par une clé TITI générée une fois, rangée dans le coffre CSM et en secrets GitHub (`TITI_KEYSTORE_B64`, `TITI_KEYSTORE_PASSWORD`) ; release GitHub `titi-<version>.apk` puis `POST /v1/app/release` (H-4).
- D-12 : Site `sync/` conforme au plan 1 (`docs/superpowers/plans/2026-12-13-titi-sync.md`) ; ce plan devient les stories du site.
- D-13 : Relevé du lecteur de référence : par adb si la box redevient joignable (H-1) ; sinon, les écrans sont conçus d'après l'inventaire (spec §4) et les captures que le propriétaire voudra bien envoyer. Le chantier ne bloque pas sur ce relevé.
- D-14 : Mesures de vitesse par Macrobenchmark (démarrage, ouverture du guide, défilement, zapping) sur émulateur dans la CI, sur une liste de test générée (5 000 chaînes, 7 jours de guide, servie par un faux fournisseur local) ; comparaison au lecteur de référence sur la box quand elle est joignable.
- D-15 : Nom affiché « TITI », paquet `com.titi.tv`, identité visuelle propre (maquettes Claude Design avant chaque écran).
- D-16 : Faux fournisseur IPTV de test (`tools/fake-provider`, Kotlin MockWebServer dans les tests) : M3U, Xtream (`player_api.php`, `xmltv.php`, replay `timeshift`), flux vidéo courts embarqués. Raison : tests reproductibles sans identifiants réels.
- D-17 : **Identifiants sur la télé.** Les secrets des sources (adresse, utilisateur, mot de passe, MAC, lien du guide) sont stockés chiffrés AES-256-GCM avec une clé du Keystore Android (non exportable), jamais en clair dans Room. Xtream et Stalker : Room ne garde que les identifiants de flux, l'adresse de lecture est construite en mémoire au moment de jouer. M3U : dans chaque adresse de chaîne, l'utilisateur et le mot de passe de la liste (s'ils y figurent) sont remplacés par des marqueurs `{u}` / `{p}` avant stockage ; un jeton propre au fournisseur reste tel quel (risque accepté : base privée de l'appli). `android:allowBackup="false"`. Les journaux masquent toute adresse (`http(s)://***`).
- D-18 : **Sauvegarde exportée** : par défaut sans les sources (elles reviennent du site) ; les inclure exige un mot de passe (obligatoire dans ce cas), chiffrement AES-GCM avec clé dérivée PBKDF2-SHA256 (210 000 itérations). Remplace D-9 sur ce point.
- D-19 : **Site** : déjà tranché dans le plan 1 — listes chiffrées en D1 avec la clé `SEAL_KEY` (secret du Worker, pas dérivée du code), AAD `list:<appareil>:<liste>` ; le code télé ne sert qu'à ouvrir une session ; code perdu ou expiré → la télé en affiche un nouveau, les listes restent.
- D-20 : **Preuve de vitesse** : les mesures sur émulateur (D-14) ne sont qu'un filet contre les régressions (seuils avec marge, 2 essais). La comparaison au lecteur de référence ne vaut que sur la box ; si elle reste injoignable jusqu'à la fin, le critère 5 du brief est déclaré **non prouvé** dans le compte rendu, pas réputé atteint.
- D-21 : **Enregistrements et rappels sur Android récent** : `USE_EXACT_ALARM` (API 33+, accordée d'office) et `SCHEDULE_EXACT_ALARM` (API 31-32, écran d'autorisation proposé au premier enregistrement programmé) ; l'alarme exacte lance le service de premier plan (démarrage autorisé depuis une alarme exacte), type `specialUse` (pas de limite de 6 h de `dataSync` sous Android 15), `WAKE_LOCK` pendant l'enregistrement ; reprogrammation au démarrage (`BOOT_COMPLETED`) et au changement d'heure. Test instrumenté dédié.
- D-22 : **Versions Android testées** : tests JVM Robolectric sur la plus ancienne version qu'il simule (Robolectric 4.18 ne simule plus l'API 23) et sur l'API 35 à chaque push ; émulateur Android TV API 34 à chaque release, API 28 avant la 1.0.
- D-23 : **Focus à la télécommande** entre Compose et les vues sur mesure : story et test instrumenté dédiés (entrée / sortie du guide, retour, panneaux).
- D-24 : **Replay** : Xtream (`timeshift`), attributs M3U `catchup` (`default`, `append`, `shift`, `flussonic`, `xc`) et `catchup-days`, Stalker (`tv_archive`) ; sans replay annoncé, les fonctions de replay sont masquées pour la chaîne.
- D-25 : **Mise à jour de l'appli** : `REQUEST_INSTALL_PACKAGES`, téléchargement vérifié par SHA-256 (`/v1/app/latest`), installation par `PackageInstaller` (écran système de confirmation), même clé de signature (D-11).
- D-26 : **Multi-vue** : nombre de vignettes limité par le nombre de décodeurs matériels disponibles (sondé au lancement, 2 par défaut, 4 au plus) et par les connexions max de la liste ; le son suit la vignette sélectionnée.
- D-27 : **Stalker reste dans le périmètre**, en dernier lot ; le faux fournisseur (D-16) simule aussi un portail Stalker.
- D-28 : **Quota GitHub Actions** (offre gratuite : 2 000 min/mois pour les dépôts privés) : JVM + lint ≈ 6 min par push (annulation des exécutions dépassées, cache Gradle), émulateur ≈ 25 min seulement par release ; budget visé < 1 500 min/mois. Au-delà, rendre le dépôt public n'est pas une option (privé) : on réduit les passages émulateur.
- D-29 : **Recherche** : FTS4 avec `tokenize=unicode61 "remove_diacritics=2"` dès le schéma.
- D-30 : **Ordre des lots** = spec §9 ; v1 utilisable au quotidien = fin du lot 5 (direct, guide, groupes, favoris, replay).
- D-31 : **Code simple et bien expliqué** (consigne du propriétaire, 2026-12-13) : en-tête de fichier qui dit à quoi il sert, commentaire en français sur chaque fonction exportée et sur chaque règle non évidente, fonctions courtes, noms parlants, aucune astuce ni abstraction inutile. Contrôlé à chaque story et à la vérification finale.

## 3. Composants, données, intégrations

- `sync/` : Worker titi-sync, D1 titi_sync (tables devices, codes, lists, hits, app_release).
- `core:model` : Playlist, Channel, Group, Program, VodItem, Series, Episode, Recording, Reminder.
- `core:parse` : M3uParser, XtreamClient, StalkerClient, XmltvParser, NameCleaner.
- `core:data` : TitiDatabase (Room), PlaylistRepository, EpgRepository, ChannelRepository, VodRepository, SettingsStore.
- `core:player` : PlayerController (ExoPlayer, replay, pistes, formats), MultiViewController, RecordingService.
- `core:cloud` : SyncClient (devices, code, lists, app/latest).
- `feature:epg` : EpgGridView, ChannelListView, EpgLayoutEngine.
- `app` : écrans (Démarrage/code, Lecteur + panneaux, Guide, Groupes, VOD, Recherche, Enregistrements, Rappels, Réglages), AppGraph, BootReceiver, UpdateChecker.

## 4. Risques et parades

| Risque | Parade |
|---|---|
| Minutes GitHub Actions limitées (dépôt privé) | tests JVM rapides à chaque push, émulateur seulement sur main/release, cache Gradle |
| Box injoignable : pas de comparaison réelle avec le lecteur de référence | mesures sur émulateur en CI (D-14), comparaison sur box dès qu'elle est joignable |
| Fluidité du guide | vue sur mesure (D-5), Macrobenchmark avec seuil (images perdues < 5 %) |
| Codecs absents sur certaines box | décodeur logiciel FFmpeg en secours (D-3), réglage matériel/logiciel |
| Ressembler trop au lecteur de référence | identité propre, aucun texte ni visuel repris (spec §2) |
| Parité incomplète faute de relevé | inventaire §4 de la spec comme liste de contrôle ; une story par bloc |

## 5. Débat

Mistral · P0 — identifiants en clair dans Room et dans la sauvegarde.
Claude · Accepté : D-17 (Keystore, adresses construites en mémoire, marqueurs `{u}`/`{p}`), D-18 (sauvegarde sans sources par défaut, mot de passe obligatoire sinon).

Mistral · P0 — chiffrement côté Worker ambigu.
Claude · Déjà tranché dans le plan 1, qu'il n'avait pas reçu ; rappelé en D-19.

Mistral · P0 — critère de vitesse invérifiable sans la box.
Claude · Accepté : D-20, l'émulateur n'est qu'un filet ; critère 5 déclaré « non prouvé » si la box reste injoignable. Brief mis à jour.

Mistral · P0 — alarmes exactes et service de premier plan sous Android 12+.
Claude · Accepté : D-21.

Mistral · P1 — matrice d'API. Claude · Accepté : D-22.
Mistral · P1 — focus Compose / vues. Claude · Accepté : D-23.
Mistral · P1 — formats de replay. Claude · Accepté : D-24.
Mistral · P1 — installation de la mise à jour. Claude · Accepté : D-25.
Mistral · P1 — Stalker incohérent. Claude · Accepté : D-27.
Mistral · P1 — multi-vue et décodeurs. Claude · Accepté : D-26.
Mistral · P1 — ordre des lots. Claude · Accepté : D-30.
Mistral · P1 — quota Actions. Claude · Accepté : D-28 (offre gratuite vérifiée : `gh api /user` → free).
Mistral · P2 — FTS4 et accents. Claude · Accepté : D-29.
Mistral · P2 — « aucune allocation ». Claude · Accepté, D-5 reformulée.
Mistral · P2 — taille FFmpeg. Claude · Accepté en partie : limité à deux ABI (D-3) ; pas de split APK (installation par fichier unique).
Mistral · P2 — spec et plan non transmis. Claude · Ils sont joints au découpage (liste de contrôle de la parité = spec §4).
Mistral · P2 — instabilité des mesures. Claude · Accepté dans D-20 (marge, 2 essais).

Porte de conception : aucun P0 ouvert.
