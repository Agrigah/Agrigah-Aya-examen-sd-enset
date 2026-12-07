package ma.enset.api;

/** Shared messages: the query bus routes them through Axon Server, never HTTP between business services. */
public final class BankingQueries {
    private BankingQueries() { }
    public record GetAllBeneficiaries() { }
    public record GetBeneficiaryById(String id) { }
    public record GetAllTransfers() { }
    public record GetTransferById(String id) { }
    public record GetTransfersByStatus(TransferStatus status) { }
    public record GetTransfersByBeneficiary(String beneficiaryId) { }
}
