package ma.enset.transfer.mcp;

import ma.enset.api.*;
import org.axonframework.messaging.responsetypes.ResponseTypes;
import org.axonframework.queryhandling.QueryGateway;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.concurrent.TimeUnit;
import static ma.enset.api.BankingQueries.*;

@Service
public class TransferTools {
    private final QueryGateway queries;
    public TransferTools(QueryGateway queries) { this.queries = queries; }

    private List<TransferView> list(Object query) {
        return queries.query(query, ResponseTypes.instanceOf(TransferList.class)).orTimeout(10, TimeUnit.SECONDS).join().items();
    }
    @Tool(description = "Read-only: list all bank transfers with beneficiary IDs, amounts in DH, dates, type and current status")
    public List<TransferView> listTransfers() { return list(new GetAllTransfers()); }
    @Tool(description = "Read-only: list transfers with a specific status: PENDING, EXECUTED, REJECTED, or CANCELED")
    public List<TransferView> getTransfersByStatus(@ToolParam(description = "Transfer status, e.g. PENDING") TransferStatus status) {
        return list(new GetTransfersByStatus(status));
    }
    @Tool(description = "Read-only: list transfers addressed to one beneficiary")
    public List<TransferView> getTransfersByBeneficiary(@ToolParam(description = "Beneficiary UUID") String beneficiaryId) {
        return list(new GetTransfersByBeneficiary(beneficiaryId));
    }
    @Tool(description = "Read-only: retrieve one transfer by UUID; null means not found")
    public TransferView getTransferById(@ToolParam(description = "Transfer UUID") String id) {
        return queries.query(new GetTransferById(id), ResponseTypes.instanceOf(TransferView.class)).orTimeout(10, TimeUnit.SECONDS).join();
    }
}
