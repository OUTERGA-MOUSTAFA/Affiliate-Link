package com.affiliateLink.affiliate.internal.controller;

import static com.affiliateLink.ProblemDetailMatchers.detail;
import static com.affiliateLink.ProblemDetailMatchers.problem;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.affiliateLink.affiliate.internal.service.ClickService;
import com.affiliateLink.common.ResourceNotFoundException;

@WebMvcTest(RedirectController.class)
@AutoConfigureMockMvc(addFilters = false) // contrôleur seul : l'ouverture de la route est testée en intégration
class RedirectControllerIT {

    private static final String TARGET = "https://salma-cosmetics.ma/creme-solaire?aff_click_id=3f1c9a2e-7b4d-4c1a-9e2f-5d6a7b8c9d0e";

    @Autowired MockMvc mockMvc;
    @MockitoBean ClickService clickService;

    @Test
    void aValidCodeRedirectsWith302AndLocation() throws Exception {
        when(clickService.registerClick("aB3dE5gH7j", "196.200.10.1")).thenReturn(URI.create(TARGET));

        mockMvc.perform(get("/api/r/{code}", "aB3dE5gH7j").with(fromIp("196.200.10.1")))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", TARGET))
                .andExpect(header().string("Cache-Control", "no-store"));
    }

    @Test
    void theVisitorIpIsPassedToTheService() throws Exception {
        when(clickService.registerClick("aB3dE5gH7j", "196.200.10.1")).thenReturn(URI.create(TARGET));

        mockMvc.perform(get("/api/r/{code}", "aB3dE5gH7j").with(fromIp("196.200.10.1")));

        verify(clickService).registerClick("aB3dE5gH7j", "196.200.10.1");
    }

    @Test
    void anUnknownCodeIsA404ProblemDetail() throws Exception {
        when(clickService.registerClick("inconnu00", "196.200.10.1"))
                .thenThrow(new ResourceNotFoundException("Lien introuvable"));

        mockMvc.perform(get("/api/r/{code}", "inconnu00").with(fromIp("196.200.10.1")))
                .andExpect(problem(HttpStatus.NOT_FOUND))
                .andExpect(detail("Lien introuvable"))
                .andExpect(header().doesNotExist("Location"));
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor fromIp(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }
}