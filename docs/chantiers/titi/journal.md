# TITI — journal

format: 1
lancé par : utilisateur

| date | étape | état | fait / décidé | preuve | durée |
|---|---|---|---|---|---|
| 2026-12-13 | cadrer | en cours | démarrage à partir de la conception validée (docs/superpowers/specs/2026-12-13-titi-design.md) et du plan 1 | commit d57d32f | — |
| 2026-12-13 | cadrer | fait | brief : périmètre, H-1..H-6, 7 critères, 6 améliorations | docs/chantiers/titi/brief.md | 10 min |
| 2026-12-13 | concevoir | fait | D-1..D-30 ; Mistral : 4 P0 traités (D-17..D-21), 8 P1 acceptés, P2 traités ; porte passée | docs/chantiers/titi/conception.md | 25 min |
| 2026-12-13 | decouper | fait | 33 stories, 129 points, epics 0-9 ; porte 1 échouée (F1-F5 corrigés), porte 2 échouée sur un seul point nouveau (S-02 c2 dépendait de S-06) corrigé comme prescrit par le vérificateur, + écarts de forme ; pas de 3e passe | stories/ | 40 min |
| 2026-12-13 | realiser S-01 | en cours | plan écrit | stories/S-01.plan.md | — |
| 2026-12-13 | realiser S-01 | fait | Worker : chiffrement AES-GCM+AAD, appareils (clé hachée HMAC), limitation 5/h/IP, journaux sans secret | `npx vitest run` → Tests 9 passed (9) ; tsc et oxlint propres | 35 min |
| 2026-12-13 | realiser S-04 | en cours | plan écrit | stories/S-04.plan.md | — |
| 2026-12-13 | realiser S-04 | fait | code télé (6 car., 10 min, usage unique, empreinte HMAC), session signée 30 min, messages clairs, 429 au 11e code faux, contrôle d origine sur les POST | `npx vitest run` → Tests 23 passed (23) ; tsc et oxlint propres | 25 min |
| 2026-12-13 | realiser S-05 | en cours | plan écrit | stories/S-05.plan.md | — |
| 2026-12-13 | realiser S-05 | fait | listes en ligne : ajout / modification (mot de passe vide gardé, jamais réaffiché) / suppression / ordre, chiffrées avec AAD, 20 au plus, HTML échappé, 403 autre origine, 404 autre télé ; GET /v1/lists ; D-31 (code simple et expliqué) ajoutée | `npx vitest run` → Tests 40 passed (40) ; tsc : No errors found ; oxlint propre | 35 min |
| 2026-12-13 | realiser S-02 | en cours | plan écrit | stories/S-02.plan.md | — |
| 2026-12-13 | realiser S-02 | suspendu | projet Gradle (app, core:model), lanceur TV, nom, bannière, allowBackup=false, réseau par domaine, CI avec annulation ; critères 1, 3, 4 prouvés ; critère 2 (APK signé sur tag) en attente : la création de la clé de signature attend l'accord du propriétaire | CI https://github.com/vantaflow/titi/actions/runs/49118137832 → success (894fc38) | 45 min |
| 2026-12-13 | realiser S-03 | fait | faux fournisseur M3U / Xtream / Stalker, guide XMLTV, replay, flux MPEG-TS (vidéo générée par ffmpeg dans la CI) | CI https://github.com/vantaflow/titi/actions/runs/49118137832 → success (894fc38) | 30 min |
| 2026-12-13 | realiser S-07 | en cours | plan écrit ; partie sans écran d abord, écran après maquette | stories/S-07.plan.md | — |
| 2026-12-13 | realiser S-07 | en cours | tâches 1-2 : SyncClient (401 → Unauthorized, réseau → Offline, champs inconnus ignorés) et PairingFlow (enregistrement unique, interrogation 3 s, code renouvelé à expiration, hors ligne + Réessayer) ; tests écrits avant le code mais lancés ensemble en CI (pas de compilation sur le Mac) | CI https://github.com/vantaflow/titi/actions/runs/49118764705 → success | 25 min |
| 2026-12-13 | realiser S-08 | en cours | plan écrit (S-07 attend la maquette pour son écran) | stories/S-08.plan.md | — |
| 2026-12-13 | realiser S-07 | en cours | tâche 3 : identité de la télé chiffrée (KeystoreSecretBox AES-256-GCM, EncryptedDeviceStore, valeur illisible → réenregistrement) ; reste l écran (maquette à valider) | CI https://github.com/vantaflow/titi/actions/runs/49119298080 → success | 15 min |
| 2026-12-13 | realiser S-08 | en cours | tâches 1-3 : lecteur M3U en flux (BOM, CRLF, virgules, #EXTGRP, 10 000 chaînes), masquage {u}/{p}, client Xtream (texte ou nombre, flux) | CI https://github.com/vantaflow/titi/actions/runs/49119934968 → success | 30 min |
| 2026-12-13 | realiser S-11 | en cours | plan écrit, lecteur XMLTV | stories/S-11.plan.md | — |
| 2026-12-13 | realiser S-08 | fait | import M3U et Xtream par lots de 2 000 (premières chaînes visibles dès le 1er lot), version de secours en cas d erreur, compte Xtream vérifié avant import, {u}/{p} en base, journaux masqués (Redact), allowBackup=false ; le choix d un fichier .m3u local à l écran arrive avec l écran des listes (S-09), l import d un fichier passe déjà par importM3u | CI https://github.com/vantaflow/titi/actions/runs/49120882927 → success | 1 h 10 |
| 2026-12-13 | realiser S-11 | fait | lecteur XMLTV en séquence (mémoire indépendante de la taille du guide), stockage par lots de 5 000, priorité des sources, décalage horaire, jours gardés, attribution manuelle par nom, guide Xtream auto (priorité 100, {u}/{p}), règle de mise à jour planifiée, effacer ; la planification WorkManager et la mesure mémoire sur box viennent avec l appli (S-09 / S-32) | CI https://github.com/vantaflow/titi/actions/runs/49122430131 → success | 50 min |
| 2026-12-13 | realiser S-10 | en cours | plan écrit ; logique d abord, écran après maquette | stories/S-10.plan.md | — |
| 2026-12-13 | realiser S-10 | en cours | tâches 1-2 : Zapper (boucle, numéro validé après 2 s, dernière chaîne, appuyer à nouveau, liste qui change) et RetryPolicy (1/2/4 s puis abandon) | CI https://github.com/vantaflow/titi/actions/runs/49122929232 → success | 20 min |
| 2026-12-13 | realiser S-18 | en cours | tâche 1 : adresses du replay xc / default / append / shift / flussonic (+ catchup-source gardé masqué à l import) ; écran et touches après S-12 | CI https://github.com/vantaflow/titi/actions/runs/49123306668 → success | 20 min |
| 2026-12-13 | realiser S-14 | en cours | plan écrit ; données d abord | stories/S-14.plan.md | — |
| 2026-12-13 | realiser S-14 | en cours | tâches 1-3 : favoris (ordre d ajout), groupes personnalisés (créer, renommer, listes choisies, copier sans doublon, déplacer, supprimer sans toucher aux chaînes), conservés après mise à jour ; un vrai défaut trouvé par le test (doublon qui changeait de place) corrigé ; reste l écran | CI https://github.com/vantaflow/titi/actions/runs/49124048686 → success | 30 min |
| 2026-12-13 | realiser S-15 | en cours | plan écrit ; données d abord | stories/S-15.plan.md | — |
| 2026-12-13 | realiser S-15 | en cours | tâches 1-3 : masquer / gérer la visibilité, renommer / restaurer (chaîne et groupe), dates d ajout et de modification notées à l import, 7 tris, ordre manuel et réinitialisation, temps de visionnage remis à zéro ; reste l écran | CI https://github.com/vantaflow/titi/actions/runs/49124556720 → success | 35 min |
| 2026-12-13 | realiser S-16 | en cours | plan écrit ; logique et données d abord | stories/S-16.plan.md | — |
| 2026-12-13 | realiser S-16 | en cours | tâches 1-2 : logo selon la priorité (liste, guide, dossier) avec correspondance approchée (casse, accents, signes, suffixes HD/FHD/4K), récents limités sans doublon, historique avec délai et jours gardés, temps de visionnage cumulé ; reste l écran (numéros) | CI https://github.com/vantaflow/titi/actions/runs/49125305008 → success | 25 min |
| 2026-12-13 | realiser S-17 | en cours | plan écrit ; index et requêtes d abord | stories/S-17.plan.md | — |
| 2026-12-13 | realiser S-17 | en cours | tâches 1-2 : index FTS4 unicode61 sans accents (chaînes, programmes), début de mot, favoris d abord, programmes passés seulement avec replay (option), historique des recherches, signes FTS neutralisés ; reste VOD (S-22) et écran | CI https://github.com/vantaflow/titi/actions/runs/49125806274 → success | 25 min |
| 2026-12-13 | realiser S-22 | en cours | plan écrit ; client, import et reprise d abord | stories/S-22.plan.md | — |
| 2026-12-13 | realiser S-22 | en cours | tâche 1 : client Xtream VOD (catégories, films, séries, fiches, épisodes par saison, adresses {u}/{p}) | CI https://github.com/vantaflow/titi/actions/runs/49126291454 → success | 20 min |
| 2026-12-13 | realiser S-22 | en cours | tâches 2-3 : films et séries importés avec le direct (même génération, remplacés à la mise à jour), reprise entre 30 s et 95 %, Ma liste (films, séries, programmes) ; le faux fournisseur donnait la même catégorie à tous les films (corrigé) ; reste les écrans | CI https://github.com/vantaflow/titi/actions/runs/49127128106 → success | 35 min |
| 2026-12-13 | realiser S-29 | en cours | plan écrit ; règles d abord | stories/S-29.plan.md | — |
| 2026-12-13 | maquettes | fait | 5 maquettes (site : code, listes vide, listes, formulaire ; télé : premier lancement) auto-validées sur consigne du propriétaire ; tailles relues, conformes à la conception (D-15) | https://claude.ai/artifact/1NeJ4CCtq2xz3b9x6UD4oN | — |
| 2026-12-13 | realiser S-06 | en cours | plan écrit | stories/S-06.plan.md | — |
| 2026-12-13 | realiser S-29 | en cours | tâches 1-2 : PIN à 4 chiffres salé (PBKDF2), changer avec l ancien, blocage chaînes et groupes, PIN pour les réglages, 6 durées de déblocage ; reste l écran du PIN | CI https://github.com/vantaflow/titi/actions/runs/49127860486 → success | 25 min |
| 2026-12-13 | realiser S-06 | en cours | tâches 1-3 : canal de mise à jour (jeton, dépôt titi seulement, version plus récente, sha256), apparence des maquettes (CSS dans la page, aucun script ni ressource externe, boutons nommés), CI du site | `npx vitest run` → Tests 48 passed (48) ; tsc et oxlint propres | 30 min |
