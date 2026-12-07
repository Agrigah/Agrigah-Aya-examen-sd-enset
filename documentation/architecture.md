# Q2 - Architecture technique

Auteur : Aya Agrigah, Master SDIA, ENSET, UH2C.

```mermaid
flowchart TB
    U[Client Web / mobile] --> UI[React + TypeScript]
    UI -->|HTTP /api| G[Gateway réactive :8888]
    G -->|lb| B[Bénéficiaires :8081]
    G -->|lb| T[Virements :8082]
    G -->|lb| C[Assistant :8083]
    B <-->|CQRS| A[(Axon Server :8124)]
    T <-->|CQRS| A
    B --> BP[(H2 bénéficiaires)]
    T --> TP[(H2 virements)]
    C -->|MCP lecture| B
    C -->|MCP lecture| T
    C -->|HTTPS| L[Google Gemini]
    E[Eureka :8761] -. découverte .-> G
    F[Config Server :9999] -. configuration .-> G
    F -. configuration .-> B
    F -. configuration .-> T
    F -. configuration .-> C
    R[depot-configuration/] --> F
```

Les agrégats valident les commandes puis publient leurs événements dans Axon Server. Leur état est reconstruit depuis ces événements. Les projections H2 sont alimentées par des processeurs d'événements et servent les requêtes Axon. Un HTTP 202 signifie que la commande a été acceptée ; le frontend attend ensuite la projection, car la lecture est éventuellement cohérente.

Les services n'échangent pas d'événements métier par HTTP. Le service de virements vérifie l'existence du bénéficiaire par le QueryGateway Axon. MCP utilise son propre transport HTTP/SSE pour les lectures de l'assistant, comme le prévoit le sujet. Aucun outil MCP de création ou de changement d'état n'est exposé.

Un identifiant de bénéficiaire est dérivé du RIB normalisé. La contrainte d'unicité du flux d'événements Axon constitue la protection définitive contre deux créations concurrentes du même RIB ; une recherche dans la projection ne suffirait pas.

Pour le POC, chaque source dispose d'un solde simulé déterministe. Ce contrôle ne constitue pas un grand livre bancaire : aucune réservation ni écriture de débit n'est effectuée. Une version réelle demanderait un agrégat de compte, une réservation et une saga de compensation.
