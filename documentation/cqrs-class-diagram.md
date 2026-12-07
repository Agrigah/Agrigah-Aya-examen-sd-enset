# Q2 - Diagramme de classe global

```mermaid
classDiagram
    class BeneficiaryAggregate {
      -String id
      +create(CreateBeneficiaryCommand)
      -validateRib(String) boolean
      +on(BeneficiaryCreatedEvent)
    }
    class BeneficiaryView {
      +String id
      +String lastName
      +String firstName
      +String rib
      +PersonType personType
    }
    class TransferAggregate {
      -String id
      -TransferStatus status
      +create(CreateTransferCommand)
      +execute(ExecuteTransferCommand)
      +reject(RejectTransferCommand)
      +cancel(CancelTransferCommand)
      -verifyBalance(String, BigDecimal)
      -transition(TransferStatus)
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
    class BeneficiaryProjection {
      +on(BeneficiaryCreatedEvent)
      +handle(GetAllBeneficiaries)
      +handle(GetBeneficiaryById)
    }
    class TransferProjection {
      +on(TransferCreatedEvent)
      +on(TransferStatusChangedEvent)
      +handle(GetAllTransfers)
      +handle(GetTransferById)
      +handle(GetTransfersByStatus)
      +handle(GetTransfersByBeneficiary)
    }
    class BeneficiaryTools {
      +listBeneficiaries()
      +getBeneficiaryById(id)
    }
    class TransferTools {
      +listTransfers()
      +getTransfersByStatus(status)
      +getTransfersByBeneficiary(beneficiaryId)
      +getTransferById(id)
    }
    class ChatService {
      +reply(sessionId, message)
      +clear(sessionId)
    }
    BeneficiaryAggregate ..> BeneficiaryProjection : événement
    TransferAggregate ..> TransferProjection : événements
    BeneficiaryProjection --> BeneficiaryView : projette
    TransferProjection --> TransferView : projette
    TransferView "*" --> "1" BeneficiaryView : beneficiaryId
    BeneficiaryTools --> BeneficiaryProjection : QueryGateway
    TransferTools --> TransferProjection : QueryGateway
    ChatService ..> BeneficiaryTools : MCP lecture
    ChatService ..> TransferTools : MCP lecture
```

Les projections persistantes sont des entités JPA distinctes des agrégats. Le module `api-bancaire` partage uniquement les contrats de lecture et les énumérations, sans partager les bases H2 ni le comportement des agrégats.
