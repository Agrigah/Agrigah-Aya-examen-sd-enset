package ma.enset.api;

import java.math.BigDecimal;
import java.time.Instant;

public record TransferView(String id, String beneficiaryId, String sourceRib, BigDecimal amount,
                           String description, Instant date, TransferType type, TransferStatus status) { }
