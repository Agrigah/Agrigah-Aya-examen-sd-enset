package ma.enset.beneficiary.mcp;

import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class McpToolsConfiguration {
    @Bean ToolCallbackProvider beneficiaryToolCallbacks(BeneficiaryTools tools) {
        return MethodToolCallbackProvider.builder().toolObjects(tools).build();
    }
}
