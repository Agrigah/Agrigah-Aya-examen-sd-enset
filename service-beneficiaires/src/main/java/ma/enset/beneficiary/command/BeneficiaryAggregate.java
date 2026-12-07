package ma.enset.beneficiary.command;

import ma.enset.api.BeneficiaryIds;
import org.axonframework.commandhandling.CommandHandler;
import org.axonframework.eventsourcing.EventSourcingHandler;
import org.axonframework.modelling.command.AggregateIdentifier;
import org.axonframework.spring.stereotype.Aggregate;

import java.math.BigInteger;

import static ma.enset.beneficiary.command.BeneficiaryCommands.*;
import static ma.enset.beneficiary.command.BeneficiaryEvents.*;
import static org.axonframework.modelling.command.AggregateLifecycle.apply;

@Aggregate
public class BeneficiaryAggregate {
    @AggregateIdentifier
    private String id;

    protected BeneficiaryAggregate() { }

    @CommandHandler
    public BeneficiaryAggregate(CreateBeneficiaryCommand command) {
        requireName(command.lastName(), "Last name");
        requireName(command.firstName(), "First name");
        if (command.personType() == null) throw new IllegalArgumentException("Person type is required");
        if (!validateRib(command.rib())) throw new IllegalArgumentException("Invalid Moroccan RIB: expected 24 digits and a valid check key");
        if (!BeneficiaryIds.fromRib(command.rib()).equals(command.id())) {
            throw new IllegalArgumentException("Beneficiary ID must be derived from its RIB");
        }
        apply(new BeneficiaryCreatedEvent(command.id(), command.lastName().trim(), command.firstName().trim(),
                command.rib(), command.personType()));
    }

    private void requireName(String name, String field) {
        if (name == null || name.isBlank() || name.trim().length() > 100) {
            throw new IllegalArgumentException(field + " is required and must have at most 100 characters");
        }
    }

    /** Deterministic stand-in for a remote bank RIB validation REST service. */
    private boolean validateRib(String rib) {
        if (rib == null || !rib.matches("[0-9]{24}")) return false;
        BigInteger bank = new BigInteger(rib.substring(0, 3));
        BigInteger branch = new BigInteger(rib.substring(3, 6));
        BigInteger account = new BigInteger(rib.substring(6, 22));
        int expectedKey = 97 - bank.multiply(BigInteger.valueOf(89))
                .add(branch.multiply(BigInteger.valueOf(15)))
                .add(account.multiply(BigInteger.valueOf(3))).mod(BigInteger.valueOf(97)).intValue();
        return Integer.parseInt(rib.substring(22)) == expectedKey;
    }

    @EventSourcingHandler
    public void on(BeneficiaryCreatedEvent event) { id = event.id(); }
}
