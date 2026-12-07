package ma.enset.transfer.command;

import ma.enset.api.TransferType;
import org.axonframework.modelling.command.TargetAggregateIdentifier;
import java.math.BigDecimal;
import java.time.Instant;

public final class TransferCommands {
    private TransferCommands() { }
    public record CreateTransferCommand(@TargetAggregateIdentifier String id, String beneficiaryId, String sourceRib,
                                         BigDecimal amount, String description, Instant date, TransferType type) { }
    public record ExecuteTransferCommand(@TargetAggregateIdentifier String id) { }
    public record RejectTransferCommand(@TargetAggregateIdentifier String id) { }
    public record CancelTransferCommand(@TargetAggregateIdentifier String id) { }
}
