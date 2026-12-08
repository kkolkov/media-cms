package com.cms.media;

import com.cms.media.dto.Rank;
import com.cms.media.service.StatsService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;

@SpringBootTest
@AutoConfigureMockMvc
class ApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @MockitoBean StatsService stats;

    private final String article = """
            {"type":"ARTICLE","title":"Java","text":"Hello","author":"Ivan","publicationDate":"2026-11-24"}
            """;

    @Test
    void crudForAllTypes() throws Exception {
        List<String> requests = List.of(article,
                """
                {"type":"VIDEO","title":"Video","url":"https://example.com/video","duration":100}
                """,
                """
                {"type":"PODCAST","title":"Podcast","url":"https://example.com/audio","episodes":["First","Second"]}
                """);
        for (String body : requests) {
            String result = mvc.perform(post("/api/content").with(httpBasic("admin", "admin12345"))
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
            long id = mapper.readTree(result).get("id").asLong();
            mvc.perform(get("/api/content/" + id)).andExpect(status().isOk())
                    .andExpect(content().json(body));
            String changed = body.replace("\"title\":\"", "\"title\":\"Updated ");
            mvc.perform(put("/api/content/" + id).with(httpBasic("admin", "admin12345"))
                            .contentType(MediaType.APPLICATION_JSON).content(changed))
                    .andExpect(status().isOk()).andExpect(content().json(changed));
            mvc.perform(get("/api/content/" + id)).andExpect(content().json(changed));
            when(stats.view(id)).thenReturn(1L);
            when(stats.views(id)).thenReturn(1L);
            mvc.perform(post("/api/content/" + id + "/views"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.views").value(1));
            mvc.perform(get("/api/content/" + id + "/views"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.views").value(1));
            mvc.perform(delete("/api/content/" + id).with(httpBasic("admin", "admin12345")))
                    .andExpect(status().isNoContent());
            verify(stats).delete(id);
            mvc.perform(get("/api/content/" + id)).andExpect(status().isNotFound());
        }
        mvc.perform(get("/api/content")).andExpect(status().isOk());
        when(stats.top()).thenReturn(List.of(new Rank(1L, 2)));
        mvc.perform(get("/api/stats/top")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].views").value(2));
    }

    @Test
    void registrationAndPermissions() throws Exception {
        String body = """
                {"username":"reader","password":"password123"}
                """;
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/auth/me").with(httpBasic("reader", "password123")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.username").value("reader"));
        mvc.perform(get("/api/auth/me").with(httpBasic("reader", "wrong"))).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").with(httpBasic("missing", "wrong"))).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/content").contentType(MediaType.APPLICATION_JSON).content(article))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/content").with(httpBasic("reader", "password123"))
                .contentType(MediaType.APPLICATION_JSON).content(article)).andExpect(status().isForbidden());
        mvc.perform(put("/api/content/1").with(httpBasic("reader", "password123"))
                .contentType(MediaType.APPLICATION_JSON).content(article)).andExpect(status().isForbidden());
        mvc.perform(delete("/api/content/1").with(httpBasic("reader", "password123")))
                .andExpect(status().isForbidden());
    }

    @Test
    void invalidContentAndMissingIds() throws Exception {
        List<String> invalid = List.of("{}", article.replace("Java", ""),
                article.replace("Hello", ""), article.replace("Ivan", ""),
                article.replace("\"2026-11-24\"", "null"),
                """
                {"type":"VIDEO","title":"Video","url":"file:/tmp/a","duration":10}
                """,
                """
                {"type":"VIDEO","title":"Video","url":"https://example.com"}
                """,
                """
                {"type":"VIDEO","title":"Video","url":"https://example.com","duration":0}
                """,
                """
                {"type":"PODCAST","title":"Podcast","url":"https://example.com","episodes":[]}
                """,
                """
                {"type":"PODCAST","title":"Podcast","url":"https://example.com"}
                """,
                """
                {"type":"VIDEO","title":"Video","url":"http://[bad","duration":10}
                """,
                """
                {"type":"VIDEO","title":"Video","duration":10}
                """);
        for (String body : invalid) {
            mvc.perform(post("/api/content").with(httpBasic("admin", "admin12345"))
                    .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        }
        mvc.perform(put("/api/content/99999").with(httpBasic("admin", "admin12345"))
                .contentType(MediaType.APPLICATION_JSON).content(article)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/content/99999").with(httpBasic("admin", "admin12345")))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/content/99999/views")).andExpect(status().isNotFound());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"a\",\"password\":\"x\"}")).andExpect(status().isBadRequest());
    }

    @Test
    void swaggerIsAvailable() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.basicAuth.scheme").value("basic"));
    }
}
