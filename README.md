# SaharaBank — Agentic Banking

**Aya Agrigah — Master SDIA — ENSET, UH2C**
Examen Systèmes Distribués Agentiques — Pr. Mohamed YOUSSFI

Application bancaire en microservices : **CQRS + Event Sourcing** avec Axon Framework, projections H2, Spring Cloud (Eureka, Config Server, Gateway réactive), assistant conversationnel **Gemini** relié aux données par des outils **MCP en lecture seule**, et interface **React**.

Stack : Java 17, Spring Boot 3.4.13, Axon Framework, Spring Cloud, Spring AI, React + TypeScript + Vite, Nginx, Docker Compose, GitHub Actions.

![Tableau de bord](documentation/screenshots/01-dashboard.png)

## Architecture

```mermaid
flowchart LR
  UI[interface-web<br/>React + Nginx :3000] -->|/api| GW[service-passerelle<br/>Gateway réactive :8888]
  GW -->|lb://| BEN[service-beneficiaires :8081]
  GW -->|lb://| TRF[service-virements :8082]
  GW -->|lb://| BOT[service-assistant :8083]
  BEN <--> AX[(Axon Server<br/>Event Store :8124)]
  TRF <--> AX
  BEN --- H1[(H2 projection)]
  TRF --- H2[(H2 projection)]
  BOT -->|MCP SSE, lecture seule| BEN
  BOT -->|MCP SSE, lecture seule| TRF
  BOT -->|API| G[Gemini]
  CFG[service-configuration :9999<br/>depot-configuration/] -.config.-> BEN & TRF & BOT & GW
  EUR[service-annuaire<br/>Eureka :8761] -.découverte.- GW & BEN & TRF & BOT
```

- **Écriture** : `POST → CommandGateway → Aggregate → événement → Axon Server (Event Store) → EventHandler → projection H2`.
- **Lecture** : `GET → QueryGateway → QueryHandler → repository de la projection`.

L'agrégat valide les commandes ; ses `EventSourcingHandler` reconstruisent l'état à partir des événements, sans refaire les contrôles de solde ni de RIB. Aucun événement n'est produit lorsqu'une règle métier est violée.

## Modules et ports

| Module | Rôle | Port |
|---|---|---|
| `api-bancaire` | Messages de requêtes partagés, modèles de lecture, énumérations | Bibliothèque |
| `service-configuration` | Spring Cloud Config (profil native), dossier `depot-configuration/` | 9999 |
| `service-annuaire` | Serveur Eureka | 8761 |
| `service-passerelle` | Gateway réactive, routage via Eureka, CORS | 8888 |
| `service-beneficiaires` | CQRS/ES, validation du RIB, projection H2, serveur MCP | 8081 |
| `service-virements` | CQRS/ES, règles de montant, de solde et d'état, projection H2, serveur MCP | 8082 |
| `service-assistant` | Client MCP + Gemini, mémoire de session bornée | 8083 |
| `interface-web` | React, Vite, TypeScript, servi par Nginx | 3000 (dev : 5173) |
| Axon Server | Bus de commandes/requêtes et Event Store durable | 8024 / 8124 |

## Démarrage avec Docker (recommandé)

Prérequis : Docker Compose. Python 3 pour les scripts de démonstration et de vérification (facultatifs).

```bash
git clone https://github.com/Agrigah/Agrigah-Aya-examen-sd-enset.git
cd Agrigah-Aya-examen-sd-enset
cp .env.example .env
# Renseigner GEMINI_API_KEY dans .env. Ne jamais versionner ce fichier.
docker compose up -d --build --wait --wait-timeout 300
python outils/seed_demo.py
python outils/smoke.py --chat
```

Ouvrir **http://localhost:3000**.

```bash
docker compose ps
docker compose logs --tail=50 service-passerelle
```

| Outil | Adresse |
|---|---|
| Interface | http://localhost:3000 |
| Gateway | http://localhost:8888 |
| Eureka | http://localhost:8761 |
| Axon Server | http://localhost:8024 |
| Config Server | http://localhost:9999 |

Les ports publiés sont liés à la boucle locale ; les services communiquent sur le réseau Docker `banking`. `docker compose down` conserve les volumes (événements Axon) ; `docker compose down -v` détruit l'historique.

## Démarrage local sous Windows

Prérequis : Java 17, Maven, Node 22+, Axon Server accessible.

```powershell
Copy-Item .env.example .env   # seulement si .env n'existe pas
pwsh -File outils/Start-Local.ps1
python outils/seed_demo.py
python outils/smoke.py --chat
pwsh -File outils/Stop-Local.ps1
```

Interface sur **http://localhost:5173**. PID et journaux dans `.run/` (ignoré par Git). Arrêter ces processus avant `docker compose up`. Détails : [documentation/deployment.md](documentation/deployment.md).

## Interface

| Bénéficiaires | Ajout d'un bénéficiaire |
|---|---|
| ![Bénéficiaires](documentation/screenshots/02-beneficiaires.png) | ![Ajout](documentation/screenshots/03-ajout-beneficiaire.png) |

| Virements | Mobile |
|---|---|
| ![Virements](documentation/screenshots/04-virements.png) | ![Mobile](documentation/screenshots/05-dashboard-mobile.png) |

L'interface propose le tableau de bord, la gestion des bénéficiaires (création, filtre par type de personne, action « Faire un virement »), la liste des virements avec filtres par statut (toutes, en attente, exécutées, rejetées, annulées) et l'assistant.

## Règles métier

**Bénéficiaires**
- Nom et prénom obligatoires ; type `PHYSIQUE` ou `MORALE`.
- RIB validé (format et clé), puis contrôle simulé de type service bancaire.
- Un même RIB ne peut être enregistré qu'une fois (doublon : HTTP 409).

**Virements**
- Montant **strictement supérieur à 100 DH**.
- Vérification de solde déterministe : simulation uniquement, sans débit ni réservation.
- Statut initial `PENDING`. Transitions autorisées : `PENDING → EXECUTED | REJECTED | CANCELED`. Les états finaux sont immuables.

Comptes sources fictifs :

| RIB source | Solde simulé |
|---|---|
| `011780000000000000000125` | 50 000 DH |
| `011780000000000000000222` | 500 DH |
| `011780000000000000000319` | 100 DH |

Les autres comptes suivent la règle documentée dans l'agrégat. Les données de seed sont marquées `DEMO`.

| Code HTTP | Signification |
|---|---|
| 202 | Commande acceptée, avec l'identifiant de l'agrégat |
| 400 | Entrée ou règle métier invalide |
| 404 | Ressource inexistante |
| 409 | RIB en doublon ou changement d'un état final |

Les lectures peuvent être en retard sur l'écriture le temps que la projection rattrape les événements (cohérence à terme) ; l'interface attend la projection après chaque commande réussie.

## Assistant IA et MCP

- `service-assistant` utilise Spring AI (intégration Google GenAI). Modèle par défaut `gemini-3.5-flash-lite`, modifiable avec `GEMINI_MODEL`.
- Les services métier exposent **six outils MCP en lecture seule** (SSE). Aucun outil d'écriture : l'assistant ne peut ni exécuter un virement ni modifier une donnée.
- Mémoire de conversation bornée, isolée par session, effaçable.
- `GEMINI_API_KEY` est lue uniquement par le backend, depuis l'environnement ; elle n'est jamais dans le frontend ni dans Git.
- Les données consultées pour répondre sont transmises au fournisseur du modèle (Google).
- Sans clé valide, l'assistant renvoie une erreur visible ; aucune réponse n'est simulée.

## Vérification de l'infrastructure

**Eureka** — les services s'enregistrent (le serveur Eureka ne s'enregistre pas lui-même) :

![Eureka](documentation/screenshots/06-eureka.png)

**Axon Server** — `service-beneficiaires` et `service-virements` connectés au contexte `default` (mode développement, TLS désactivé) :

![Axon Server](documentation/screenshots/07-axon-server.png)

**Docker Desktop** — conteneurs de la stack ; les journaux de `interface-web` montrent `GET /api/beneficiaries` et `GET /api/transfers` répondant 200 via Nginx :

![Docker Desktop](documentation/screenshots/08-docker-desktop.png)

## Tests

```bash
mvn -B verify
cd interface-web
npm ci
npm run build
```

- Agrégats (fixtures Axon) : clés de RIB, champs obligatoires, seuil de 100 DH, limites de solde, trois transitions autorisées, neuf tentatives depuis un état final.
- Intégration HTTP : projections, filtres, réponses d'erreur.
- Gateway : vraies requêtes HTTP transmises. Chatbot : isolation et effacement de la mémoire, liste blanche d'outils en lecture seule.
- Contrôle de bout en bout : `python outils/smoke.py --chat`.

Résultats consignés dans [documentation/validation-results.md](documentation/validation-results.md) : **73 tests Maven, 37 contrôles d'exécution, 9 contrôles navigateur, 8 conteneurs sains**.

## CI/CD

`.github/workflows/ci.yml`, à chaque push : compilation et tests du backend (Java 17), build de l'interface (`npm ci`, `npm run build`), construction des images Docker. Aucun secret Gemini n'est requis pour les tests. Le déploiement distant est manuel (`workflow_dispatch`, `deploy=true`, branche `main`) et exige un runner Linux auto-hébergé labellisé `banking`, un environnement GitHub `demo` et le secret `GEMINI_API_KEY`.

## Sécurité

Le mode actuel est un **mode développement avec vue de démonstration partagée** : pas d'authentification utilisateur. La proposition de production (Keycloak/OIDC, JWT, contrôle de propriété, TLS/mTLS, contrôle d'accès Axon, limitation de débit) est décrite dans [documentation/security.md](documentation/security.md) ; ces contrôles ne sont **pas** présentés comme implémentés.

## Livrables

- [Architecture](documentation/architecture.md) et [diagramme de classes](documentation/class-diagram.md) (Mermaid)
- [Sécurité](documentation/security.md) et [déploiement](documentation/deployment.md)
- [Requêtes HTTP](requests.http)
- [HANDOFF.md](HANDOFF.md)
- [Rapport PDF](livrable/pdf/rapport.pdf), [source Markdown](documentation/rapport.md), [captures](documentation/screenshots)

## Limites connues

- Solde et vérification de compte simulés ; aucune banque réelle n'est connectée.
- Projections H2 en mémoire : recréées par relecture des événements à chaque redémarrage d'un service métier.
- Pas d'authentification dans le mode actuel.
- Pas d'historique de chat persistant au-delà de la session.
