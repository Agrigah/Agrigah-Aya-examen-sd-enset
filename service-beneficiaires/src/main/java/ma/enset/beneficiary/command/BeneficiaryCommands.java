package ma.enset.beneficiary.command;

import ma.enset.api.PersonType;
import org.axonframework.modelling.command.TargetAggregateIdentifier;

public final class BeneficiaryCommands {
    private BeneficiaryCommands() { }
    public record CreateBeneficiaryCommand(@TargetAggregateIdentifier String id, String lastName,
                                            String firstName, String rib, PersonType personType) { }
}
