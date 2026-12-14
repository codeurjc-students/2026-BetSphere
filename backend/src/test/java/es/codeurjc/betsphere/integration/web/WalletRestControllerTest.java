package es.codeurjc.betsphere.integration.web;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import es.codeurjc.betsphere.controller.WalletRestController;
import es.codeurjc.betsphere.controller.LoginRestController;
import es.codeurjc.betsphere.model.User;
import es.codeurjc.betsphere.model.WalletMovement.Type;
import es.codeurjc.betsphere.security.SecurityConfig;
import es.codeurjc.betsphere.security.RepositoryUserDetailsService;
import es.codeurjc.betsphere.security.jwt.JwtTokenProvider;
import es.codeurjc.betsphere.security.jwt.UserLoginService;
import es.codeurjc.betsphere.service.UserService;
import es.codeurjc.betsphere.service.WalletService;
import io.jsonwebtoken.Jwts;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@WebMvcTest({WalletRestController.class, LoginRestController.class})
@Import({SecurityConfig.class, es.codeurjc.betsphere.dto.WalletMapperImpl.class})
@TestPropertySource(properties = "betsphere.wallet.test-credits-enabled=true")
class WalletRestControllerTest {
    @Autowired WebApplicationContext context;
    @Autowired FilterChainProxy security;
    @MockitoBean WalletService wallet;
    @MockitoBean UserService users;
    @MockitoBean JwtTokenProvider tokens;
    @MockitoBean RepositoryUserDetailsService userDetails;
    @MockitoBean UserLoginService login;
    private MockMvc mvc;
    private static final String CREDIT = "/api/v1/wallets/7/test-credits";

    @BeforeEach
    void setup() {
        clearInvocations(wallet);
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(security).build();
        for (String role : java.util.List.of("ADMIN", "REGISTERED")) {
            String email = role + "@test.example";
            when(tokens.validateToken(role)).thenReturn(Jwts.claims().subject(email).add("type", "ACCESS").build());
            when(userDetails.loadUserByUsername(email)).thenReturn(org.springframework.security.core.userdetails.User
                    .withUsername(email).password("unused").roles(role).build());
        }
        User user = new User(); user.setId(7L);
        when(users.getByEmail("REGISTERED@test.example")).thenReturn(user);
    }

    @Test
    void walletIsPrivateAndAlwaysUsesAuthenticatedOwner() throws Exception {
        mvc.perform(get("/api/v1/wallets/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/wallets/me/movements")).andExpect(status().isUnauthorized());
        User balance = new User(); balance.setVirtualBalance(new BigDecimal("12.35"));
        when(wallet.balance(7L)).thenReturn(balance);
        mvc.perform(get("/api/v1/wallets/me?userId=999").header("Authorization", "Bearer REGISTERED"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.balance").value(12.35));
        when(wallet.history(eq(7L), any())).thenReturn(org.springframework.data.domain.Page.empty());
        mvc.perform(get("/api/v1/wallets/me/movements?userId=999").header("Authorization", "Bearer REGISTERED"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty());
        verify(wallet).history(eq(7L), any());
        mvc.perform(get("/api/v1/wallets/me/movements?size=101").header("Authorization", "Bearer REGISTERED"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testCreditRequiresAdminAndCsrfAndHasControlledErrors() throws Exception {
        mvc.perform(credit("REGISTERED")).andExpect(status().isForbidden());
        mvc.perform(post(CREDIT).header("Authorization", "Bearer ADMIN").contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\":10,\"reference\":\"demo:1\"}")).andExpect(status().isForbidden());
        verifyNoInteractions(wallet);
        when(wallet.credit(eq(7L), any())).thenAnswer(call -> call.getArgument(1));
        mvc.perform(credit("ADMIN")).andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("TEST_CREDIT")).andExpect(jsonPath("$.reference").value("demo:1"));
        org.mockito.ArgumentCaptor<es.codeurjc.betsphere.model.WalletMovement> movement =
                org.mockito.ArgumentCaptor.forClass(es.codeurjc.betsphere.model.WalletMovement.class);
        verify(wallet).credit(eq(7L), movement.capture());
        org.assertj.core.api.Assertions.assertThat(movement.getValue().getAmount()).isEqualByComparingTo("10");
        when(wallet.credit(eq(7L), any())).thenThrow(new IllegalStateException("Reference conflict."));
        mvc.perform(credit("ADMIN")).andExpect(status().isConflict());
        when(wallet.credit(eq(7L), any())).thenThrow(new IllegalArgumentException("Invalid amount."));
        mvc.perform(credit("ADMIN")).andExpect(status().isBadRequest());
    }

    @Test
    void testCreditsAreDisabledByDefault() {
        WalletRestController disabled = new WalletRestController(wallet, users, org.mapstruct.factory.Mappers.getMapper(es.codeurjc.betsphere.dto.WalletMapper.class), false);
        org.assertj.core.api.Assertions.assertThat(disabled.testCredit(7L,
                new es.codeurjc.betsphere.dto.WalletCreditDTO(BigDecimal.TEN, "demo:1")).getStatusCode().value()).isEqualTo(404);
        verifyNoInteractions(wallet);
    }

    private MockHttpServletRequestBuilder credit(String role) throws Exception {
        MvcResult csrf = mvc.perform(get("/api/v1/auth/csrf")).andExpect(status().isOk()).andReturn();
        JsonNode payload = JsonMapper.builder().build().readTree(csrf.getResponse().getContentAsString());
        return post(CREDIT).header("Authorization", "Bearer " + role)
                .cookie(csrf.getResponse().getCookie("XSRF-TOKEN"))
                .header(payload.get("headerName").asString(), payload.get("token").asString())
                .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":10,\"reference\":\"demo:1\"}");
    }
}
