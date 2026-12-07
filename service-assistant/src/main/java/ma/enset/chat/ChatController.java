package ma.enset.chat;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@RestController
@RequestMapping("/chat")
public class ChatController {
    private final ChatService service;
    private final String apiKey;
    public ChatController(ChatService service, @Value("${spring.ai.google.genai.api-key}") String apiKey) { this.service = service; this.apiKey = apiKey; }

    public record ChatRequest(@Pattern(regexp = "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}") String sessionId,
                              @NotBlank @Size(max = 4000) String message) { }

    @PostMapping
    public ChatService.Answer reply(@Valid @RequestBody ChatRequest request) {
        if (apiKey.isBlank() || apiKey.equals("not-configured")) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Configure GEMINI_API_KEY on the server");
        return service.reply(request.sessionId(), request.message());
    }
    @GetMapping("/tools") public List<ChatService.AvailableTool> tools() { return service.tools(); }
    @DeleteMapping("/{sessionId}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clear(@PathVariable String sessionId) { service.clear(sessionId); }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail invalid(MethodArgumentNotValidException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "A non-empty message (max 4000 characters) and an optional UUID sessionId are required");
    }
    @ExceptionHandler(ResponseStatusException.class)
    ProblemDetail unavailable(ResponseStatusException ex) { return ProblemDetail.forStatusAndDetail(ex.getStatusCode(), ex.getReason()); }
    @ExceptionHandler(Exception.class)
    ProblemDetail upstream(Exception ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "Assistant unavailable. Check MCP service health, Gemini credentials, and provider quota, then retry.");
    }
}
