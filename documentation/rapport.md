# Examen Systèmes Distribués Agentiques

Aya Agrigah - Master SDIA - ENSET, UH2C

Encadrant : Pr. Mohamed YOUSSFI

Date : 7 décembre 2026

## Présentation et périmètre

Le projet est une preuve de concept bancaire. Un client ajoute ses bénéficiaires, crée des virements puis consulte leur état depuis une interface React. Un assistant Gemini interroge les données de lecture par MCP. Il ne dispose d'aucune commande de modification.

L'objectif technique est de séparer les décisions métier des lectures. Axon Server conserve les événements et transporte les messages ; les bases H2 contiennent les projections. Une commande acceptée retourne HTTP 202. Son résultat peut apparaître légèrement plus tard dans la lecture, ce que l'interface prend en compte.

Le code est livré dans le dépôt Git du projet, branche `main`. La convention de nommage du sujet serait `agrigah-aya-examen-sd-enset`. Aucune modification de visibilité ni soumission sur Classroom n'est effectuée par l'application.

| Élément | Choix retenu |
|---|---|
| Java et Maven | Java 17, Maven 3.9.9 local |
| Spring Boot et Spring Cloud | 3.4.13 et train 2024.0.3 |
| Axon | BOM 4.10.3, Axon Server 2024.2.6 |
| Spring AI | Serveurs MCP 1.0.3 ; chatbot natif Google GenAI 1.1.8 |
| Modèle | Gemini 3.5 Flash-Lite, configurable par GEMINI_MODEL |
| Données de lecture | Une base H2 en mémoire par service métier |
| Frontend | React 19, TypeScript 5.8, Vite 6.3 |

Les sections suivantes répondent aux questions 2 à 9. Les preuves de validation proviennent des tests Maven, des appels HTTP et des parcours du navigateur. Les fichiers JSON de vérification et les captures sont conservés dans `documentation/`.

## Q2. Architecture technique

Le parent Maven agrège six microservices et une bibliothèque `api-bancaire`. Cette bibliothèque partage les énumérations, les messages de requête et les modèles de lecture. Les agrégats et les entités JPA restent dans leur service respectif.

![Architecture technique et flux de communication](diagrams/architecture.png)

La Gateway réactive découvre les instances par Eureka et route `/api/beneficiaries`, `/api/transfers` et `/api/chat`. Config Server utilise le profil natif et le répertoire `depot-configuration/`. Les échanges métier asynchrones passent par Axon Server ; les appels de l'assistant aux outils MCP utilisent HTTP/SSE, conformément à la question 5.

Le diagramme de classe global décrit les contrats du domaine et leurs énumérations. Le diagramme technique complémentaire détaille les agrégats, projections et outils. Les deux bases H2 ne partagent aucune table. Un virement conserve l'identifiant de son bénéficiaire ; le QueryGateway vérifie l'existence de celui-ci avant d'envoyer la commande de création.

![Diagramme de classe global](diagrams/class-diagram.png)

Les réponses de listes Axon utilisent des enveloppes concrètes BeneficiaryList et TransferList. Elles préservent le type des éléments pendant la sérialisation Jackson, tout en gardant des tableaux JSON dans les API REST. Deux tests traversent la conversion du bus de requêtes puis la sérialisation et la désérialisation.

Les sources Mermaid sont disponibles dans `documentation/architecture.md` et `documentation/class-diagram.md`, et les versions SVG permettent un agrandissement sans perte.

## Q3. Service de gestion des bénéficiaires

Un bénéficiaire possède un identifiant, un nom, un prénom, un RIB et un type `PHYSICAL` ou `LEGAL`. `CreateBeneficiaryCommand` est traité par le constructeur de l'agrégat. Si les règles sont respectées, un `BeneficiaryCreatedEvent` est ajouté au flux Axon. La projection crée ensuite une ligne H2 et répond à `GetAllBeneficiaries` et `GetBeneficiaryById`.

### Validation du RIB

Le RIB marocain comporte 24 chiffres : 3 pour la banque, 3 pour l'agence, 16 pour le compte et 2 pour la clé. La méthode privée `validateRib` simule la réponse du service REST de validation. Elle calcule :

```text
clé = 97 - ((89 × banque + 15 × agence + 3 × compte) modulo 97)
Exemple valide : 011780000000000000000125
```

Le calcul utilise `BigInteger`. Les comptes de 16 chiffres ne sont donc pas soumis à un débordement dans le calcul pondéré. Les noms doivent être renseignés, limités à 100 caractères et sont nettoyés en bordure. Le type de personne est obligatoire.

```java
if (!validateRib(command.rib())) {
    throw new IllegalArgumentException("Invalid Moroccan RIB...");
}
apply(new BeneficiaryCreatedEvent(command.id(),
    command.lastName().trim(), command.firstName().trim(),
    command.rib(), command.personType()));
```

### Unicité et cohérence

Pourquoi ne pas se contenter d'une recherche H2 avant l'ajout ? Deux requêtes concurrentes pourraient lire une projection encore vide. L'identifiant est donc dérivé du RIB avec un UUID déterministe, et l'agrégat refuse un identifiant arbitraire. La contrainte du flux d'événements Axon empêche deux créations de ce même bénéficiaire. La recherche préalable sert seulement à produire rapidement une réponse HTTP 409 explicite.

Les 20 cas de fixture Axon couvrent la création valide, les champs manquants, les formats incorrects, la mauvaise clé, l'identifiant incohérent et un compte de grande valeur. Trois tests HTTP supplémentaires vérifient la projection, les filtres, le doublon, le code 400 et le code 404.

![Liste des bénéficiaires alimentée par la projection H2](screenshots/beneficiaries.png)

![Refus d'un RIB dont la clé est incorrecte](screenshots/validation-rib.png)

## Q4. Service de gestion des virements

Un virement contient l'identifiant du bénéficiaire, le RIB source, le montant, la description, la date, le type et l'état. La date est attribuée par le serveur. Les montants utilisent `BigDecimal` avec deux décimales et sont stockés dans une colonne décimale.

La création exige un montant strictement supérieur à 100 DH. `100.00` est refusé ; `100.01` est accepté si le solde le permet. Une méthode privée simule la vérification du solde à partir du dernier chiffre du numéro de compte, avant les deux chiffres de clé.

| Suffixe du compte | Solde simulé |
|---|---|
| 1 | 50 000,00 DH |
| 2 | 500,00 DH |
| 3 | 100,00 DH |
| Autre | 10 000,00 DH |

Ce contrôle est déterministe. Le POC ne débite pas de grand livre et ne réserve aucun solde ; plusieurs virements sont donc évalués séparément. Une application bancaire réelle demanderait une réservation atomique dans un agrégat de compte, puis une saga d'exécution et de compensation.

### Transitions autorisées

| État courant | Exécuter | Rejeter | Annuler |
|---|---|---|---|
| PENDING | EXECUTED | REJECTED | CANCELED |
| EXECUTED | Refus 409 | Refus 409 | Refus 409 |
| REJECTED | Refus 409 | Refus 409 | Refus 409 |
| CANCELED | Refus 409 | Refus 409 | Refus 409 |

```java
private void transition(TransferStatus target) {
    if (status != TransferStatus.PENDING) {
        throw new IllegalStateException("Transfer is terminal...");
    }
    apply(new TransferStatusChangedEvent(id, target));
}
```

Les handlers d'événements reconstruisent l'identifiant et le statut de l'agrégat. La projection JPA conserve les autres champs et met à jour le statut après chaque événement. Les requêtes permettent une lecture par identifiant, par bénéficiaire, par état ou sans filtre. Les filtres bénéficiaire et état peuvent être combinés.

Les 38 cas de fixture couvrent les bornes de montant, la précision, les soldes, les champs requis, les trois transitions permises et les neuf tentatives depuis un état terminal. Trois tests HTTP vérifient la création, les lectures et les erreurs jusqu'au refus d'annuler un virement exécuté.

![Virements et actions de traitement dans l'interface](screenshots/transfers.png)

## Q5. Assistant Gemini et protocole MCP

Les services métier utilisent le starter Spring AI MCP WebMVC. Leurs outils appellent uniquement le `QueryGateway`. Les opérations de création et de changement d'état ne sont pas enregistrées comme outils.

| Serveur | Outils exposés |
|---|---|
| Bénéficiaires | listBeneficiaries, getBeneficiaryById |
| Virements | listTransfers, getTransfersByStatus, getTransfersByBeneficiary, getTransferById |

Le module `service-assistant` utilise le client MCP WebFlux pour établir les connexions SSE avec les deux serveurs. Son `ChatClient` reçoit les callbacks MCP et transmet les schémas d'outils à Gemini. Le modèle peut demander une lecture, en recevoir le résultat, puis formuler une réponse. La réponse HTTP contient `toolsUsed`, calculé lors des vrais appels d'outils plutôt que déclaré par le modèle.

L'intégration utilise le starter natif Google GenAI de Spring AI 1.1.8 dans le module chatbot. Cette version conserve les thought signatures nécessaires au cycle d'appel d'outils de Gemini 3.5. Le modèle retenu est `gemini-3.5-flash-lite`, vérifié par une génération réelle puis par un appel MCP complet. Les serveurs métier conservent Spring AI 1.0.3 et le transport SSE ; l'ensemble a été exécuté sous Spring Boot 3.4.13.

La clé vient de `GEMINI_API_KEY`, sur le serveur. Aucun secret n'est placé dans le bundle React. Les signatures restent gérées par la bibliothèque pendant l'inférence et ne sont ni affichées au client ni enregistrées dans le dépôt.

```yaml
spring:
  ai:
    google:
      genai:
        api-key: ${GEMINI_API_KEY:not-configured}
        chat:
          options:
            model: ${GEMINI_MODEL:gemini-3.5-flash-lite}
            include-thoughts: true
            thinking-level: LOW
            max-output-tokens: 8192
```

Le budget de sortie est fixé à 8 192 tokens avec un niveau de réflexion LOW. Une réponse interrompue par la limite de sortie est refusée : le serveur ne présente pas un identifiant bancaire tronqué comme une réponse complète. Ce comportement possède un test dédié.

La mémoire conserve au plus 20 messages par session. Les sessions inactives expirent après 30 minutes, avec une limite de 100 sessions. Un UUID distingue chaque conversation, et DELETE `/chat/{sessionId}` l'efface. Les tests vérifient la continuité d'une conversation, l'isolation d'une autre session et l'effacement. Un test supplémentaire contrôle qu'un outil d'écriture proposé par un serveur serait exclu de la liste blanche du chatbot.

Les noms et descriptions retournés par les outils sont traités comme des données non fiables dans l'instruction système. Ce filtre réduit la surface d'injection de prompt, mais l'autorisation métier doit rester côté serveur dans une version authentifiée.

![Réponse de Gemini fondée sur les outils MCP de lecture](screenshots/assistant.png)

## Q6. Services techniques

Eureka écoute sur 8761. Les services applicatifs ainsi que Config Server s'y enregistrent ; le serveur Eureka ne s'enregistre pas lui-même. La Gateway utilise des URI `lb://...`, et non des adresses métier codées en dur. Des variables de remplacement existent uniquement pour faciliter les tests HTTP des routes.

| URL publique | Destination et traitement |
|---|---|
| /api/beneficiaries/** | service-beneficiaires, chemin conservé |
| /api/transfers/** | service-virements, chemin conservé |
| /api/chat/** | service-assistant, suppression du préfixe /api |

Config Server écoute sur 9999 avec le profil `native`. Il sert `depot-configuration/application.yml` à tous les clients. Les noms de services, ports et réglages de démarrage disposent aussi de valeurs locales de secours. Les délais de rafraîchissement Eureka et la journalisation Axon sont gérés dans la configuration commune.

La Gateway fonctionne avec WebFlux et Netty, sans starter MVC. Sa configuration CORS autorise les origines locales de Vite et de Nginx, les méthodes nécessaires et l'en-tête Authorization prévu pour la version sécurisée. Les délais de connexion et de réponse sont explicites.

Les trois tests de Gateway utilisent un vrai serveur HTTP de test. Ils vérifient le transfert des chemins métier, la réécriture du chemin chat et la réponse au preflight CORS.

![Instances applicatives enregistrées auprès d'Eureka](screenshots/eureka.png)

![Axon Server : infrastructure de messagerie et stockage des événements](screenshots/axon.png)

## Q7. Interface web React

L'interface Sahra Bank reprend le bleu `#1E5AA8`, le bleu foncé `#0B2A4A` et l'orange `#FF7A00`. Les variables CSS sont centralisées. Les badges distinguent les états : orange pour l'attente, vert pour l'exécution, rouge pour le rejet et gris pour l'annulation.

Le tableau de bord calcule ses chiffres à partir des projections reçues. La liste des bénéficiaires propose un filtre de personne, une recherche et la copie du RIB. La liste des virements propose un filtre d'état, une recherche et les actions autorisées. Les opérations terminales demandent une confirmation, puis les boutons disparaissent de la ligne traitée.

Les formulaires affichent les erreurs du serveur sans effacer les données saisies. Après un HTTP 202, l'application attend la lecture correspondante avant d'annoncer le résultat. Un bouton d'actualisation permet de relire les projections ; une bannière signale une indisponibilité réseau.

![Tableau de bord avec données de démonstration créées par les API](screenshots/dashboard.png)

Le menu devient un panneau mobile à 390 pixels de large. Les tableaux défilent dans leur conteneur, les formulaires restent utilisables, les dialogues gèrent le focus et la touche Échap. Le footer porte l'identité demandée : Aya Agrigah, Master SDIA.

![Version mobile de l'application](screenshots/mobile.png)

Le widget conversationnel occupe une page dédiée. Il affiche les lectures utilisées par l'assistant avec des libellés destinés au client, et rappelle l'absence d'actions de modification. Les réponses sont affichées comme du texte React ; aucun HTML du modèle n'est injecté dans la page.

## Q8. Docker, Compose et pipeline DevOps

Chaque service dispose d'un Dockerfile à plusieurs étapes. Maven compile le monorepo sous Java 17, avec un cache de dépendances partagé et verrouillé. Le JRE final lance le service avec un utilisateur non root. Une sonde Java interroge Actuator ; Nginx utilise sa propre sonde HTTP pour la SPA.

Compose démarre Axon, Config Server, Eureka, les services métier, le chatbot, la Gateway et Nginx sur le réseau `banking`. Les conditions `service_healthy` imposent l'ordre de disponibilité. Les ports hôte sont limités à `127.0.0.1`. Les événements Axon persistent dans des volumes ; les projections H2 se reconstruisent à partir de l'historique.

Le nom du nœud Axon et son hostname interne sont fixés à `axon-server`. Son hostname annoncé aux clients peut être `localhost` en développement local. Cette distinction évite de modifier l'identité persistée lors du passage entre les deux modes.

```bash
docker compose up -d --build --wait --wait-timeout 300
python outils/seed_demo.py
python outils/smoke.py --chat
```

Les enregistrements initiaux sont clairement préfixés DEMO et créés par les API. Le script peut être relancé sans dupliquer ces mêmes exemples. `Start-Local.ps1` et `Stop-Local.ps1` offrent un mode de développement Windows ; les journaux et PID restent dans `.run/`, exclu de Git.

GitHub Actions vérifie Maven, construit la SPA avec `npm ci`, conserve les rapports JUnit et construit les conteneurs. Un job de déploiement manuel appelle Compose sur un runner Linux auto-hébergé portant le label `banking`. Il nécessite la configuration du runner et du secret Gemini dans GitHub ; aucun hébergement distant n'est créé implicitement.

## Q9. Solution de sécurité proposée

Le POC n'active pas l'authentification. Le document `documentation/security.md` décrit la solution cible sans la présenter comme déjà déployée.

Keycloak fournit OAuth2/OIDC. La SPA utilise Authorization Code avec PKCE, sans secret client embarqué. La Gateway et les services métier valident les JWT : signature, émetteur, audience, expiration et rôles. `CUSTOMER` accède à ses objets ; `ADMIN` dispose uniquement des droits administratifs définis.

Le contrôle de propriété est indispensable. Le domaine réel doit ajouter `customerId` aux événements, aux projections et aux messages de lecture. Cet identifiant vient d'un jeton vérifié, jamais d'un champ que le client pourrait modifier. La vue commune de démonstration ne constitue donc pas une séparation multi-client.

Les communications externes utilisent HTTPS ; les échanges internes utilisent TLS/mTLS. Les services MCP restent sur le réseau interne et appliquent eux-mêmes l'identité et la propriété des données. Axon Server active TLS et un jeton d'application. Les interfaces d'administration sont isolées, la console H2 est désactivée et les secrets proviennent d'un gestionnaire dédié.

Redis et RequestRateLimiter limitent les appels par utilisateur, avec un budget supplémentaire pour Gemini. Il faut aussi prévoir des clés d'idempotence pour les créations de virements, une piste d'audit sans données sensibles et une politique de minimisation avant tout envoi au fournisseur de modèle.

## Validation et limites

<!-- validation:start -->
### Résultats de validation

Résultats collectés automatiquement le 2026-12-07T10:35:42.419437+00:00.

| Suite Maven | Cas | Échecs | Erreurs |
|---|---|---|---|
| BeneficiaryAggregateTest | 20 | 0 | 0 |
| BeneficiaryRestIntegrationTest | 3 | 0 | 0 |
| QuerySerializationTest | 2 | 0 | 0 |
| ChatServiceTest | 4 | 0 | 0 |
| GatewayRoutingTest | 3 | 0 | 0 |
| TransferAggregateTest | 38 | 0 | 0 |
| TransferRestIntegrationTest | 3 | 0 | 0 |

Total : **73 tests Maven réussis**, aucun test ignoré.

Les **37 vérifications HTTP/MCP/Gemini** et les **9 parcours du navigateur** ont réussi. Aucune erreur JavaScript non capturée.

| Conteneur | État | Santé |
|---|---|---|
| axon-server | running | healthy |
| service-beneficiaires | running | healthy |
| service-assistant | running | healthy |
| service-configuration | running | healthy |
| service-annuaire | running | healthy |
| frontend | running | healthy |
| service-passerelle | running | healthy |
| service-virements | running | healthy |

La compilation frontend de production et les sept images Docker ont été construites localement. Les rapports détaillés sont conservés dans `verification.json`, `browser-verification.json` et `validation-summary.json`.

GitHub Actions a également réussi les jobs backend, frontend et containers pour le commit 84cd5a7. [Exécution vérifiée du pipeline](https://github.com/aya005/Examen_Syst-mes_Distribu-s_Agentiques/actions/runs/47800713809).

Le job de déploiement distant nécessite un runner auto-hébergé et les secrets GitHub ; il est resté désactivé et ce déploiement distant n’est pas présenté comme vérifié.

![Synthèse factuelle des vérifications](screenshots/verification.png)

<!-- validation:end -->

Le POC ne gère pas un grand livre bancaire, la réservation de fonds, l'isolation multi-client, les clés d'idempotence des virements ou une disponibilité multi-nœud. Ces limites sont cohérentes avec les méthodes de simulation demandées et doivent être levées avant tout usage bancaire réel.

## Références techniques

- Spring AI, MCP Server et Client, branche 1.0 : https://docs.spring.io/spring-ai/reference/1.0/api/mcp/mcp-overview.html
- Spring AI, configuration des versions compatibles : https://docs.spring.io/spring-ai/reference/1.0/getting-started.html
- Spring AI, Google GenAI et signatures : https://docs.spring.io/spring-ai/reference/1.1/api/chat/google-genai-chat.html
- Google DeepMind, Gemini 3.5 Flash-Lite : https://deepmind.google/models/gemini/flash-lite/
- Axon Server, propriétés système : https://docs.axoniq.io/axon-server-reference/v2024.1/axon-server/administration/admin-configuration/configuration/
- Code source, commandes HTTP et contrats : dépôt GitHub indiqué en présentation.
