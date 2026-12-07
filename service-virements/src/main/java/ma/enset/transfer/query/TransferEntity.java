package ma.enset.transfer.query;

import jakarta.persistence.*;
import lombok.*;
import ma.enset.api.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "transfers", indexes = {@Index(name = "idx_transfer_status", columnList = "status"), @Index(name = "idx_transfer_beneficiary", columnList = "beneficiaryId")})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class TransferEntity {
    @Id private String id;
    @Column(nullable = false) private String beneficiaryId;
    @Column(nullable = false, length = 24) private String sourceRib;
    @Column(nullable = false, precision = 14, scale = 2) private BigDecimal amount;
    @Column(length = 280) private String description;
    @Column(nullable = false) private Instant date;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private TransferType type;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private TransferStatus status;
    public TransferView view() { return new TransferView(id, beneficiaryId, sourceRib, amount, description, date, type, status); }
}
