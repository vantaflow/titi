# TITI — conception

Date : 2026-12-13 · Statut : à valider par le propriétaire

## 1. Intention

TITI est un lecteur IPTV pour Android TV / box Android, écrit de zéro. Il doit offrir **toutes les fonctions du lecteur de référence
Premium**, toutes incluses (aucun compte, aucun paiement, aucune limite), avec la **même ergonomie à la télécommande**.

Pourquoi : le propriétaire utilise le lecteur de référence sur sa box et le trouve **plus simple et plus rapide** que sa propre
appli IPI.TIVI. TITI doit reprendre cette simplicité et cette vitesse.

**Seule différence voulue avec le lecteur de référence** : la liste (et le guide TV) ne se saisit pas sur la télé mais **en ligne**,
sur titi.ipitivi.com. La télé affiche un code ; on saisit la liste sur le site ; la télé la reçoit toute seule.

Public : le propriétaire et ses proches. TITI n'est pas proposé aux clients IPI.TIVI.

## 2. Objectifs, non-objectifs, anti-objectifs

**Objectifs**
- Parité de fonctions avec le lecteur de référence (inventaire en §4), chaque fonction couverte par un test.
- Vitesse : zapping, ouverture du guide, défilement du guide et premier chargement d'une grosse liste au moins aussi
  rapides que le lecteur de référence sur la même box et la même liste (mesures en §8).
- Saisie en ligne sur un site dédié, titi.ipitivi.com (§5).

**Non-objectifs**
- Pas de compte, de Premium, de paiement, de pub, de télémétrie dans TITI.
- Pas d'accueil façon streaming, pas de fiches enrichies TMDB, pas de multi-plateforme (Android TV seulement).
- Pas d'assistant de saisie de liste sur la télé (remplacé par la saisie en ligne ; un fichier local reste possible, §4.1).

**Anti-objectifs** (échec même si « ça marche »)
- Reprendre le nom, le logo, les icônes, les textes ou le code du lecteur de référence. TITI a son nom, son logo et ses visuels ;
  l'ergonomie (guide en grille, panneaux, raccourcis) est reprise, pas l'apparence exacte ni le code.
- Être plus lent ou plus chargé que le lecteur de référence sur la box du propriétaire.
- Toucher à IPI.TIVI, à son site ou à ses clients.

## 3. Contraintes

- Box de référence : 192.168.0.41 (Android TV), pilotée par adb ; chaque version y est testée sur la vraie liste.
- Compilation et tests sur GitHub Actions ; ni machine IA, ni build lourd sur le Mac.
- Maquette Claude Design de chaque écran (états vides compris) **avant** d'écrire son interface, puis comparaison
  capture / maquette.
- Site : Worker Cloudflare neuf sur titi.ipitivi.com (§5), séparé d'IPI.TIVI ; déployé par wrangler.
- Aucun identifiant IPTV journalisé ni gardé en clair (règle déjà appliquée par ipitivi.com).

## 4. Inventaire des fonctions (source : textes de l'APK du lecteur de référence + observation de la box)

### 4.1 Sources
- Types : M3U (lien), Xtream Codes, portail Stalker (MAC), et en secours un fichier .m3u local.
- Plusieurs listes ; renommer, réordonner, activer / désactiver, supprimer ; « Toutes les listes ».
- Options par liste : préfixes / suffixes à retirer des noms, connexions simultanées max, type (TV, VOD seule),
  décalage horaire, proxy UDP, mise à jour (au démarrage, toutes les N heures, à la demande).
- **Saisie : sur titi.ipitivi.com** (§5). Les listes reçues du site arrivent avec leur nom et leur type.

### 4.2 Guide TV (EPG)
- Plusieurs sources XMLTV par liste, avec priorité ; source fournie par Xtream automatiquement.
- Décalage horaire du guide, nombre de jours conservés, mise à jour planifiée, effacer le guide.
- Attribuer manuellement un guide à une chaîne.
- Affichage : grille plein écran, mode superposition sur la vidéo, mode aperçu (vidéo en petit) ; programmes passés
  grisés, programme en cours mis en évidence (couleur ou seulement progression), indicateur de l'heure actuelle,
  titres sur deux lignes, icône replay, description du programme.

### 4.3 Chaînes et groupes
- Favoris (catégorie dédiée), groupes personnalisés (créer / supprimer / renommer, choisir les listes d'un groupe),
  copier / déplacer des chaînes entre groupes.
- Masquer / afficher chaînes et groupes, renommer une chaîne ou un groupe (et restaurer le nom), réordonner
  manuellement, réinitialiser les positions.
- Tri : ordre de la liste, nom, date d'ajout, dernière modification, note, temps de visionnage, manuel.
- Numéros de chaîne, logos (de la liste, du guide ou d'un dossier, avec priorité et correspondance approchée),
  chaînes récentes (nombre, délai), historique (jours, délai), temps de visionnage remis à zéro.

### 4.4 Lecteur
- Zapping Haut / Bas, saisie du numéro, « appuyer à nouveau pour changer », dernière chaîne, chaîne suivante /
  précédente avec panneau d'infos, écran noir au changement (option).
- Panneau d'infos (bas), panneau de réglages ; délais d'affichage réglables.
- Replay : revenir en arrière dans le direct (Gauche / Bas / RW selon réglage), redémarrer le programme, regarder un
  programme passé depuis le guide, sauts réglables (FF / RW / barre de progression), retour au direct.
- Pistes audio, vidéo, sous-titres (y compris réglages système), décalage audio, piste surround par défaut.
- Format d'image (normal, plein, zoom, réduit), par chaîne ou pour toutes.
- Multi-vue (2 à 4 écrans, ajouter / retirer un écran), image dans l'image (y compris au bouton Accueil).
- Minuterie de sommeil, lecteur externe, lecture auto de la dernière chaîne au démarrage.
- Technique : décodeur matériel / logiciel (vidéo, audio), passthrough audio, fréquence d'images auto (direct / VOD),
  changement de résolution, lecture en tunnel, taille de mémoire tampon, correction Amlogic.

### 4.5 Enregistrements
- Démarrer / arrêter depuis le lecteur (1 h ou jusqu'à la fin du programme), programmer depuis le guide,
  enregistrement personnalisé (date, heure, durée), répétition, marges avant / après.
- Listes : en cours, programmés, tous ; lecture, suppression, mise à jour.
- Dossier local ou partage réseau SMB.

### 4.6 Rappels
- Rappel sur un programme futur, minutes d'avance, fenêtre qui s'affiche (délai, action par défaut : regarder /
  ignorer), réveil de la box, liste « Mes rappels ».

### 4.7 VOD
- Films et séries Xtream (et Stalker) : catégories, regroupement optionnel, tri, fiche (affiche, résumé, acteurs,
  réalisateur, bande-annonce), saisons / épisodes, reprise, regarder depuis le début, épisode suivant auto,
  « Ma liste » (films, séries, programmes TV à regarder plus tard).

### 4.8 Recherche
- Chaînes, programmes du guide, VOD ; recherche vocale (préférée en option) ; historique ; favoris d'abord ;
  programmes passés sans replay en option ; rester sur la recherche en changeant de chaîne.

### 4.9 Télécommande
- Action de chaque touche réglable (OK, flèches, Retour, Menu, Guide, Info, Ch+/Ch−, couleurs, lecture, FF/RW,
  enregistrement…) en appui court et long ; réorganiser les boutons visibles / cachés du panneau ; restaurer.

### 4.10 Apparence
- Couleur d'accent (palette), couleur de fond, transparence de l'interface, taille du texte, style des cartes,
  horloge (position, taille, date), noms et numéros des chaînes, transitions animées, langue.

### 4.11 Contrôle parental
- Code PIN (créer, changer), bloquer chaînes / groupes, PIN requis pour (réglages, chaînes bloquées…),
  durée du déblocage (10 min, 30 min, 1 h, 2 h, jusqu'au redémarrage, jusqu'à une chaîne non bloquée).

### 4.12 Général
- Lancement au démarrage d'Android et au réveil, confirmation de sortie (double Retour), sauvegarde / restauration
  (fichier local), mise à jour de l'appli (§7), à propos.

**Écarts possibles** : l'APK ne dit pas tout du comportement (animations, ordre exact des menus, valeurs par défaut).
Chaque écran est relevé sur le lecteur de référence installé sur la box (adb, ou captures du propriétaire) avant sa maquette.

## 5. Saisie en ligne (titi.ipitivi.com)

Décision du propriétaire (2026-12-13) : **un site neuf, en sous-domaine, qui ne sert qu'à synchroniser les listes de
TITI**, totalement séparé d'ipitivi.com et de ses clients. TITI n'est ni vendu ni proposé aux clients IPI.TIVI.

- Worker Cloudflare **neuf** `titi-sync` (dans le dépôt vantaflow/titi, dossier `sync/`), base D1 **neuve**, sur
  `titi.ipitivi.com`. Le Worker `billing` d'IPI.TIVI et sa base ne sont pas touchés (seul un enregistrement DNS du
  sous-domaine est ajouté à la zone ipitivi.com).
- Pas de vitrine, pas de compte, pas de paiement, pas de page de téléchargement publique.
- Sécurité reprise des pratiques d'ipitivi.com (réécrites, pas importées) : listes chiffrées AES-256-GCM (clé en secret
  du Worker, données liées à l'appareil), rien de réaffiché en clair (seuls nom et type), aucun identifiant journalisé,
  limitation des essais par IP et par code.

Parcours :
1. Premier lancement sans liste : la télé s'enregistre (`POST /v1/devices` → identifiant + clé d'appareil gardée dans
   le stockage chiffré Android) et affiche « Ajoutez votre liste sur titi.ipitivi.com — code XXXXXX » + QR code.
2. Sur le site, le code (6 caractères, valable 10 min, usage unique) ouvre une session de gestion **de cette télé**
   (cookie, 30 min) : ajouter, modifier (remplacer les champs), supprimer, réordonner ses listes. Types : M3U,
   Xtream, Stalker ; lien de guide XMLTV optionnel par liste (par défaut le guide vient du fournisseur).
3. La télé interroge le site pendant que le code est affiché, puis récupère ses listes (`GET /v1/lists`, authentifié
   par la clé d'appareil) au démarrage et à chaque mise à jour de liste. Les listes restent stockées sur le site.
4. Plus tard : Réglages › « Gérer mes listes en ligne » réaffiche un nouveau code.

Toutes les données de visionnage (favoris, groupes, positions, historique…) restent sur la télé.

## 6. Approches considérées

- **A. Appli neuve, guide TV et liste de chaînes dessinés sur mesure — CHOISIE.** Kotlin, Media3/ExoPlayer, Room ;
  grille du guide et liste des chaînes en vues personnalisées (dessin direct, recyclage, aucune recomposition), le
  reste en Compose pour TV. Seule façon d'égaler la fluidité du lecteur de référence sur des milliers de chaînes × 7 jours.
- B. Copie d'IPI.TIVI allégée : plus rapide à démarrer, mais garde l'architecture lourde (accueil streaming) — contraire
  au « plus simple et plus rapide ». Écartée.
- C. Tout en Compose, guide compris : homogène, mais c'est le point faible d'IPI.TIVI (GuideNavRealisteTest à 400
  chaînes jamais inactif sous Compose 1.13). Écartée.

Le propriétaire a choisi A le 2026-12-13.

## 7. Architecture (décisions de l'approche A)

- Dépôt : `~/Projects/titi`, GitHub privé `vantaflow/titi`. Paquet Android `com.titi.tv`, figé dès le premier APK
  (le changer ensuite ferait perdre les données de la box).
- Modules : `app` (écrans), `core-data` (Room, dépôts), `core-parse` (M3U, Xtream, Stalker, XMLTV en flux), `core-player`
  (Media3, multi-vue, replay, enregistrement), `feature-epg` (vue grille sur mesure), `cloud` (titi.ipitivi.com) ; et `sync/` pour le Worker.
- Code d'IPI.TIVI réutilisable (copié, pas partagé) : lecteurs M3U / Xtream / XMLTV, nettoyage des titres — seulement s'ils tiennent les objectifs de vitesse, sinon réécrits.
- Données : import de la liste en flux vers Room par lots, index sur groupe / numéro / nom ; guide stocké par fenêtres
  de temps, chargé à la demande autour de la zone visible.
- Enregistrement : copie du flux (sans réencodage) dans un service de premier plan, planifié par AlarmManager.
- Mise à jour de l'appli : canal propre à TITI, séparé d'IPI.TIVI. APK signé publié en release GitHub, servi par
  `titi.ipitivi.com/v1/app/latest` ; l'appli propose la mise à jour (installation après accord, comme IPI.TIVI).

## 8. Vérification

- Tests unitaires (analyse des listes, du guide, tri, règles parentales, télécommande), tests d'interface (navigation
  à la télécommande dans le guide), tests sur la box à chaque version.
- Mesures comparées au lecteur de référence sur la box, même liste : premier chargement de la liste, ouverture du guide, temps de
  zapping, défilement du guide (images perdues). TITI ≤ lecteur de référence pour chaque mesure.
- Tour visuel de tous les écrans sur la box à chaque version (rien de tronqué), comparaison aux maquettes.

## 9. Ordre de réalisation (proposé)

1. Site titi.ipitivi.com : appareils, code, gestion des listes, `GET /v1/lists`, canal de mise à jour.
2. Socle : import de liste, Room, lecteur direct + zapping, écran « ajoutez votre liste ».
3. Guide TV sur mesure + liste des chaînes + panneaux.
4. Groupes, favoris, tri, masquage, logos, récents / historique, recherche.
5. Replay, pistes, formats, multi-vue, image dans l'image, réglages techniques du lecteur.
6. VOD.
7. Enregistrements, rappels.
8. Télécommande, apparence, contrôle parental, sauvegarde, démarrage auto, mise à jour.
9. Portail Stalker, enregistrement SMB, multi-vue à 4 (blocs coûteux, en dernier), mesures de vitesse, tour visuel,
   version 1.0.

Première version utilisable au quotidien sur la box : après le lot 5 (direct, guide, groupes, favoris, replay) —
proposition, à confirmer par le propriétaire. Les versions suivantes ajoutent un lot chacune.

## 10. Points ouverts

- Liste utilisée pour comparer avec le lecteur de référence sur la box (type, nombre de chaînes) et accès adb à la box (débogage
  réseau à activer) ; à défaut, captures du propriétaire.
- Échéance de la première version utilisable (proposition : après le lot 5).

## 11. Laissé au constructeur

Découpage fin des modules, bibliothèques secondaires (SMB, QR code), schéma Room, valeurs par défaut non relevées
sur la box (à aligner sur le lecteur de référence dès qu'elles sont observées).
