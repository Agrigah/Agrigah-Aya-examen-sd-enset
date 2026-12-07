package ma.enset.transfer.command;

import ma.enset.api.TransferStatus;
import org.axonframework.commandhandling.CommandHandler;
import org.axonframework.eventsourcing.EventSourcingHandler;
import org.axonframework.modelling.command.AggregateIdentifier;
import org.axonframework.spring.stereotype.Aggregate;

import java.math.BigDecimal;

import static ma.enset.transfer.command.TransferCommands.*;
import static ma.enset.transfer.command.TransferEvents.*;
import static org.axonframework.modelling.command.AggregateLifecycle.apply;

@Aggregate
public class TransferAggregate {
    @AggregateIdentifier private String id;
    private TransferStatus status;

    protected TransferAggregate() { }

    @CommandHandler
    public TransferAggregate(CreateTransferCommand command) {
        if (command.id() == null || command.id().isBlank()) throw new IllegalArgumentException("Transfer ID is required");
        if (command.beneficiaryId() == null || command.beneficiaryId().isBlank()) throw new IllegalArgumentException("Beneficiary ID is required");
        if (command.sourceRib() == null || !command.sourceRib().matches("[0-9]{24}")) throw new IllegalArgumentException("Invalid source RIB: expected 24 digits");
        if (command.amount() == null || command.amount().compareTo(new BigDecimal("100")) <= 0) {
            throw new IllegalArgumentException("Amount must be strictly greater than 100 DH");
        }
        if (command.amount().stripTrailingZeros().scale() > 2 || command.amount().precision() - command.amount().scale() > 12) {
            throw new IllegalArgumentException("Amount must have at most 12 integer digits and two decimal places");
        }
        if (!verifyBalance(command.sourceRib(), command.amount())) throw new IllegalArgumentException("Insufficient source account balance");
        if (command.type() == null || command.date() == null) throw new IllegalArgumentException("Transfer type and date are required");
        if (command.description() != null && command.description().length() > 280) throw new IllegalArgumentException("Description must have at most 280 characters");
        apply(new TransferCreatedEvent(command.id(), command.beneficiaryId(), command.sourceRib(), command.amount().setScale(2),
                command.description() == null ? "" : command.description().trim(), command.date(), command.type()));
    }

    /** Fake bank REST response: account suffix 1 -> 50,000; 2 -> 500; 3 -> 100; otherwise 10,000 DH. */
    private boolean verifyBalance(String sourceRib, BigDecimal amount) {
        BigDecimal balance = switch (sourceRib.charAt(21)) {
            case '1' -> new BigDecimal("50000.00");
            case '2' -> new BigDecimal("500.00");
            case '3' -> new BigDecimal("100.00");
            default -> new BigDecimal("10000.00");
        };
        return balance.compareTo(amount) >= 0;
    }

    @CommandHandler public void handle(ExecuteTransferCommand command) { transition(TransferStatus.EXECUTED); }
    @CommandHandler public void handle(RejectTransferCommand command) { transition(TransferStatus.REJECTED); }
    @CommandHandler public void handle(CancelTransferCommand command) { transition(TransferStatus.CANCELED); }

    private void transition(TransferStatus target) {
        if (status != TransferStatus.PENDING) throw new IllegalStateException("Transfer is terminal (" + status + "); PENDING required for " + target);
        apply(new TransferStatusChangedEvent(id, target));
    }

    @EventSourcingHandler public void on(TransferCreatedEvent event) { id = event.id(); status = TransferStatus.PENDING; }
    @EventSourcingHandler public void on(TransferStatusChangedEvent event) { status = event.status(); }
}
