package com.example.bankingmanagement;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Who may do what: the admin, bank roles with approval limits, and the interest rate maker-checker. */
class RolesAndRatesIntegrationTest extends ApiTestSupport {

    @Test
    void adminOnlyRunsItAndCannotTouchCustomerMoney() throws Exception {
        String admin = staffLogin("admin@bank.com", "Admin@123");
        mockMvc.perform(get("/api/employees").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/accounts").header("Authorization", "Bearer " + admin))
                .andExpect(status().isForbidden());
        postJson("/api/transactions/deposit", admin, new JSONObject().put("accountNumber", "100100000001").put("amount", 10))
                .andExpect(status().isForbidden());
        postJson("/api/transactions/transfer", admin, new JSONObject()
                .put("fromAccountNumber", "100100000001").put("toAccountNumber", "100100000003").put("amount", 10))
                .andExpect(status().isForbidden());
    }

    @Test
    void staffWorkOnlyInsideTheirRole() throws Exception {
        String teller = staffLogin(TELLER);
        mockMvc.perform(get("/api/customers").header("Authorization", "Bearer " + teller))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/employees").header("Authorization", "Bearer " + teller))
                .andExpect(status().isForbidden());

        // Staff can't use customer-only actions such as sending money.
        postJson("/api/transactions/transfer", teller, new JSONObject()
                .put("fromAccountNumber", "100100000001").put("toAccountNumber", "100100000003").put("amount", 10))
                .andExpect(status().isForbidden());
    }

    @Test
    void loanOfficerCannotApproveALoanAboveTheirLimit() throws Exception {
        String loanOfficer = staffLogin("loan.officer@bank.com");
        mockMvc.perform(patch("/api/loans/LN-SEED-0003/review")
                        .header("Authorization", "Bearer " + loanOfficer)
                        .contentType("application/json").content("{\"approve\":true}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", containsString("approval limit")));
    }

    @Test
    void rateChangesNeedTheBranchManagersApproval() throws Exception {
        String treasury = staffLogin("treasury@bank.com");
        String manager = staffLogin(BRANCH_MANAGER);
        String teller = staffLogin(TELLER);

        JSONObject proposal = new JSONObject()
                .put("rateCode", "LOAN_BUSINESS").put("annualRate", 10.95)
                .put("effectiveFrom", LocalDate.now().toString()).put("reason", "Repo rate moved");

        postJson("/api/rates/proposals", teller, proposal).andExpect(status().isForbidden());
        postJson("/api/rates/proposals", treasury, new JSONObject(proposal.toString()).put("effectiveFrom", LocalDate.now().minusDays(3).toString()))
                .andExpect(status().isBadRequest());

        long id = body(postJson("/api/rates/proposals", treasury, proposal)
                .andExpect(status().isCreated()).andReturn()).getLong("id");
        // Only one open proposal per rate.
        postJson("/api/rates/proposals", treasury, proposal).andExpect(status().is4xxClientError());

        mockMvc.perform(patch("/api/rates/proposals/" + id + "/review")
                        .header("Authorization", "Bearer " + treasury)
                        .contentType("application/json").content("{\"approve\":true}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/rates/proposals/" + id + "/review")
                        .header("Authorization", "Bearer " + manager)
                        .contentType("application/json").content("{\"approve\":true,\"remarks\":\"OK\"}"))
                .andExpect(status().isOk());

        // Anyone can read today's rates, and the approved one is live.
        JSONArray rates = new JSONArray(mockMvc.perform(get("/api/rates/current"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        BigDecimal business = null;
        for (int i = 0; i < rates.length(); i++) {
            if ("LOAN_BUSINESS".equals(rates.getJSONObject(i).getString("rateCode"))) {
                business = new BigDecimal(rates.getJSONObject(i).get("annualRate").toString());
            }
        }
        assertThat(business).isEqualByComparingTo("10.95");
    }
}
