# Contrat de l’API

Le [contrat OpenAPI](openapi.json) est généré par Springdoc à partir des contrôleurs et de leurs DTO.

Avec le profil Spring `staging`, Swagger UI est disponible à `/swagger-ui.html` et la spécification JSON à `/v3/api-docs`. Utiliser un JWT de recette dans **Authorize** pour essayer les routes protégées. Les opérations d’écriture modifient les données de l’environnement connecté. Swagger UI et la génération OpenAPI sont réservés au profil staging.

Pour actualiser le contrat, démarrer la version à documenter avec le profil staging et ses variables d’environnement, puis lancer depuis le dépôt backend.

```sh
curl --fail --silent --show-error http://localhost:8080/v3/api-docs -o docs/api/openapi.json
```

Vérifier le diff du fichier avant de le publier.
