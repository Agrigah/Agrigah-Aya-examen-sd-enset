package ma.enset.transfer.command;

import ma.enset.api.TransferStatus;
import ma.enset.api.TransferType;
import java.math.BigDecimal;
import java.time.Instant;

public final class TransferEvents {
    private TransferEvents() { }
    public record TransferCreatedEvent(String id, String beneficiaryId, String sourceRib, BigDecimal amount,
                                        String description, Instant date, TransferType type) { }
    public record TransferStatusChangedEvent(String id, TransferStatus status) { }
}
