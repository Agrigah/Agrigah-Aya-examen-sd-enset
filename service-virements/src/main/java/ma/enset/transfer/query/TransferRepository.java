package ma.enset.transfer.query;

import ma.enset.api.TransferStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface TransferRepository extends JpaRepository<TransferEntity, String> {
    List<TransferEntity> findByStatus(TransferStatus status);
    List<TransferEntity> findByBeneficiaryId(String beneficiaryId);
}
