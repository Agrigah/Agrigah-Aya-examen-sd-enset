package ma.enset.beneficiary;

import ma.enset.api.BeneficiaryView;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static java.time.Duration.ofSeconds;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.config.import=", "spring.cloud.config.enabled=false", "eureka.client.enabled=false",
        "axon.axonserver.enabled=false", "spring.ai.mcp.server.enabled=false",
        "axon.eventhandling.processors.beneficiary-projection.mode=subscribing"})
class BeneficiaryRestIntegrationTest {
    @Autowired TestRestTemplate http;

    @Test void createsProjectsQueriesAndRejectsDuplicate() {
        String rib = BeneficiaryAggregateTest.RIB;
        Map<String, Object> body = Map.of("lastName", "Agrigah", "firstName", "Aya", "rib", rib, "personType", "PHYSICAL");
        var created = http.postForEntity("/api/beneficiaries", body, Map.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        String location = created.getHeaders().getLocation().toString();
        await().atMost(ofSeconds(5)).untilAsserted(() -> {
            var result = http.getForEntity(location, BeneficiaryView.class);
            assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(result.getBody().rib()).isEqualTo(rib);
        });
        assertThat(http.postForEntity("/api/beneficiaries", body, String.class).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(http.getForEntity("/api/beneficiaries?personType=PHYSICAL", BeneficiaryView[].class).getBody()).hasSize(1);
    }

    @Test void invalidKeyAndMalformedJsonReturn400() {
        var result = http.postForEntity("/api/beneficiaries", Map.of("lastName", "A", "firstName", "M", "rib", "011780000000000000000100", "personType", "PHYSICAL"), String.class);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(result.getBody()).contains("Invalid Moroccan RIB");
        assertThat(http.postForEntity("/api/beneficiaries", Map.of("lastName", ""), String.class).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test void unknownBeneficiaryReturns404() {
        assertThat(http.getForEntity("/api/beneficiaries/missing", String.class).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }
}
