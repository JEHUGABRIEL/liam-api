# Décisions d’architecture

Registre des décisions reprises du backlog Fondations v2.0.

| ID | Décision |
| --- | --- |
| [ADR-01](ADR-01.md) | Monolithe modulaire avec un découpage vertical par fonctionnalité. |
| [ADR-02](ADR-02.md) | Supabase Auth est conservé et Spring Boot agit comme serveur de ressources JWT. |
| [ADR-03](ADR-03.md) | Les JWT ES256 sont validés via le JWKS de Supabase. |
| [ADR-04](ADR-04.md) | Flyway gère le schéma et Hibernate le valide avec `ddl-auto=validate`. |
| [ADR-05](ADR-05.md) | Une précommande invitée est persistée et donne lieu à un lien `wa.me`. |
| [ADR-06](ADR-06.md) | Les commandes invitées expirent automatiquement au bout de 24 heures. |
| [ADR-07](ADR-07.md) | L’inscription à Miss Centrafrique est ouverte aux personnes sans compte. |
| [ADR-08](ADR-08.md) | L’UUID Supabase sert de `user_id`. |
| [ADR-09](ADR-09.md) | La base métier réside sur Neon, en dehors de Supabase. |
| [ADR-10](ADR-10.md) | Les services garantissent l’intégrité des références aux utilisateurs Supabase. Le schéma métier ne déclare aucune clé étrangère vers `auth.users`. |
| [ADR-11](ADR-11.md) | Supabase reste utilisé uniquement pour Auth et Storage. |
