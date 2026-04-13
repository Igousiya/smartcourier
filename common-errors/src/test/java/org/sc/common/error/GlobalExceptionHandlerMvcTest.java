package org.sc.common.error;

import org.junit.jupiter.api.Test;
import org.sc.common.it.BoomMvcController;
import org.sc.common.it.CommonErrorsWebTestApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = CommonErrorsWebTestApplication.class)
@Import({GlobalExceptionHandler.class, BoomMvcController.class})
@EnableConfigurationProperties(ErrorHandlingProperties.class)
@AutoConfigureMockMvc(addFilters = false)
class GlobalExceptionHandlerMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void serviceException_returnsApiErrorShape() throws Exception {
        mockMvc.perform(get("/boom"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.code").value("E_TEST"))
                .andExpect(jsonPath("$.message").value("bad"))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }
}
