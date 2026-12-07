# Q9 - Proposition de sécurité

Le POC fonctionne en mode développement sans authentification. Cette section décrit la solution cible ; les mécanismes Keycloak, JWT, limitation distribuée et mTLS ci-dessous ne sont pas présentés comme déjà déployés.

## Authentification et autorisation

Keycloak sert de fournisseur OAuth2/OIDC, avec un realm `agentic-bank`. La SPA React est un client public : Authorization Code + PKCE, sans secret embarqué, URI de redirection explicitement autorisées. Les jetons d'accès sont conservés en mémoire ; les sessions et le renouvellement doivent être adaptés au déploiement, idéalement avec un BFF et un cookie HttpOnly, Secure, SameSite.

La Gateway réactive devient un resource server JWT (`spring-boot-starter-oauth2-resource-server`). Elle vérifie signature, émetteur, audience, expiration et rôles. `CUSTOMER` accède uniquement à ses propres bénéficiaires, virements et conversations. `ADMIN` dispose des fonctions d'administration autorisées. Les claims Keycloak sont convertis en autorités Spring Security. Un identifiant de client signé est propagé ; il ne provient jamais d'un champ libre de la requête.

Les services métier vérifient aussi le JWT et la propriété des objets. Un simple contrôle de rôle à la passerelle ne suffit pas : le modèle réel doit ajouter `customerId` aux événements, projections et requêtes et vérifier ce propriétaire lors de chaque commande/lecture. Sans cette extension, le POC présente une vue de démonstration commune, pas une isolation multi-client.

## Communications internes

HTTPS à l'entrée et TLS/mTLS entre services, certificats gérés par l'infrastructure. Les services et endpoints MCP ne sont pas exposés publiquement. Les appels MCP propagent une identité de service et une identité client vérifiée, avec filtrage de propriété côté serveur. Les outils restent en lecture seule. Le jeton de l'utilisateur peut être transmis via l'en-tête Authorization ; `TokenRelay` nécessite une configuration OAuth2 client dédiée et ne doit pas être supposé actif dans un simple resource server.

Axon Server active le contrôle d'accès avec un jeton d'application et TLS pour gRPC. Config Server, Eureka, Actuator, Swagger et H2 restent sur le réseau d'administration. En production, désactiver la console H2, passer à PostgreSQL, restreindre les rôles DB et séparer les contextes Axon si une frontière d'isolation le nécessite.

## Protection des données et des entrées

Les clés Gemini, secrets Keycloak et jetons Axon viennent de variables d'environnement ou d'un gestionnaire de secrets, jamais de Git ni de la SPA. L'exemple `.env.example` ne contient que des valeurs factices. Masquer les RIB dans les journaux et les écrans d'exploitation, limiter les champs transmis à Gemini, définir consentement/rétention et faire valider l'usage du fournisseur externe.

Validation Bean Validation à l'entrée et invariants répétés dans les agrégats. Contrainte de flux unique pour un RIB, verrouillage optimiste Axon et états terminaux. Ajouter des clés d'idempotence pour les virements : le POC génère un nouvel identifiant à chaque création et ne protège pas encore un rejeu HTTP de cette création.

La Gateway cible utilise RequestRateLimiter + Redis, une clé par utilisateur authentifié, des limites de taille et des délais explicites ; l'assistant reçoit en plus un budget de tokens/appels. CORS reste limité aux origines connues. Journaliser les décisions d'accès et les changements d'état dans une piste d'audit, sans secrets ni contenu bancaire intégral.

Les réponses d'outils sont traitées comme des données non fiables pour réduire l'injection de prompt. L'assistant applique une liste blanche d'outils de lecture. Ce garde-fou ne remplace pas l'autorisation côté serveur ni l'isolation des données par client.

## Étapes de mise en production

1. Ajouter la propriété client au domaine et aux contrats, puis tester les accès croisés interdits.
2. Déployer Keycloak et configurer PKCE, JWT, audience et rôles sur la Gateway et les services.
3. Activer TLS/mTLS, jetons Axon, secrets et protection MCP ; fermer les ports d'administration.
4. Ajouter Redis, idempotence, réservations de solde, audit, sauvegardes et tests de sécurité.
