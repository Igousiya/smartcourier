package org.sc.pricingservice.integration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
        properties = {
            "spring.config.import=",
            "spring.cloud.config.enabled=false",
            "eureka.client.enabled=false",
            "management.tracing.enabled=false",
            "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}",
            "spring.kafka.consumer.auto-offset-reset=earliest",
            "spring.kafka.consumer.group-id=pricing-it",
            "spring.kafka.producer.bootstrap-servers=${spring.embedded.kafka.brokers}",
            "sc.api.envelope.enabled=true",
            "jwt.secret=404E635266556A586E3272357538782F413F4428472B4B6250645367566B5970",
            "sc.pricing.rate-limit.enabled=false"
        })
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@EmbeddedKafka(partitions = 1, topics = "order.created")
class PricingCalculatePublicIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:16-alpine").withDatabaseName("pricing_it").withUsername("postgres").withPassword("postgres");

    @Container
    static GenericContainer<?> redis =
            new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);

    @DynamicPropertySource
    static void infra(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> String.valueOf(redis.getMappedPort(6379)));
    }

    @Autowired
    private MockMvc mockMvc;

    @Test
    void calculatePublic_returnsEnvelopedQuote() throws Exception {
        mockMvc.perform(
                        get("/api/v1/pricing/calculate")
                                .param("sourcePincode", "560001")
                                .param("destinationPincode", "110009")
                                .param("weightKg", "1.0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200))
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.sourcePincode").value("560001"))
                .andExpect(jsonPath("$.data.destinationPincode").value("110009"));
    }

    @Test
    void calculatePrivate_withJwt_returnsQuoteIdAndPricing() throws Exception {
        UUID sub = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");
        String json =
                "{\"sender\":{\"name\":\"Asha Kumar\",\"phone\":\"+919876543210\",\"address\":\"BTM Layout\","
                        + "\"pincode\":\"560001\"},"
                        + "\"receiver\":{\"name\":\"Ravi Singh\",\"phone\":\"+919811122233\",\"address\":\"Connaught Place\","
                        + "\"pincode\":\"110009\"},"
                        + "\"weightKg\":1.0}";
        mockMvc.perform(
                        post("/api/v1/pricing/calculate")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json)
                                .with(jwt().jwt(j -> j.subject(sub.toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200))
                .andExpect(jsonPath("$.data.quoteId").exists())
                .andExpect(jsonPath("$.data.pricing.sourcePincode").value("560001"))
                .andExpect(jsonPath("$.data.pricing.destinationPincode").value("110009"));
    }
}
