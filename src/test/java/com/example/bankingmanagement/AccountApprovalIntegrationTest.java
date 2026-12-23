package com.example.bankingmanagement;

import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** An account a customer applies for can't be used until a bank employee approves it. */
class AccountApprovalIntegrationTest extends ApiTestSupport {

    private static final String SERVICE_OFFICER = "cso@bank.com";

    private ResultActions changeStatus(String token, String accountNumber, String newStatus) throws Exception {
        return mockMvc.perform(patch("/api/accounts/" + accountNumber + "/status")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(new JSONObject().put("status", newStatus).toString()));
    }

    private ResultActions getAs(String token, String url) throws Exception {
        return mockMvc.perform(get(url).header("Authorization", "Bearer " + token));
    }

    private ResultActions deposit(String accountNumber) throws Exception {
        return postJson("/api/transactions/deposit", staffLogin(TELLER), new JSONObject()
                .put("accountNumber", accountNumber).put("amount", 500).put("description", "Cash"));
    }

    @Test
    void aNewAccountCannotBeUsedUntilAnEmployeeApprovesIt() throws Exception {
        NewCustomer customer = registerCustomer();
        String account = applyForAccount(customer, 0, null);

        getAs(customer.token(), "/api/accounts/" + account).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));
        deposit(account).andExpect(status().isBadRequest());
        postJson("/api/cards", customer.token(), new JSONObject()
                .put("linkedAccountNumber", account).put("cardHolderName", "Test").put("dailyLimit", 10000))
                .andExpect(status().isBadRequest());

        String manager = staffLogin(BRANCH_MANAGER);
        getAs(manager, "/api/accounts/pending?size=200").andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].accountNumber").value(hasItem(account)));
        reviewAccount(manager, account, true, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        deposit(account).andExpect(status().isCreated());
        getAs(manager, "/api/accounts/pending?size=200")
                .andExpect(jsonPath("$.content[*].accountNumber").value(not(hasItem(account))));
        getAs(customer.token(), "/api/notifications")
                .andExpect(jsonPath("$.content[*].title").value(hasItem("Account approved")));
    }

    @Test
    void onlyEmployeesWithTheAccountsPermissionCanDecide() throws Exception {
        NewCustomer customer = registerCustomer();
        String account = applyForAccount(customer, 0, null);

        for (String token : List.of(customer.token(), staffLogin(TELLER), staffLogin("admin@bank.com", "Admin@123"))) {
            getAs(token, "/api/accounts/pending").andExpect(status().isForbidden());
            reviewAccount(token, account, true, null).andExpect(status().isForbidden());
        }
        reviewAccount(staffLogin(SERVICE_OFFICER), account, true, null).andExpect(status().isOk());
    }

    @Test
    void rejectionNeedsAReasonAndIsFinal() throws Exception {
        NewCustomer customer = registerCustomer();
        String account = applyForAccount(customer, 0, null);
        String manager = staffLogin(BRANCH_MANAGER);

        reviewAccount(manager, account, false, "  ").andExpect(status().isBadRequest());
        reviewAccount(manager, account, false, "PAN does not match").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));

        getAs(customer.token(), "/api/accounts/" + account)
                .andExpect(jsonPath("$.reviewRemarks").value("PAN does not match"));
        getAs(customer.token(), "/api/notifications")
                .andExpect(jsonPath("$.content[0].message").value(containsString("PAN does not match")));
        reviewAccount(manager, account, true, null).andExpect(status().isBadRequest());
        changeStatus(manager, account, "ACTIVE").andExpect(status().isBadRequest());
        deposit(account).andExpect(status().isBadRequest());
    }

    @Test
    void theStatusButtonsCannotSkipTheApproval() throws Exception {
        NewCustomer customer = registerCustomer();
        String pending = applyForAccount(customer, 0, null);
        String active = openAccount(customer);
        String manager = staffLogin(BRANCH_MANAGER);

        for (String target : List.of("ACTIVE", "FROZEN", "CLOSED")) {
            changeStatus(manager, pending, target).andExpect(status().isBadRequest());
        }
        changeStatus(manager, active, "PENDING").andExpect(status().isBadRequest());
        changeStatus(manager, active, "REJECTED").andExpect(status().isBadRequest());
        postJson("/api/accounts/" + pending + "/joint-holders", customer.token(),
                new JSONObject().put("customerId", registerCustomer().customerId())).andExpect(status().isBadRequest());
    }

    @Test
    void theOpeningBalanceMovesOnlyOnApproval() throws Exception {
        NewCustomer customer = registerCustomer();
        String main = openAccount(customer);
        cashDeposit(main, "5000.00");
        String manager = staffLogin(BRANCH_MANAGER);

        String rejected = applyForAccount(customer, 2000, main);
        assertThat(balance(customer.token(), main)).isEqualByComparingTo("5000.00");
        assertThat(balance(customer.token(), rejected)).isEqualByComparingTo("0.00");
        reviewAccount(manager, rejected, false, "Duplicate application").andExpect(status().isOk());
        assertThat(balance(customer.token(), main)).isEqualByComparingTo("5000.00");

        String approved = applyForAccount(customer, 2000, main);
        reviewAccount(manager, approved, true, null).andExpect(status().isOk());
        assertThat(balance(customer.token(), main)).isEqualByComparingTo("3000.00");
        assertThat(balance(customer.token(), approved)).isEqualByComparingTo("2000.00");
    }

    @Test
    void anAccountOpensAtZeroWhenTheOpeningMoneyIsGoneByThen() throws Exception {
        NewCustomer customer = registerCustomer();
        String main = openAccount(customer);
        cashDeposit(main, "3000.00");
        String account = applyForAccount(customer, 2500, main);
        postJson("/api/transactions/withdraw", staffLogin(TELLER), new JSONObject()
                .put("accountNumber", main).put("amount", 1000)).andExpect(status().isCreated());

        reviewAccount(staffLogin(BRANCH_MANAGER), account, true, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.balance").value(0));
        assertThat(balance(customer.token(), main)).isEqualByComparingTo("2000.00");
        getAs(customer.token(), "/api/notifications")
                .andExpect(jsonPath("$.content[*].message").value(hasItem(containsString("could not be moved"))));
    }

    @Test
    void approvingTwiceAtOnceMovesTheMoneyOnce() throws Exception {
        NewCustomer customer = registerCustomer();
        String main = openAccount(customer);
        cashDeposit(main, "5000.00");
        String account = applyForAccount(customer, 2000, main);
        String manager = staffLogin(BRANCH_MANAGER);

        Callable<Integer> approve = () -> reviewAccount(manager, account, true, null).andReturn().getResponse().getStatus();
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            long ok = 0;
            for (var f : pool.invokeAll(List.of(approve, approve, approve, approve))) {
                if (f.get() == 200) ok++;
            }
            assertThat(ok).isEqualTo(1);
        } finally {
            pool.shutdown();
        }
        assertThat(balance(customer.token(), main)).isEqualByComparingTo("3000.00");
        assertThat(balance(customer.token(), account)).isEqualByComparingTo("2000.00");
    }

    @Test
    void anAccountOpenedByAnEmployeeIsActiveStraightAway() throws Exception {
        NewCustomer customer = registerCustomer();
        postJson("/api/accounts", staffLogin(SERVICE_OFFICER), new JSONObject()
                .put("customerId", customer.customerId()).put("accountType", "SAVINGS").put("initialDeposit", 0))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.reviewedBy").value(SERVICE_OFFICER));
    }
}
