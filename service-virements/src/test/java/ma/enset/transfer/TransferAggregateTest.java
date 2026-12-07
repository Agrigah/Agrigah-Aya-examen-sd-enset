package ma.enset.transfer;

import ma.enset.api.TransferStatus;
import ma.enset.api.TransferType;
import ma.enset.transfer.command.TransferAggregate;
import org.axonframework.test.aggregate.AggregateTestFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.stream.Stream;

import static ma.enset.transfer.command.TransferCommands.*;
import static ma.enset.transfer.command.TransferEvents.*;

class TransferAggregateTest {
    private AggregateTestFixture<TransferAggregate> fixture;
    private static final Instant DATE = Instant.parse("2026-12-07T09:00:00Z");
    private static final String SOURCE = "011780000000000000000125";
    @BeforeEach void setUp() { fixture = new AggregateTestFixture<>(TransferAggregate.class); }

    private CreateTransferCommand command(String amount, String source) {
        return new CreateTransferCommand("t1", "b1", source, amount == null ? null : new BigDecimal(amount), "Facture", DATE, TransferType.NORMAL);
    }
    private TransferCreatedEvent created() { return new TransferCreatedEvent("t1", "b1", SOURCE, new BigDecimal("250.00"), "Facture", DATE, TransferType.NORMAL); }

    @Test void createsPendingTransfer() {
        fixture.givenNoPriorActivity().when(command("250", SOURCE)).expectSuccessfulHandlerExecution().expectEvents(created())
                .expectState(a -> org.assertj.core.api.Assertions.assertThat(org.springframework.test.util.ReflectionTestUtils.getField(a, "status")).isEqualTo(TransferStatus.PENDING));
    }
    @ParameterizedTest @NullSource @ValueSource(strings = {"-1", "0", "99.99", "100", "100.00"})
    void amountMustBeStrictlyGreaterThan100(String amount) {
        fixture.givenNoPriorActivity().when(command(amount, SOURCE)).expectException(IllegalArgumentException.class).expectNoEvents();
    }
    @Test void smallestValidAmountIsAccepted() {
        fixture.givenNoPriorActivity().when(command("100.01", SOURCE)).expectSuccessfulHandlerExecution();
    }
    @Test void rejectsExcessivePrecision() {
        fixture.givenNoPriorActivity().when(command("100.001", SOURCE)).expectException(IllegalArgumentException.class).expectNoEvents();
    }
    @Test void rejectsInsufficientBalance() {
        fixture.givenNoPriorActivity().when(command("500.01", "011780000000000000000222")).expectException(IllegalArgumentException.class).expectNoEvents();
    }
    @Test void acceptsExactAvailableBalance() {
        fixture.givenNoPriorActivity().when(command("500", "011780000000000000000222")).expectSuccessfulHandlerExecution();
    }
    @Test void rejectsAmountAboveLargeAccountBalance() {
        fixture.givenNoPriorActivity().when(command("50000.01", SOURCE)).expectException(IllegalArgumentException.class).expectNoEvents();
    }
    @Test void accountWith100CannotMakeAnyValidTransfer() {
        fixture.givenNoPriorActivity().when(command("100.01", "011780000000000000000319")).expectException(IllegalArgumentException.class).expectNoEvents();
    }
    @ParameterizedTest @NullAndEmptySource @ValueSource(strings = {"123", "abcdefghijklmnopqrstuvwx"})
    void rejectsMalformedSourceRib(String source) {
        fixture.givenNoPriorActivity().when(command("250", source)).expectException(IllegalArgumentException.class).expectNoEvents();
    }

    static Stream<Arguments> allowed() {
        return Stream.of(Arguments.of(new ExecuteTransferCommand("t1"), TransferStatus.EXECUTED),
                Arguments.of(new RejectTransferCommand("t1"), TransferStatus.REJECTED),
                Arguments.of(new CancelTransferCommand("t1"), TransferStatus.CANCELED));
    }
    @ParameterizedTest @MethodSource("allowed")
    void pendingAllowsExactlyThreeTransitions(Object command, TransferStatus target) {
        fixture.given(created()).when(command).expectSuccessfulHandlerExecution().expectEvents(new TransferStatusChangedEvent("t1", target));
    }
    static Stream<Arguments> forbidden() {
        return Stream.of(TransferStatus.EXECUTED, TransferStatus.REJECTED, TransferStatus.CANCELED)
                .flatMap(state -> Stream.of(new ExecuteTransferCommand("t1"), new RejectTransferCommand("t1"), new CancelTransferCommand("t1"))
                        .map(command -> Arguments.of(state, command)));
    }
    @ParameterizedTest @MethodSource("forbidden")
    void allNineTerminalTransitionsAreForbidden(TransferStatus state, Object command) {
        fixture.given(created(), new TransferStatusChangedEvent("t1", state)).when(command)
                .expectException(IllegalStateException.class).expectNoEvents();
    }
    @Test void requiresBeneficiary() {
        fixture.givenNoPriorActivity().when(new CreateTransferCommand("t1", " ", SOURCE, new BigDecimal("250"), "", DATE, TransferType.NORMAL))
                .expectException(IllegalArgumentException.class).expectNoEvents();
    }
    @Test void requiresTransferType() {
        fixture.givenNoPriorActivity().when(new CreateTransferCommand("t1", "b1", SOURCE, new BigDecimal("250"), "", DATE, null))
                .expectException(IllegalArgumentException.class).expectNoEvents();
    }

    @Test void requiresTransferId() {
        fixture.givenNoPriorActivity().when(new CreateTransferCommand("", "b1", SOURCE, new BigDecimal("250"), "", DATE, TransferType.NORMAL))
                .expectException(IllegalArgumentException.class).expectNoEvents();
    }
    @Test void requiresCreationDate() {
        fixture.givenNoPriorActivity().when(new CreateTransferCommand("t1", "b1", SOURCE, new BigDecimal("250"), "", null, TransferType.NORMAL))
                .expectException(IllegalArgumentException.class).expectNoEvents();
    }
    @Test void rejectsDescriptionAbove280Characters() {
        fixture.givenNoPriorActivity().when(new CreateTransferCommand("t1", "b1", SOURCE, new BigDecimal("250"), "x".repeat(281), DATE, TransferType.NORMAL))
                .expectException(IllegalArgumentException.class).expectNoEvents();
    }
    @Test void normalizesAbsentDescriptionToEmptyText() {
        fixture.givenNoPriorActivity().when(new CreateTransferCommand("t1", "b1", SOURCE, new BigDecimal("250"), null, DATE, TransferType.NORMAL))
                .expectSuccessfulHandlerExecution().expectEvents(new TransferCreatedEvent("t1", "b1", SOURCE, new BigDecimal("250.00"), "", DATE, TransferType.NORMAL));
    }
    @Test void rejectsMoreThan12IntegerDigitsBeforeCheckingBalance() {
        fixture.givenNoPriorActivity().when(command("1000000000000.00", SOURCE)).expectException(IllegalArgumentException.class)
                .expectExceptionMessage("Amount must have at most 12 integer digits and two decimal places").expectNoEvents();
    }
    @Test void acceptsExactDefaultBalance() {
        fixture.givenNoPriorActivity().when(command("10000.00", "011780000000000000000416")).expectSuccessfulHandlerExecution();
    }
    @Test void rejectsAmountAboveDefaultBalance() {
        fixture.givenNoPriorActivity().when(command("10000.01", "011780000000000000000416")).expectException(IllegalArgumentException.class).expectNoEvents();
    }
}
