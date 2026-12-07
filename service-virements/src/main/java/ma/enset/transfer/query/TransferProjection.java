package ma.enset.transfer.query;

import ma.enset.api.*;
import org.axonframework.config.ProcessingGroup;
import org.axonframework.eventhandling.EventHandler;
import org.axonframework.queryhandling.QueryHandler;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.util.Comparator;
import java.util.List;

import static ma.enset.api.BankingQueries.*;
import static ma.enset.transfer.command.TransferEvents.*;

@Component
@ProcessingGroup("transfer-projection")
@Transactional
public class TransferProjection {
    private final TransferRepository repository;
    public TransferProjection(TransferRepository repository) { this.repository = repository; }

    @EventHandler public void on(TransferCreatedEvent event) {
        repository.save(new TransferEntity(event.id(), event.beneficiaryId(), event.sourceRib(), event.amount(), event.description(), event.date(), event.type(), TransferStatus.PENDING));
    }
    @EventHandler public void on(TransferStatusChangedEvent event) {
        TransferEntity transfer = repository.findById(event.id()).orElseThrow(() -> new IllegalStateException("Missing transfer projection " + event.id()));
        transfer.setStatus(event.status());
        repository.save(transfer);
    }

    private TransferList views(List<TransferEntity> entities) {
        return new TransferList(entities.stream().map(TransferEntity::view).sorted(Comparator.comparing(TransferView::date).reversed().thenComparing(TransferView::id)).toList());
    }
    @QueryHandler @Transactional(readOnly = true)
    public TransferList handle(GetAllTransfers query) { return views(repository.findAll()); }
    @QueryHandler @Transactional(readOnly = true)
    public TransferView handle(GetTransferById query) { return repository.findById(query.id()).map(TransferEntity::view).orElse(null); }
    @QueryHandler @Transactional(readOnly = true)
    public TransferList handle(GetTransfersByStatus query) { return views(repository.findByStatus(query.status())); }
    @QueryHandler @Transactional(readOnly = true)
    public TransferList handle(GetTransfersByBeneficiary query) { return views(repository.findByBeneficiaryId(query.beneficiaryId())); }
}
