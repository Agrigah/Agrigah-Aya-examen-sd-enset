package ma.enset.beneficiary.query;

import ma.enset.api.BeneficiaryView;
import ma.enset.api.BeneficiaryList;
import org.axonframework.config.ProcessingGroup;
import org.axonframework.eventhandling.EventHandler;
import org.axonframework.queryhandling.QueryHandler;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;

import static ma.enset.api.BankingQueries.*;
import static ma.enset.beneficiary.command.BeneficiaryEvents.*;

@Component
@ProcessingGroup("beneficiary-projection")
@Transactional
public class BeneficiaryProjection {
    private final BeneficiaryRepository repository;
    public BeneficiaryProjection(BeneficiaryRepository repository) { this.repository = repository; }

    @EventHandler
    public void on(BeneficiaryCreatedEvent event) {
        repository.save(new BeneficiaryEntity(event.id(), event.lastName(), event.firstName(), event.rib(), event.personType()));
    }

    @QueryHandler
    @Transactional(readOnly = true)
    public BeneficiaryList handle(GetAllBeneficiaries query) {
        return new BeneficiaryList(repository.findAll().stream().map(BeneficiaryEntity::view)
                .sorted(Comparator.comparing(BeneficiaryView::lastName).thenComparing(BeneficiaryView::firstName)).toList());
    }

    @QueryHandler
    @Transactional(readOnly = true)
    public BeneficiaryView handle(GetBeneficiaryById query) {
        return repository.findById(query.id()).map(BeneficiaryEntity::view).orElse(null);
    }
}
