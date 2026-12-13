# TITI — brief

Référence détaillée : `docs/superpowers/specs/2026-12-13-titi-design.md` (validée par le propriétaire le 2026-12-13).
Ce brief n'en répète que l'essentiel.

## 1. Le problème
IPI.TIVI, l'appli IPTV du propriétaire, est jugée plus lourde et plus lente que le lecteur de référence, qu'il utilise sur sa
box. Il veut sa propre appli, aussi simple et rapide que le lecteur de référence, où la liste se saisit en ligne et pas sur la télé.

## 2. Pour qui
- Le propriétaire et ses proches (box Android TV). Pas les clients IPI.TIVI.
- Sur téléphone ou ordinateur : la personne qui saisit les listes sur titi.ipitivi.com.

## 3. Objectif
- Parité de fonctions avec le lecteur de référence (spec §4), toutes incluses, sans compte ni paiement.
- Sur la box de référence et la même liste : chargement de la liste, ouverture du guide, zapping et défilement du
  guide au moins aussi rapides que le lecteur de référence.
- Liste saisie en ligne avec un code télé, reçue par la télé sans autre manipulation.

## 4. Périmètre / hors périmètre
**Dans le périmètre** : site de synchro titi.ipitivi.com (Worker + D1 neufs) ; appli Android TV `com.titi.tv` :
sources M3U / Xtream / Stalker, guide TV, chaînes et groupes, lecteur (replay, multi-vue, PiP, pistes, réglages
techniques), enregistrements, rappels, VOD, recherche, télécommande, apparence, contrôle parental, sauvegarde,
démarrage auto, mise à jour.
**Hors périmètre** : comptes, Premium, paiement, pub, télémétrie ; accueil façon streaming, TMDB ; autres plateformes
qu'Android TV ; toute modification d'IPI.TIVI ou du Worker `billing` ; tout code, texte, nom ou visuel du lecteur de référence.

## 5. À valider en priorité
- Formulaire de modification d'une liste : réaffiche adresse, utilisateur, MAC et lien du guide (jamais le mot de passe).
  Choix fait pour pouvoir corriger une faute ; à infirmer d'une ligne.
- Première version utilisable au quotidien : après le lot direct + guide + groupes + replay.

## 6. Hypothèses
- H-1 : la box de référence (192.168.0.41) redevient pilotable par adb (débogage réseau) ; sinon, captures du
  propriétaire pour relever le lecteur de référence, et tests automatiques sur émulateur Android TV dans GitHub Actions.
- H-2 : la liste de comparaison est une liste Xtream de quelques milliers de chaînes avec guide du fournisseur.
- H-3 : compilations et émulateur sur GitHub Actions ; ni machine IA (consigne du propriétaire), ni build lourd sur le Mac.
- H-4 : APK signé avec une clé propre à TITI, gardée hors du dépôt (coffre CSM + secret GitHub).
- H-5 : minSdk 23 (box Android TV anciennes), targetSdk le plus récent.
- H-6 : nom affiché « TITI » ; logo et palette créés pour TITI (maquettes Claude Design).

## 7. Critères de réussite
1. `https://titi.ipitivi.com/` répond ; un code affiché par la télé ouvre la gestion de ses listes.
2. Une liste saisie en ligne apparaît sur la télé sans autre action, en moins de 10 s après l'enregistrement.
3. Aucun identifiant IPTV en clair en base, dans un journal ou dans une page (tests) ; seule exception : le formulaire
   de modification d'une liste réaffiche adresse, utilisateur, MAC et guide, jamais le mot de passe (§5).
4. Chaque fonction de la spec §4 a au moins un test automatisé qui la prouve.
5. Mesures sur la box : TITI ≤ lecteur de référence pour les 4 mesures de la spec §8. L'émulateur ne sert que de filet contre les
   régressions ; sans accès à la box, ce critère est déclaré non prouvé (conception D-20).
6. Tour visuel de tous les écrans : rien de tronqué, conforme aux maquettes.
7. CI verte ; APK publié en release GitHub et annoncé par `titi.ipitivi.com/v1/app/latest`.

## 8. Ce qui existe déjà et sera réutilisé
- Pratiques d'ipitivi.com (chiffrement AES-GCM avec AAD, codes à alphabet sans ambiguïté, limitation par IP) :
  réécrites dans `sync/`, rien d'importé du Worker `billing`.
- Lecteurs M3U / Xtream / XMLTV et nettoyage des titres d'IPI.TIVI (dépôt vantaflow/IPI.TIVI, `android-native`) :
  copiés seulement s'ils tiennent les objectifs de vitesse.
- Méthodes de test sur la box (adb, tour visuel) éprouvées sur IPI.TIVI.

## 9. Propositions d'amélioration (impact / effort)
1. QR code sur l'écran du code télé, ouvrant `titi.ipitivi.com/?c=CODE` prérempli — fort / S.
2. Rafraîchissement immédiat : la télé interroge `/v1/code/status` toutes les 3 s pendant l'affichage du code — fort / S.
3. Import de la liste en tâche de fond avec affichage des chaînes dès les premiers lots — fort / M.
4. Mesures de vitesse automatisées (macrobenchmark) dans la CI, pour éviter les régressions — moyen / M.
5. Sauvegarde des réglages de la télé sur le site (chiffrée) en plus du fichier local — moyen / M (après la v1).
6. Reporter Stalker, SMB et multi-vue à 4 en fin de chantier (coût élevé, usage incertain) — moyen / S.
