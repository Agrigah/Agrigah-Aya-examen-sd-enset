package ma.enset.beneficiary.command;

import ma.enset.api.PersonType;

public final class BeneficiaryEvents {
    private BeneficiaryEvents() { }
    public record BeneficiaryCreatedEvent(String id, String lastName, String firstName,
                                          String rib, PersonType personType) { }
}
