package org.sc.common.api;

import org.junit.jupiter.api.Test;
import org.sc.common.it.CommonErrorsWebTestApplication;
import org.sc.common.it.DemoEnvelopeController;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = CommonErrorsWebTestApplication.class)
@Import({ApiEnvelopeAutoConfiguration.class, DemoEnvelopeController.class})
@AutoConfigureMockMvc(addFilters = false)
@TestPropertySource(properties = "sc.api.envelope.enabled=true")
class SuccessEnvelopeResponseBodyAdviceTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void wrapsJsonBodyInApiSuccessResponse() throws Exception {
        mockMvc.perform(get("/api/demo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200))
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.message").value("OK"))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(jsonPath("$.data.hello").value("world"));
    }
}
