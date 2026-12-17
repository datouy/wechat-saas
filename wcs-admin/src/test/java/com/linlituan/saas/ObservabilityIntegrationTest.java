package com.linlituan.saas;

import com.linlituan.saas.security.RequestCorrelationFilter;
import com.linlituan.saas.security.MetricsTokenAuthenticator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.observability.metrics-token=test-metrics-token-1234567890")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ObservabilityIntegrationTest {
    @Autowired private MockMvc mvc;

    @Test
    void requestIdIsAcceptedOrGeneratedAndReturned() throws Exception {
        mvc.perform(get("/actuator/health").header(RequestCorrelationFilter.HEADER, "smoke-request-1234"))
                .andExpect(status().isOk())
                .andExpect(header().string(RequestCorrelationFilter.HEADER, "smoke-request-1234"));

        mvc.perform(get("/actuator/health").header(RequestCorrelationFilter.HEADER, "bad"))
                .andExpect(status().isOk())
                .andExpect(header().exists(RequestCorrelationFilter.HEADER));
    }

    @Test
    void prometheusEndpointExposesJvmMetrics() throws Exception {
        mvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isUnauthorized());

        mvc.perform(get("/actuator/prometheus")
                        .header(MetricsTokenAuthenticator.HEADER, "wrong-token"))
                .andExpect(status().isUnauthorized());

        mvc.perform(get("/actuator/prometheus")
                        .header(MetricsTokenAuthenticator.HEADER, "test-metrics-token-1234567890"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("jvm_memory_used_bytes")));
    }
}
