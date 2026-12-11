package com.assessify.web;

import com.assessify.support.IntegrationTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@DisplayName("Error handling")
class ErrorHandlingIT extends IntegrationTestBase {

    @Test
    @DisplayName("an unknown URL returns 404 with the friendly error page, not a 500")
    void unknownUrlIsNotFound() throws Exception {
        mockMvc.perform(get("/teacher/students").with(asTeacher()))
                .andExpect(status().isNotFound())
                .andExpect(view().name("error/error"))
                .andExpect(model().attribute("status", 404))
                .andExpect(model().attribute("title", "We couldn't find that page"))
                .andExpect(content().string(containsString("The page you requested does not exist.")))
                .andExpect(content().string(not(containsString("Something went wrong"))));
    }

    @Test
    @DisplayName("a GET to the POST-only quiz path is a 405, not a server error")
    void wrongMethodIsNotAllowed() throws Exception {
        mockMvc.perform(get("/teacher/quizzes/999999").with(asTeacher()))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(view().name("error/error"))
                .andExpect(model().attribute("status", 405))
                .andExpect(model().attribute("title", "That action isn't available here"))
                .andExpect(content().string(containsString("This address does not accept that kind of request.")))
                .andExpect(content().string(not(containsString("Something went wrong"))));
    }

    @Test
    @DisplayName("a missing static file is a 404, not a server error")
    void missingStaticResourceIsNotFound() throws Exception {
        mockMvc.perform(get("/css/definitely-missing.css"))
                .andExpect(status().isNotFound())
                .andExpect(view().name("error/error"));
    }
}
