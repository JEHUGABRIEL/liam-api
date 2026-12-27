# Recette client LIAM GROUPE

La branche `deploy/recette-client` des deux dépôts combine le TICKET-030 avec le prototype Neon Auth et Object Storage. Les déploiements Render partent de cette branche et sont déclenchés manuellement.

- [Site de recette](https://liam-groupe-recette.onrender.com/fr) · Next.js sur Render Free.
- [API de recette](https://liam-groupe-recette-api.onrender.com/api/health) · Spring Boot, profils `staging,neon-poc`, sur Render Free.
- [Swagger de recette](https://liam-groupe-recette-api.onrender.com/swagger-ui.html).
- [Branche frontend](https://github.com/JEHUGABRIEL/liam-groupe/tree/deploy/recette-client).
- Neon staging, branche `poc-neon-auth-storage` avec PostgreSQL, Auth et Object Storage. Expiration programmée le 3 janvier 2027 à 02:00 UTC.

## Données et parcours

La recette contient un catalogue, un menu OGAB, une formule GFitness et une édition Miss Centrafrique d’essai. Les numéros de destination WhatsApp sont fictifs. Utiliser uniquement des coordonnées et des photos fictives. L’inscription peut être testée depuis `/login` avec l’OTP d’une adresse de test contrôlée. Les actions du back-office nécessitent un compte administrateur explicitement autorisé sur cette branche.

## Redéploiement

Construire et publier les branches de recette, puis lancer le déploiement manuel des deux services Render associés. Conserver dans Render les URL JDBC directes et poolées, les identifiants de migration et d’application, la clé Storage limitée à la branche et le secret de cookies Neon. Le frontend reçoit au build l’URL de l’API et l’URL publique du stockage. Séparer ces valeurs des configurations Supabase et Neon de production.

Vérifier ensuite la santé de l’API, le chargement des catalogues, une précommande fictive, la connexion et l’upload d’une image test. Le site peut nécessiter un démarrage à froid après inactivité.
