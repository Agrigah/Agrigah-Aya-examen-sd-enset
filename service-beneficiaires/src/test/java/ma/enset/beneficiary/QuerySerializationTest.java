package ma.enset.beneficiary;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.enset.api.*;
import org.axonframework.messaging.responsetypes.ResponseTypes;
import org.axonframework.serialization.json.JacksonSerializer;
import org.axonframework.queryhandling.GenericQueryMessage;
import org.axonframework.queryhandling.SimpleQueryBus;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

/** A regression for the real Axon Server boundary, which an in-process query bus does not exercise. */
class QuerySerializationTest {
    final JacksonSerializer serializer = JacksonSerializer.builder().objectMapper(new ObjectMapper().findAndRegisterModules()).build();

    @Test void beneficiaryCollectionRetainsItsItemTypeAfterWireRoundTrip() {
        var beneficiary = new BeneficiaryView("b1", "Agrigah", "Aya", "011780000000000000000125", PersonType.PHYSICAL);
        var bus = SimpleQueryBus.builder().build();
        bus.subscribe(BankingQueries.GetAllBeneficiaries.class.getName(), BeneficiaryList.class, query -> new BeneficiaryList(List.of(beneficiary)));
        var serverResponse = bus.query(new GenericQueryMessage<>(new BankingQueries.GetAllBeneficiaries(), ResponseTypes.instanceOf(BeneficiaryList.class))).join();
        Object restored = serializer.deserialize(serializer.serialize(serverResponse.getPayload(), byte[].class));
        assertThat(ResponseTypes.instanceOf(BeneficiaryList.class).convert(restored).items()).containsExactly(beneficiary);
    }
    @Test void transferCollectionRetainsMoneyDateAndEnumsAfterWireRoundTrip() {
        var transfer = new TransferView("t1", "b1", "011780000000000000000125", new BigDecimal("250.00"), "Test", Instant.parse("2026-12-07T09:00:00Z"), TransferType.INSTANT, TransferStatus.PENDING);
        var bus = SimpleQueryBus.builder().build();
        bus.subscribe(BankingQueries.GetAllTransfers.class.getName(), TransferList.class, query -> new TransferList(List.of(transfer)));
        var serverResponse = bus.query(new GenericQueryMessage<>(new BankingQueries.GetAllTransfers(), ResponseTypes.instanceOf(TransferList.class))).join();
        Object restored = serializer.deserialize(serializer.serialize(serverResponse.getPayload(), byte[].class));
        assertThat(ResponseTypes.instanceOf(TransferList.class).convert(restored).items()).containsExactly(transfer);
    }
}
