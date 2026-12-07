package ma.enset.transfer;

import ma.enset.api.*;
import org.axonframework.queryhandling.QueryHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;

import java.util.Map;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.config.import=", "spring.cloud.config.enabled=false", "eureka.client.enabled=false",
        "axon.axonserver.enabled=false", "spring.ai.mcp.server.enabled=false",
        "axon.eventhandling.processors.transfer-projection.mode=subscribing"})
class TransferRestIntegrationTest {
    @Autowired TestRestTemplate http;

    @TestConfiguration
    static class Queries {
        @Bean BeneficiaryReadHandler beneficiaryReadHandler() { return new BeneficiaryReadHandler(); }
    }
    static class BeneficiaryReadHandler {
        @QueryHandler public BeneficiaryView handle(BankingQueries.GetBeneficiaryById query) {
            return query.id().equals("b1") ? new BeneficiaryView("b1", "Agrigah", "Aya", "011780000000000000000125", PersonType.PHYSICAL) : null;
        }
    }

    private Map<String, Object> body(String amount, String source, String beneficiary) {
        return Map.of("beneficiaryId", beneficiary, "sourceRib", source, "amount", amount, "description", "Test API", "type", "NORMAL");
    }

    @Test void creationProjectionFilterAndExecutionWorkThroughHttp() {
        var created = http.postForEntity("/api/transfers", body("250.00", "011780000000000000000125", "b1"), Map.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        String id = (String) created.getBody().get("id");
        await().atMost(ofSeconds(5)).untilAsserted(() -> assertThat(http.getForObject("/api/transfers/" + id, TransferView.class).status()).isEqualTo(TransferStatus.PENDING));
        assertThat(http.getForObject("/api/transfers?status=PENDING&beneficiaryId=b1", TransferView[].class)).extracting(TransferView::id).contains(id);
        assertThat(http.postForEntity("/api/transfers/" + id + "/execute", null, String.class).getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        await().atMost(ofSeconds(5)).untilAsserted(() -> assertThat(http.getForObject("/api/transfers/" + id, TransferView.class).status()).isEqualTo(TransferStatus.EXECUTED));
        assertThat(http.postForEntity("/api/transfers/" + id + "/cancel", null, String.class).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test void validatesAmountBalanceAndBeneficiary() {
        assertThat(http.postForEntity("/api/transfers", body("100", "011780000000000000000125", "b1"), String.class).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        var balance = http.postForEntity("/api/transfers", body("500.01", "011780000000000000000222", "b1"), String.class);
        assertThat(balance.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(balance.getBody()).contains("Insufficient");
        assertThat(http.postForEntity("/api/transfers", body("250", "011780000000000000000125", "missing"), String.class).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test void missingTransferAndInvalidStatusAreHandled() {
        assertThat(http.getForEntity("/api/transfers/missing", String.class).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(http.getForEntity("/api/transfers?status=INVALID", String.class).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(http.postForEntity("/api/transfers/missing/execute", null, String.class).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }
}
