package com.arthuurdp.ecommerce.auth.account;

import com.arthuurdp.ecommerce.auth.account.bootstrap.AdminBootstrap;
import com.arthuurdp.ecommerce.auth.support.AbstractIntegrationTest;
import com.arthuurdp.ecommerce.auth.support.AuthApi;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestPropertySource(properties = {"auth.admin.email=admin@shop.test", "auth.admin.password=admin-pass-123"})
class AdminBootstrapTest extends AbstractIntegrationTest {
    @Autowired
    AdminBootstrap adminBootstrap;

    @Autowired
    AccountRepository accounts;

    @Autowired
    MockMvc mvc;

    @Test
    void createsAdminOnStartup() throws Exception {
        adminBootstrap.run(null);

        assertThat(accounts.findByEmail("admin@shop.test")).get().extracting(Account::getRole).isEqualTo(Role.ADMIN);
        String accessToken = AuthApi.tokensFrom(new AuthApi(mvc).login("admin@shop.test", "admin-pass-123").andExpect(status().isOk())).accessToken();
        String payload = new String(Base64.getUrlDecoder().decode(accessToken.split("\\.")[1]));
        assertThat((Iterable<String>) JsonPath.read(payload, "$.roles")).containsExactly("ADMIN");
    }

    @Test
    void runningAgainDoesNotDuplicate() throws Exception {
        adminBootstrap.run(null);
        adminBootstrap.run(null);

        assertThat(accounts.findAll()).filteredOn(a -> a.getEmail().equals("admin@shop.test")).hasSize(1);
    }
}
