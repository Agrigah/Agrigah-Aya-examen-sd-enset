package ma.enset.api;

import java.util.List;

/** A concrete response envelope preserves generic item types on Axon's Jackson wire boundary. */
public record BeneficiaryList(List<BeneficiaryView> items) { }
