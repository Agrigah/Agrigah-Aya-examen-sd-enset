# Q2 - Diagramme de classe global du domaine

```mermaid
classDiagram
    class BeneficiaryView {
      +String id
      +String lastName
      +String firstName
      +String rib
      +PersonType personType
    }
    class TransferView {
      +String id
      +String beneficiaryId
      +String sourceRib
      +BigDecimal amount
      +String description
      +Instant date
      +TransferType type
      +TransferStatus status
    }
    class PersonType {
      <<enumeration>>
      PHYSICAL
      LEGAL
    }
    class TransferType {
      <<enumeration>>
      NORMAL
      INSTANT
    }
    class TransferStatus {
      <<enumeration>>
      PENDING
      EXECUTED
      REJECTED
      CANCELED
    }
    TransferView "*" --> "1" BeneficiaryView : beneficiaryId
    BeneficiaryView --> PersonType
    TransferView --> TransferType
    TransferView --> TransferStatus
```

Les classes du diagramme sont les contrats Java partagés dans `api-bancaire`. Chaque service possède sa propre entité JPA de projection et son agrégat Axon. Les événements et les commandes restent dans les modules métier. Le diagramme technique complémentaire est dans `cqrs-class-diagram.md`.
