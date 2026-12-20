# LIAM Groupe API

Socle du monolithe modulaire LIAM Groupe, construit avec Spring Boot 3.3 et Java 21.

## Prérequis

- JDK 21. Vérifier avec `java -version`.
- Apache Maven 3.6.3 ou supérieur. Vérifier avec `mvn -version`.
- Docker pour les services du développement local. Le squelette démarre sans conteneur ni base de données.

## Build et lancement

```sh
mvn clean verify
mvn spring-boot:run "-Dspring-boot.run.profiles=dev"
```

Le JAR produit par le build se lance avec le profil de production via cette commande.

```sh
java -jar target/liam-api-0.1.0-SNAPSHOT.jar --spring.profiles.active=prod
```

Dans les deux profils, `GET http://localhost:8080/api/health` répond avec un statut HTTP 200 et le JSON `{"status":"UP"}` lorsque l’application est opérationnelle. En production, c’est la seule route Actuator exposée.

## Structure et conventions

```text
com.liamgroupe.backend
├── LiamGroupeApplication.java
├── shared/
│   ├── exception/
│   ├── security/
│   ├── config/
│   └── util/
├── auth/
├── shop/
├── restaurant/
├── fitness/
└── pageant/
```

- Chaque domaine regroupe ses fonctionnalités dans son propre package, avec un découpage vertical par fonctionnalité.
- Les packages métier sont indépendants et peuvent utiliser le code transversal de `shared`.
- Les contrôleurs délèguent immédiatement au service. La logique métier réside dans les services.
- Les DTO exposés utilisent de préférence des `record` Java. L’ajout de Lombok reste soumis à la validation de l’équipe.

## Architecture

Voir le [registre des décisions d’architecture](docs/adr/README.md).
