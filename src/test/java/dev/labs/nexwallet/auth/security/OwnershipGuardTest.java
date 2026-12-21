package dev.labs.nexwallet.auth.security;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.repository.AccountRepository;
import dev.labs.nexwallet.common.exception.GlobalExceptionHandler;
import dev.labs.nexwallet.user.model.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** User tokens reach only their own accounts and data; client tokens are not restricted. */
class OwnershipGuardTest {

    /** Endpoints shaped like the real ones. */
    @RestController
    static class Endpoints {
        record Transfer(Long fromAccountId, String pixKey, BigDecimal amount) {}
        record Split(Long accountId, BigDecimal percentage) {}
        record Boleto(Long issuerAccountId, BigDecimal amount, List<Split> splits) {}
        record Anything(String note) {}

        @PostMapping("/pix/transfer") String transfer(@RequestBody Transfer body) { return "ok"; }
        @PostMapping("/boleto/emit") String emit(@RequestBody Boleto body) { return "ok"; }
        @PostMapping("/no-ids") String noIds(@RequestBody Anything body) { return "ok"; }
        @GetMapping("/transaction/account/{accountId}") String statement(@PathVariable Long accountId) { return "ok"; }
        @GetMapping("/limits/{userId}") String limits(@PathVariable Long userId) { return "ok"; }
        @GetMapping("/card/{cardId}/virtual") String card(@PathVariable Long cardId) { return "ok"; }
        @GetMapping("/pix/dict/{key}") String dict(@PathVariable String key) { return "ok"; }
        @GetMapping("/user") String users() { return "ok"; }
        @GetMapping("/transaction/filter") String filter(@RequestParam Long accountId) { return "ok"; }
    }

    private MockMvc mvc;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        AccountRepository accounts = mock(AccountRepository.class);
        when(accounts.findById(anyLong())).thenReturn(Optional.empty());
        when(accounts.findById(10L)).thenReturn(Optional.of(accountOf(10L, 1L)));
        when(accounts.findById(20L)).thenReturn(Optional.of(accountOf(20L, 2L)));
        ObjectProvider<AccountRepository> provider = mock(ObjectProvider.class);
        when(provider.getObject()).thenReturn(accounts);

        OwnershipGuard guard = new OwnershipGuard(provider);
        mvc = MockMvcBuilders.standaloneSetup(new Endpoints())
                .addInterceptors(new OwnershipInterceptor(guard))
                .setControllerAdvice(new OwnershipBodyAdvice(guard), new GlobalExceptionHandler())
                .build();
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static Account accountOf(Long id, Long userId) {
        User owner = new User();
        owner.setId(userId);
        Account account = new Account();
        account.setId(id);
        account.setUser(owner);
        return account;
    }

    private static void as(NexPrincipal principal) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    private static String transferFrom(long account) {
        return "{\"fromAccountId\":" + account + ",\"pixKey\":\"x@example.com\",\"amount\":10}";
    }

    @Test
    void aUserMovesMoneyFromTheirOwnAccount() throws Exception {
        as(NexPrincipal.user(1));
        mvc.perform(post("/pix/transfer").contentType(MediaType.APPLICATION_JSON).content(transferFrom(10)))
                .andExpect(status().isOk());
    }

    @Test
    void aUserCannotMoveMoneyFromAnotherCustomersAccount() throws Exception {
        as(NexPrincipal.user(1));
        mvc.perform(post("/pix/transfer").contentType(MediaType.APPLICATION_JSON).content(transferFrom(20)))
                .andExpect(status().isForbidden());
    }

    @Test
    void anUnknownAccountLooksTheSameAsAnotherCustomers() throws Exception {
        as(NexPrincipal.user(1));
        mvc.perform(post("/pix/transfer").contentType(MediaType.APPLICATION_JSON).content(transferFrom(999)))
                .andExpect(status().isForbidden());
    }

    @Test
    void splitRecipientsAreDestinationsAndNotChecked() throws Exception {
        as(NexPrincipal.user(1));
        mvc.perform(post("/boleto/emit").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"issuerAccountId\":10,\"amount\":100,\"splits\":[{\"accountId\":20,\"percentage\":10}]}"))
                .andExpect(status().isOk());
    }

    @Test
    void aBodyWithNothingOfTheUsersIsRefused() throws Exception {
        as(NexPrincipal.user(1));
        mvc.perform(post("/no-ids").contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"x\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void pathAndQueryIdsAreChecked() throws Exception {
        as(NexPrincipal.user(1));
        mvc.perform(get("/transaction/account/10")).andExpect(status().isOk());
        mvc.perform(get("/transaction/account/20")).andExpect(status().isForbidden());
        mvc.perform(get("/limits/1")).andExpect(status().isOk());
        mvc.perform(get("/limits/2")).andExpect(status().isForbidden());
        mvc.perform(get("/transaction/filter").param("accountId", "20")).andExpect(status().isForbidden());
    }

    @Test
    void endpointsWhoseOwnerIsNotResolvedAreClosedToUsers() throws Exception {
        as(NexPrincipal.user(1));
        mvc.perform(get("/card/7/virtual")).andExpect(status().isForbidden());
        mvc.perform(get("/user")).andExpect(status().isForbidden());
    }

    @Test
    void publicLookupsStayOpen() throws Exception {
        as(NexPrincipal.user(1));
        mvc.perform(get("/pix/dict/someone@example.com")).andExpect(status().isOk());
    }

    @Test
    void clientTokensAreNotRestricted() throws Exception {
        as(NexPrincipal.client("nexwallet-app"));
        mvc.perform(post("/pix/transfer").contentType(MediaType.APPLICATION_JSON).content(transferFrom(20)))
                .andExpect(status().isOk());
        mvc.perform(get("/card/7/virtual")).andExpect(status().isOk());
    }

    @Test
    void userAndClientNamesNeverCollide() {
        org.assertj.core.api.Assertions.assertThat(NexPrincipal.user(5).getName()).isEqualTo("user:5");
        org.assertj.core.api.Assertions.assertThat(NexPrincipal.client("5").getName()).isEqualTo("5");
    }
}
