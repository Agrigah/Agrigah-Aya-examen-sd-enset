package ma.enset.beneficiary;

import ma.enset.api.BeneficiaryIds;
import ma.enset.api.PersonType;
import ma.enset.beneficiary.command.BeneficiaryAggregate;
import org.axonframework.test.aggregate.AggregateTestFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static ma.enset.beneficiary.command.BeneficiaryCommands.*;
import static ma.enset.beneficiary.command.BeneficiaryEvents.*;

class BeneficiaryAggregateTest {
    private AggregateTestFixture<BeneficiaryAggregate> fixture;
    static final String RIB = validRib("011", "780", "0000000000000001");

    @BeforeEach void setUp() { fixture = new AggregateTestFixture<>(BeneficiaryAggregate.class); }

    static String validRib(String bank, String branch, String account) {
        java.math.BigInteger value = new java.math.BigInteger(bank).multiply(java.math.BigInteger.valueOf(89))
                .add(new java.math.BigInteger(branch).multiply(java.math.BigInteger.valueOf(15)))
                .add(new java.math.BigInteger(account).multiply(java.math.BigInteger.valueOf(3)));
        return bank + branch + account + String.format("%02d", 97 - value.mod(java.math.BigInteger.valueOf(97)).intValue());
    }

    @Test void validCreationPublishesNormalizedEvent() {
        String id = BeneficiaryIds.fromRib(RIB);
        fixture.givenNoPriorActivity().when(new CreateBeneficiaryCommand(id, " Agrigah ", " Aya ", RIB, PersonType.PHYSICAL))
                .expectSuccessfulHandlerExecution().expectEvents(new BeneficiaryCreatedEvent(id, "Agrigah", "Aya", RIB, PersonType.PHYSICAL));
    }

    @ParameterizedTest @NullAndEmptySource @ValueSource(strings = {"123", "abcdefghijklmnopqrstuvwx", "011780000000000000000100", " 0117800000000000000001"})
    void rejectsMalformedRibOrInvalidKey(String rib) {
        fixture.givenNoPriorActivity().when(new CreateBeneficiaryCommand("id", "Agrigah", "Aya", rib, PersonType.PHYSICAL))
                .expectException(IllegalArgumentException.class).expectNoEvents();
    }

    @ParameterizedTest @NullAndEmptySource @ValueSource(strings = {" ", "\t"})
    void rejectsMissingLastName(String name) {
        fixture.givenNoPriorActivity().when(new CreateBeneficiaryCommand(BeneficiaryIds.fromRib(RIB), name, "Aya", RIB, PersonType.PHYSICAL))
                .expectException(IllegalArgumentException.class).expectNoEvents();
    }

    @ParameterizedTest @NullAndEmptySource @ValueSource(strings = {" "})
    void rejectsMissingFirstName(String name) {
        fixture.givenNoPriorActivity().when(new CreateBeneficiaryCommand(BeneficiaryIds.fromRib(RIB), "Agrigah", name, RIB, PersonType.LEGAL))
                .expectException(IllegalArgumentException.class).expectNoEvents();
    }

    @Test void requiresPersonType() {
        fixture.givenNoPriorActivity().when(new CreateBeneficiaryCommand(BeneficiaryIds.fromRib(RIB), "Agrigah", "Aya", RIB, null))
                .expectException(IllegalArgumentException.class).expectNoEvents();
    }

    @Test void preventsBypassingRibUniquenessWithRandomId() {
        fixture.givenNoPriorActivity().when(new CreateBeneficiaryCommand("arbitrary-id", "Agrigah", "Aya", RIB, PersonType.PHYSICAL))
                .expectException(IllegalArgumentException.class).expectNoEvents();
    }

    @Test void handlesLargeAccountWithoutLongOverflow() {
        String rib = validRib("999", "999", "9999999999999999");
        fixture.givenNoPriorActivity().when(new CreateBeneficiaryCommand(BeneficiaryIds.fromRib(rib), "Société", "Argan", rib, PersonType.LEGAL))
                .expectSuccessfulHandlerExecution().expectEvents(new BeneficiaryCreatedEvent(BeneficiaryIds.fromRib(rib), "Société", "Argan", rib, PersonType.LEGAL));
    }

    @Test void rejectsLastNameLongerThan100Characters() {
        fixture.givenNoPriorActivity().when(new CreateBeneficiaryCommand(BeneficiaryIds.fromRib(RIB), "A".repeat(101), "M", RIB, PersonType.PHYSICAL))
                .expectException(IllegalArgumentException.class).expectNoEvents();
    }

    @Test void rejectsFirstNameLongerThan100Characters() {
        fixture.givenNoPriorActivity().when(new CreateBeneficiaryCommand(BeneficiaryIds.fromRib(RIB), "A", "M".repeat(101), RIB, PersonType.PHYSICAL))
                .expectException(IllegalArgumentException.class).expectNoEvents();
    }

    @Test void acceptsNamesAtTheirLengthLimit() {
        fixture.givenNoPriorActivity().when(new CreateBeneficiaryCommand(BeneficiaryIds.fromRib(RIB), "A".repeat(100), "M".repeat(100), RIB, PersonType.PHYSICAL))
                .expectSuccessfulHandlerExecution();
    }
}
