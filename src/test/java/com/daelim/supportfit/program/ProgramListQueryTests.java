package com.daelim.supportfit.program;

import com.daelim.supportfit.api.error.ApiExceptionHandler;
import jakarta.validation.Valid;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ProgramListQueryTests {
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new QueryBindingController())
            .setControllerAdvice(new ApiExceptionHandler()).build();

    @RestController
    private static class QueryBindingController {
        @GetMapping("/api/v1/programs")
        public int bind(@Valid @ModelAttribute ProgramListQuery query) {
            return query.limit();
        }
    }

    @Test
    void defaultsToTwenty() throws Exception {
        mvc.perform(get("/api/v1/programs"))
                .andExpect(status().isOk()).andExpect(content().string("20"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "100"})
    void acceptsBoundary(String limit) throws Exception {
        mvc.perform(get("/api/v1/programs").param("limit", limit))
                .andExpect(status().isOk()).andExpect(content().string(limit));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "101", "abc"})
    void rejectsInvalidLimit(String limit) throws Exception {
        mvc.perform(get("/api/v1/programs").param("limit", limit))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details[0].field").value("limit"))
                .andExpect(jsonPath("$.error.details[0].reason").isNotEmpty());
    }
}
