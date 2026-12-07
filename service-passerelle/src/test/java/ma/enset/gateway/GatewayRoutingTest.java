package ma.enset.gateway;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.config.import=", "spring.cloud.config.enabled=false", "eureka.client.enabled=false"})
class GatewayRoutingTest {
    static final HttpServer backend;
    static {
        try {
            backend = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            backend.createContext("/", exchange -> {
                byte[] response = ("{\"path\":\"" + exchange.getRequestURI().getPath() + "\"}").getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, response.length);
                exchange.getResponseBody().write(response);
                exchange.close();
            });
            backend.start();
        } catch (IOException e) { throw new ExceptionInInitializerError(e); }
    }
    @DynamicPropertySource static void routes(DynamicPropertyRegistry registry) {
        for (String key : new String[]{"BENEFICIARY_SERVICE_URI", "TRANSFER_SERVICE_URI", "CHAT_SERVICE_URI"}) {
            registry.add(key, () -> "http://127.0.0.1:" + backend.getAddress().getPort());
        }
    }
    @AfterAll static void stop() { backend.stop(0); }
    @Autowired WebTestClient http;

    @Test void forwardsBusinessPaths() {
        http.get().uri("/api/beneficiaries").exchange().expectStatus().isOk().expectBody().jsonPath("$.path").isEqualTo("/api/beneficiaries");
        http.get().uri("/api/transfers/t1").exchange().expectStatus().isOk().expectBody().jsonPath("$.path").isEqualTo("/api/transfers/t1");
    }
    @Test void rewritesChatPrefix() {
        http.get().uri("/api/chat/tools").exchange().expectStatus().isOk().expectBody().jsonPath("$.path").isEqualTo("/chat/tools");
    }
    @Test void acceptsFrontendPreflight() {
        http.options().uri("/api/transfers").header("Origin", "http://localhost:5173")
                .header("Access-Control-Request-Method", "POST").header("Access-Control-Request-Headers", "Content-Type")
                .exchange().expectStatus().isOk().expectHeader().valueEquals("Access-Control-Allow-Origin", "http://localhost:5173");
    }
}
