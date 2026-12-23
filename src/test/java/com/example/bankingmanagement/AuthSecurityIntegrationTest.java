package com.example.bankingmanagement;

import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Sign-in portals, one-time codes and what happens to old sessions. */
class AuthSecurityIntegrationTest extends ApiTestSupport {

    @Test
    void eachPortalOnlyAcceptsItsOwnUsers() throws Exception {
        NewCustomer customer = registerCustomer();

        postJson("/api/auth/staff/login", null, new JSONObject().put("email", customer.email()).put("password", CUSTOMER_PASSWORD))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", containsString("staff portal")));
        postJson("/api/auth/login", null, new JSONObject().put("email", TELLER).put("password", STAFF_PASSWORD))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", containsString("customer login")));
        postJson("/api/auth/login", null, new JSONObject().put("email", "admin@bank.com").put("password", "Admin@123"))
                .andExpect(status().isForbidden());

        customerLogin(customer.email(), CUSTOMER_PASSWORD);
        staffLogin(TELLER);
        staffLogin("admin@bank.com", "Admin@123");
    }

    @Test
    void weakPasswordsAndBadPanNumbersAreRejected() throws Exception {
        JSONObject base = new JSONObject()
                .put("fullName", "Weak Password").put("email", "weak-" + System.nanoTime() + "@example.com")
                .put("phone", "9000000001").put("address", "Somewhere").put("panNumber", "ABCDE1234F");
        postJson("/api/auth/register", null, new JSONObject(base.toString()).put("password", "short1"))
                .andExpect(status().isBadRequest());
        postJson("/api/auth/register", null, new JSONObject(base.toString()).put("password", "onlyletters"))
                .andExpect(status().isBadRequest());
        postJson("/api/auth/register", null, new JSONObject(base.toString()).put("password", "Secret123").put("panNumber", "abc123"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unknownEmailsGetTheSameOtpReplyAsRealOnes() throws Exception {
        NewCustomer customer = registerCustomer();
        String known = body(postJson("/api/auth/otp/send", null, new JSONObject()
                .put("email", customer.email()).put("purpose", "PASSWORD_RESET"))
                .andExpect(status().isOk()).andReturn()).getString("message");
        String unknown = body(postJson("/api/auth/otp/send", null, new JSONObject()
                .put("email", "nobody-" + System.nanoTime() + "@example.com").put("purpose", "PASSWORD_RESET"))
                .andExpect(status().isOk()).andReturn()).getString("message");
        org.assertj.core.api.Assertions.assertThat(unknown).isEqualTo(known);
    }

    @Test
    void fiveWrongCodesBurnTheOtpAndAResetLogsOutOldSessions() throws Exception {
        NewCustomer customer = registerCustomer();
        String oldToken = customer.token();
        String code = body(postJson("/api/auth/otp/send", null, new JSONObject()
                .put("email", customer.email()).put("purpose", "PASSWORD_RESET"))
                .andExpect(status().isOk()).andReturn()).getString("demoOtp");
        String wrong = code.equals("111111") ? "222222" : "111111";

        for (int i = 0; i < 5; i++) {
            postJson("/api/auth/password-reset", null, new JSONObject()
                    .put("email", customer.email()).put("otpCode", wrong).put("newPassword", "NewSecret456"))
                    .andExpect(status().isForbidden());
        }
        // The right code no longer works once it has been burnt.
        postJson("/api/auth/password-reset", null, new JSONObject()
                .put("email", customer.email()).put("otpCode", code).put("newPassword", "NewSecret456"))
                .andExpect(status().isForbidden());

        // Tokens carry whole seconds: wait so the old token is clearly older than the reset.
        Thread.sleep(1100);
        String fresh = body(postJson("/api/auth/otp/send", null, new JSONObject()
                .put("email", customer.email()).put("purpose", "PASSWORD_RESET"))
                .andExpect(status().isOk()).andReturn()).getString("demoOtp");
        postJson("/api/auth/password-reset", null, new JSONObject()
                .put("email", customer.email()).put("otpCode", fresh).put("newPassword", "NewSecret456"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/customers/me").header("Authorization", "Bearer " + oldToken))
                .andExpect(result -> org.assertj.core.api.Assertions.assertThat(result.getResponse().getStatus()).isIn(401, 403));
        String newToken = customerLogin(customer.email(), "NewSecret456");
        mockMvc.perform(get("/api/customers/me").header("Authorization", "Bearer " + newToken))
                .andExpect(status().isOk());
    }

    @Test
    void turningOffTwoFactorNeedsThePassword() throws Exception {
        NewCustomer customer = registerCustomer();
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/auth/2fa")
                        .header("Authorization", "Bearer " + customer.token())
                        .contentType("application/json").content("{\"enabled\":true}"))
                .andExpect(status().isOk());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/auth/2fa")
                        .header("Authorization", "Bearer " + customer.token())
                        .contentType("application/json").content("{\"enabled\":false,\"currentPassword\":\"wrong-one1\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/auth/2fa")
                        .header("Authorization", "Bearer " + customer.token())
                        .contentType("application/json").content("{\"enabled\":false,\"currentPassword\":\"" + CUSTOMER_PASSWORD + "\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void deactivatedStaffAreSignedOutAtOnce() throws Exception {
        String admin = staffLogin("admin@bank.com", "Admin@123");
        String email = "temp-teller-" + System.nanoTime() + "@bank.com";
        long id = body(postJson("/api/employees", admin, new JSONObject()
                .put("fullName", "Temp Teller").put("email", email).put("password", "Emp@12345")
                .put("department", "Operations").put("designation", "TELLER"))
                .andExpect(status().isCreated()).andReturn()).getLong("id");
        String tellerToken = staffLogin(email, "Emp@12345");
        mockMvc.perform(get("/api/transactions").header("Authorization", "Bearer " + tellerToken))
                .andExpect(status().isOk());

        Thread.sleep(1100);
        mockMvc.perform(put("/api/employees/" + id + "/permissions")
                        .header("Authorization", "Bearer " + admin)
                        .contentType("application/json").content("{\"active\":false}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/transactions").header("Authorization", "Bearer " + tellerToken))
                .andExpect(result -> org.assertj.core.api.Assertions.assertThat(result.getResponse().getStatus()).isIn(401, 403));
        postJson("/api/auth/staff/login", null, new JSONObject().put("email", email).put("password", "Emp@12345"))
                .andExpect(result -> org.assertj.core.api.Assertions.assertThat(result.getResponse().getStatus()).isIn(401, 403));
    }

    @Test
    void basicAuthAndAnonymousMetricsAreOff() throws Exception {
        mockMvc.perform(get("/api/accounts").with(
                        org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic(BRANCH_MANAGER, STAFF_PASSWORD)))
                .andExpect(result -> org.assertj.core.api.Assertions.assertThat(result.getResponse().getStatus()).isIn(401, 403));
        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(result -> org.assertj.core.api.Assertions.assertThat(result.getResponse().getStatus()).isIn(401, 403));
    }
}
