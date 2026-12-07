package ma.enset.transfer.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import ma.enset.api.*;
import org.axonframework.commandhandling.gateway.CommandGateway;
import org.axonframework.messaging.responsetypes.ResponseTypes;
import org.axonframework.queryhandling.QueryGateway;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static ma.enset.api.BankingQueries.*;
import static ma.enset.transfer.command.TransferCommands.*;

@RestController
@RequestMapping("/api/transfers")
public class TransferController {
    private final CommandGateway commands;
    private final QueryGateway queries;
    public TransferController(CommandGateway commands, QueryGateway queries) { this.commands = commands; this.queries = queries; }

    public record CreateTransferRequest(@NotBlank String beneficiaryId,
                                         @NotNull @Pattern(regexp = "[0-9]{24}") String sourceRib,
                                         @NotNull @DecimalMin(value = "100", inclusive = false) @Digits(integer = 12, fraction = 2) BigDecimal amount,
                                         @Size(max = 280) String description, @NotNull TransferType type) { }
    public record CommandReceipt(String id) { }

    @PostMapping
    public CompletableFuture<ResponseEntity<CommandReceipt>> create(@Valid @RequestBody CreateTransferRequest request) {
        String id = UUID.randomUUID().toString();
        return queries.query(new GetBeneficiaryById(request.beneficiaryId()), ResponseTypes.instanceOf(BeneficiaryView.class))
                .thenCompose(beneficiary -> {
                    if (beneficiary == null) throw new IllegalArgumentException("Beneficiary does not exist");
                    return commands.send(new CreateTransferCommand(id, request.beneficiaryId(), request.sourceRib(), request.amount(), request.description(), Instant.now(), request.type()));
                }).thenApply(result -> ResponseEntity.accepted().location(URI.create("/api/transfers/" + id)).body(new CommandReceipt(id)));
    }

    @GetMapping
    public CompletableFuture<List<TransferView>> all(@RequestParam(required = false) TransferStatus status,
                                                    @RequestParam(required = false) String beneficiaryId) {
        Object query = beneficiaryId != null ? new GetTransfersByBeneficiary(beneficiaryId)
                : status != null ? new GetTransfersByStatus(status) : new GetAllTransfers();
        return queries.query(query, ResponseTypes.instanceOf(TransferList.class))
                .thenApply(result -> result.items().stream().filter(t -> status == null || t.status() == status).toList());
    }

    @GetMapping("/{id}")
    public CompletableFuture<ResponseEntity<TransferView>> byId(@PathVariable String id) {
        return queries.query(new GetTransferById(id), ResponseTypes.instanceOf(TransferView.class))
                .thenApply(value -> value == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(value));
    }

    @PostMapping("/{id}/execute") public CompletableFuture<ResponseEntity<CommandReceipt>> execute(@PathVariable String id) { return change(id, new ExecuteTransferCommand(id)); }
    @PostMapping("/{id}/reject") public CompletableFuture<ResponseEntity<CommandReceipt>> reject(@PathVariable String id) { return change(id, new RejectTransferCommand(id)); }
    @PostMapping("/{id}/cancel") public CompletableFuture<ResponseEntity<CommandReceipt>> cancel(@PathVariable String id) { return change(id, new CancelTransferCommand(id)); }

    private CompletableFuture<ResponseEntity<CommandReceipt>> change(String id, Object command) {
        return commands.send(command).thenApply(result -> ResponseEntity.accepted().body(new CommandReceipt(id)));
    }
}
