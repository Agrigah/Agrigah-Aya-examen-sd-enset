package ma.enset.beneficiary.mcp;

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
public class BeneficiaryTools {
    private final QueryGateway queries;
    public BeneficiaryTools(QueryGateway queries) { this.queries = queries; }

    @Tool(description = "Read-only: list bank beneficiaries, optionally filtered by PHYSICAL or LEGAL person type")
    public List<BeneficiaryView> listBeneficiaries(@ToolParam(description = "PHYSICAL, LEGAL, or omit to list everyone", required = false) PersonType personType) {
        return queries.query(new GetAllBeneficiaries(), ResponseTypes.instanceOf(BeneficiaryList.class))
                .orTimeout(10, TimeUnit.SECONDS).join().items().stream().filter(b -> personType == null || b.personType() == personType).toList();
    }
    @Tool(description = "Read-only: get one beneficiary by its exact UUID; null means not found")
    public BeneficiaryView getBeneficiaryById(@ToolParam(description = "Beneficiary UUID") String id) {
        return queries.query(new GetBeneficiaryById(id), ResponseTypes.instanceOf(BeneficiaryView.class)).orTimeout(10, TimeUnit.SECONDS).join();
    }
}
