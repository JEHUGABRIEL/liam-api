# Exploitation LIAM GROUPE

## Déploiement

1. Ouvrir les PR backend et frontend vers `develop`. Attendre les résultats de Maven, Flyway, Spotless et Playwright. Utiliser les révisions liées dans les deux dépôts.
2. Déployer en staging le conteneur issu du commit validé et le frontend de recette correspondant. Configurer `SPRING_PROFILES_ACTIVE=staging`, les variables du [guide des environnements](environments.md) et la sonde Render `/api/health`.
3. Vérifier les logs Flyway et l’état de santé. Exécuter les parcours E2E sur staging avec des comptes et données de recette. Garder les liens vers les rapports et le digest de l’image.
4. Avant la mise en ligne commerciale, vérifier l’éligibilité des offres d’hébergement, l’isolation des environnements, l’état du monitoring, et la répétition du rollback. Enregistrer le digest de l’image et le déploiement frontend précédents.
5. Ouvrir les PR de livraison vers `main` et attendre les checks. Demander à JEHUGABRIEL d’approuver l’environnement GitHub `production`. Configurer Spring avec `SPRING_PROFILES_ACTIVE=prod`. Vérifier les migrations au démarrage avant de promouvoir le frontend Vercel ciblant l’API de production.
6. Contrôler `GET /api/health` (200), `GET /api/fitness/plans` (200) et `GET /api/pageant/editions/current` (200 ou 404 `NO_OPEN_EDITION`). Avec l’agence, effectuer une précommande boutique et confirmer son numéro depuis un compte admin autorisé. Utiliser des données approuvées pour la recette de production.
7. Vérifier le tag de la première livraison `v1.0.0` sur le commit effectivement livré. Relever le digest, la version de schéma, les résultats des tests et les liens de déploiement.

La mise en ligne commerciale est suspendue avec le budget actuel. Le [guide CI/CD](ci-cd.md) décrit les workflows. Le [registre des environnements](environments.md) indique l’état des services.

## Retour à la version précédente

1. Dès l’échec d’un contrôle critique, suspendre la promotion restante. Noter l’heure et ouvrir les logs avec le digest et le commit de la version.
2. Dans Render, ouvrir **Events**, retrouver le déploiement sain et redéployer son image. Dans Vercel, promouvoir le dernier déploiement sain si le frontend est concerné.
3. Vérifier `/api/health`, les trois contrôles HTTP de sortie et le journal Flyway. Mesurer le temps entre la décision et le retour au vert. Répéter sur staging pour vérifier l’objectif inférieur à cinq minutes.
4. Vérifier que la version précédente accepte le schéma courant avant de la réactiver. Si une migration est incompatible, garder les écritures suspendues le temps de choisir une migration corrective ou un point de restauration. Un rollback applicatif conserve les migrations déjà appliquées.

## Rotation et restauration

Les procédures par fournisseur, les coffres et les rôles sont dans [Environnements](environments.md). Après rotation, vérifier la santé, la connexion Supabase, une écriture métier de recette et l’upload. Ne jamais copier un secret dans les journaux ou tickets.

Pour restaurer Neon, noter un point UTC dans la fenêtre d’historique, restaurer vers une branche isolée, contrôler les tables métier, les comptages utiles et `flyway_schema_history`. Faire approuver par JEHUGABRIEL la promotion et la modification des URL directe et poolée. Conserver la branche d’origine jusqu’à la vérification de la reprise. Documenter les écritures potentiellement perdues après le point de restauration. [Restauration Neon](https://neon.com/docs/postgres/backup-restore/history-window)

## Logs et alertes

- Ouvrir **Logs** dans le service Render correspondant. Filtrer par heure, statut HTTP, message Flyway et `traceId` si disponible. Relier les erreurs de lancement au job GitHub Actions concerné. [Logs Render](https://render.com/docs/logging)
- Configurer un contrôle HTTPS de `/api/health` et une alerte après trois vérifications consécutives en échec. Utiliser également la sonde de santé du service. [Health checks Render](https://render.com/docs/health-checks)
- Alerter JEHUGABRIEL à partir de cinq réponses 5xx en cinq minutes et à chaque échec Flyway ou déploiement. Valider la capacité de notification avec l’offre retenue, puis tester chaque signal sur staging avant l’approbation de production.
- Lors d’une alerte, transmettre l’environnement, l’heure UTC, le statut, le digest et le `traceId`. JEHUGABRIEL coordonne avec le responsable d’agence, puis ouvre un dossier auprès du fournisseur concerné si nécessaire.

## Handover agence · 60 minutes

| Durée | Exercice |
| --- | --- |
| 10 min | Connexion admin et lecture des environnements |
| 15 min | Précommande WhatsApp boutique et OGAB, puis confirmation dans le back-office |
| 10 min | Création de formule et annulation d’un abonnement GFitness |
| 15 min | Ouverture d’édition, candidature et décision dans le back-office |
| 10 min | Alertes, rollback, accès et questions |

Inviter nominativement le responsable technique dans GitHub, Render, Neon, Supabase et Vercel avec les droits requis. Faire vérifier l’accès avec son compte et activer la double authentification lorsque possible. Remettre les liens vers les deux guides agence. Consigner la date de la session, la présence et les accès testés. Responsable technique et escalade initiale · JEHUGABRIEL.
