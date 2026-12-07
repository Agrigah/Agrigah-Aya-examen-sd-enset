package ma.enset.chat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import java.util.List;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ChatServiceTest {
    ChatModel model;
    ChatService service;

    @BeforeEach void setUp() {
        model = mock(ChatModel.class);
        when(model.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage("Réponse vérifiée.")))));
        service = new ChatService(ChatClient.builder(model), () -> new ToolCallback[]{tool("listTransfers"), tool("executeTransfer")});
    }

    private ToolCallback tool(String name) {
        return new ToolCallback() {
            public ToolDefinition getToolDefinition() { return ToolDefinition.builder().name(name).description("Test tool").inputSchema("{\"type\":\"object\",\"properties\":{}}").build(); }
            public String call(String input) { return "[]"; }
        };
    }

    @Test void excludesWriteToolsEvenIfAnMcpServerOffersThem() {
        assertThat(service.tools()).extracting(ChatService.AvailableTool::name).containsExactly("listTransfers");
    }

    @Test void retainsHistoryForSameSessionAndIsolatesOtherSessions() {
        String first = UUID.randomUUID().toString();
        service.reply(first, "Question A");
        service.reply(first, "Question B");
        service.reply(UUID.randomUUID().toString(), "Question C");
        var prompts = ArgumentCaptor.forClass(Prompt.class);
        verify(model, times(3)).call(prompts.capture());
        assertThat(users(prompts.getAllValues().get(1))).containsExactly("Question A", "Question B");
        assertThat(users(prompts.getAllValues().get(2))).containsExactly("Question C");
    }

    @Test void clearingSessionRemovesItsHistory() {
        String id = UUID.randomUUID().toString();
        service.reply(id, "Avant effacement"); service.clear(id); service.reply(id, "Après effacement");
        var prompts = ArgumentCaptor.forClass(Prompt.class);
        verify(model, times(2)).call(prompts.capture());
        assertThat(users(prompts.getAllValues().get(1))).containsExactly("Après effacement");
    }

    @Test void refusesToReturnAnAnswerTruncatedInsideABankingIdentifier() {
        when(model.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage("Transfer 88420eef-6b11"),
                ChatGenerationMetadata.builder().finishReason("MAX_TOKENS").build()))));
        assertThatThrownBy(() -> service.reply(UUID.randomUUID().toString(), "Liste les identifiants"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("truncated");
    }

    private List<String> users(Prompt prompt) {
        return prompt.getInstructions().stream().filter(m -> m.getMessageType() == MessageType.USER).map(Message::getText).toList();
    }
}
