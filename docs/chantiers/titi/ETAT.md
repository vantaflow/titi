# TITI — état au 2026-12-13 (fin de soirée, version 0.7.3)

## Ce qui marche, vérifié sur la box (Mecool, 192.168.0.184, Android 14)

- **Premier lancement** : la télé affiche un code + QR ; on saisit la liste sur https://titi.ipitivi.com ; la télé la
  reçoit toute seule. Une liste `…/get.php?username=…&password=…` est lue par l'interface Xtream du fournisseur.
- **Plein écran** : direct, zapping Haut / Ch+ / Ch−, numéros au clavier, panneau d'infos (logo ou numéro, programme
  en cours, horaires, avancement, temps restant), Bas → tuiles (Guide TV, Historique, chaînes récentes),
  OK → liste des chaînes avec colonne des groupes (Gauche), Guide / Gauche → guide TV plein écran.
- **Écran principal** (Retour depuis le plein écran) : barre d'icônes (Recherche, TV, Films et séries, Réglages),
  groupes de la liste, aperçu vidéo + programme, guide en grille du groupe ; Retour revient au plein écran.
- **Guide TV** : programmes du fournisseur (rechargés toutes les 12 h), programmes passés grisés, heure actuelle,
  chaîne visée toujours surlignée.
- **Recherche** : chaînes et programmes, recherches récentes (index plein texte, recherche de secours par texte).
- **Films et séries** : catégories, affiches, fiche (résumé, acteurs, réalisation), lecture avec commandes,
  reprise au-delà de 30 s ; épisodes des séries par saison. VOD chargée en arrière-plan après les chaînes
  (236 002 titres pour la liste de test, ~3 min).
- **Réglages** : code pour gérer les listes en ligne, mise à jour immédiate des listes, à propos.
- **Retour** ne ferme jamais TITI par erreur (BackHandler à chaque niveau) ; écran gardé allumé.
- **Mises à jour** : chaque tag `vX.Y.Z` publie un APK signé et l'annonce sur `titi.ipitivi.com/v1/app/latest`.

## Comment installer une nouvelle version sur la box

`gh release download vX.Y.Z -R vantaflow/titi -p 'titi-X.Y.Z.apk'` puis `adb -s 192.168.0.184:5555 install -r titi-X.Y.Z.apk`.

## Ajouté le 2026-12-13 au soir (0.5 → 0.7.3)

Replay et lecteur complet, organisation des chaînes (favoris, groupes perso, masquage, noms, tris), enregistrements et
rappels (SMB compris), multi-vue et image dans l'image, télécommande réglable, contrôle parental, apparence, sauvegarde,
mise à jour dans l'appli, portail Stalker, Ma liste, épisode suivant, listes activables. Détail par story dans journal.md.

## Reste à faire

1. Tour complet sur la box de la 0.7.3 (reporté : box en veille), puis version 1.0 (S-32 : mesures de vitesse).
2. Écarts assumés : langue anglaise, décalage audio, correction Amlogic, replay et VOD des portails Stalker, logos du
   guide ou d'un dossier, options de liste côté télé (connexions max, VOD seule, décalage, proxy UDP).

## Points connus

- Le fournisseur de test n'autorise qu'**une connexion** : le lecteur de référence et TITI ne peuvent pas lire en même temps.
- Les captures d'écran de la box montrent parfois la vidéo en noir (couche vidéo protégée) : ce n'est pas un défaut.
