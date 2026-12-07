package ma.enset.beneficiary.query;

import jakarta.persistence.*;
import lombok.*;
import ma.enset.api.BeneficiaryView;
import ma.enset.api.PersonType;

@Entity
@Table(name = "beneficiaries")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class BeneficiaryEntity {
    @Id private String id;
    @Column(nullable = false, length = 100) private String lastName;
    @Column(nullable = false, length = 100) private String firstName;
    @Column(nullable = false, unique = true, length = 24) private String rib;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private PersonType personType;

    public BeneficiaryView view() { return new BeneficiaryView(id, lastName, firstName, rib, personType); }
}
