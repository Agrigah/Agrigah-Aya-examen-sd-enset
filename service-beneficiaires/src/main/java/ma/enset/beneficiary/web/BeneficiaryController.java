package ma.enset.beneficiary.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import ma.enset.api.*;
import org.axonframework.commandhandling.gateway.CommandGateway;
import org.axonframework.messaging.responsetypes.ResponseTypes;
import org.axonframework.queryhandling.QueryGateway;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static ma.enset.api.BankingQueries.*;
import static ma.enset.beneficiary.command.BeneficiaryCommands.*;

@RestController
@RequestMapping("/api/beneficiaries")
public class BeneficiaryController {
    private final CommandGateway commands;
    private final QueryGateway queries;
    public BeneficiaryController(CommandGateway commands, QueryGateway queries) { this.commands = commands; this.queries = queries; }

    public record CreateBeneficiaryRequest(@NotBlank @Size(max = 100) String lastName,
                                            @NotBlank @Size(max = 100) String firstName,
                                            @NotNull @Pattern(regexp = "[0-9]{24}") String rib,
                                            @NotNull PersonType personType) { }
    public record CommandReceipt(String id) { }

    @PostMapping
    public CompletableFuture<ResponseEntity<CommandReceipt>> create(@Valid @RequestBody CreateBeneficiaryRequest request) {
        String id = BeneficiaryIds.fromRib(request.rib());
        return queries.query(new GetBeneficiaryById(id), ResponseTypes.instanceOf(BeneficiaryView.class))
                .thenCompose(existing -> {
                    if (existing != null) throw new IllegalStateException("A beneficiary with this RIB already exists");
                    return commands.send(new CreateBeneficiaryCommand(id, request.lastName(), request.firstName(), request.rib(), request.personType()));
                }).thenApply(result -> ResponseEntity.accepted().location(URI.create("/api/beneficiaries/" + id)).body(new CommandReceipt(id)));
    }

    @GetMapping
    public CompletableFuture<List<BeneficiaryView>> all(@RequestParam(required = false) PersonType personType) {
        return queries.query(new GetAllBeneficiaries(), ResponseTypes.instanceOf(BeneficiaryList.class))
                .thenApply(result -> result.items().stream().filter(b -> personType == null || b.personType() == personType).toList());
    }

    @GetMapping("/{id}")
    public CompletableFuture<ResponseEntity<BeneficiaryView>> byId(@PathVariable String id) {
        return queries.query(new GetBeneficiaryById(id), ResponseTypes.instanceOf(BeneficiaryView.class))
                .thenApply(value -> value == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(value));
    }
}
