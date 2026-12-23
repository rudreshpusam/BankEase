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

/** A locker a customer asks to surrender stays theirs until a bank employee approves it. */
class LockerSurrenderIntegrationTest extends ApiTestSupport {

    private static final String SERVICE_OFFICER = "cso@bank.com";
    private static final String REQUESTS = "/api/lockers/surrender-requests?size=200";

    private String rentLocker(NewCustomer customer) throws Exception {
        String account = openAccount(customer);
        cashDeposit(account, "2000.00");
        return body(postJson("/api/lockers/allocate", customer.token(), new JSONObject()
                .put("linkedAccountNumber", account).put("size", "SMALL"))
                .andExpect(status().isCreated()).andReturn()).getString("lockerNumber");
    }

    private ResultActions surrender(String token, String locker) throws Exception {
        return postJson("/api/lockers/" + locker + "/surrender", token, new JSONObject());
    }

    private ResultActions visit(String token, String locker) throws Exception {
        return postJson("/api/lockers/" + locker + "/access", token, new JSONObject());
    }

    private ResultActions review(String token, String locker, boolean approve, String remarks) throws Exception {
        return mockMvc.perform(patch("/api/lockers/" + locker + "/surrender/review")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(new JSONObject().put("approve", approve).put("remarks", remarks).toString()));
    }

    private ResultActions getAs(String token, String url) throws Exception {
        return mockMvc.perform(get(url).header("Authorization", "Bearer " + token));
    }

    @Test
    void aCustomersSurrenderWaitsForAnEmployee() throws Exception {
        NewCustomer customer = registerCustomer();
        String locker = rentLocker(customer);
        String manager = staffLogin(BRANCH_MANAGER);

        surrender(customer.token(), locker).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SURRENDER_PENDING"));
        surrender(customer.token(), locker).andExpect(status().isBadRequest());
        surrender(manager, locker).andExpect(status().isBadRequest());
        visit(customer.token(), locker).andExpect(status().isOk());
        getAs(manager, REQUESTS).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].lockerNumber").value(hasItem(locker)));

        review(manager, locker, true, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SURRENDERED"))
                .andExpect(jsonPath("$.surrenderReviewedBy").value(BRANCH_MANAGER));

        getAs(manager, REQUESTS).andExpect(jsonPath("$.content[*].lockerNumber").value(not(hasItem(locker))));
        getAs(customer.token(), "/api/lockers").andExpect(jsonPath("$.content[0].status").value("SURRENDERED"));
        getAs(customer.token(), "/api/notifications")
                .andExpect(jsonPath("$.content[*].title").value(hasItem("Locker surrendered")));
        visit(customer.token(), locker).andExpect(status().isBadRequest());
        surrender(customer.token(), locker).andExpect(status().isBadRequest());
        review(manager, locker, false, "Too late").andExpect(status().isBadRequest());
    }

    @Test
    void aRejectionNeedsAReasonAndTheCustomerCanAskAgain() throws Exception {
        NewCustomer customer = registerCustomer();
        String locker = rentLocker(customer);
        String manager = staffLogin(BRANCH_MANAGER);
        surrender(customer.token(), locker).andExpect(status().isOk());

        review(manager, locker, false, "  ").andExpect(status().isBadRequest());
        review(manager, locker, false, "Key not returned").andExpect(status().isOk());

        getAs(customer.token(), "/api/lockers")
                .andExpect(jsonPath("$.content[0].status").value("OCCUPIED"))
                .andExpect(jsonPath("$.content[0].surrenderRemarks").value("Key not returned"));
        getAs(customer.token(), "/api/notifications")
                .andExpect(jsonPath("$.content[*].message").value(hasItem(containsString("Key not returned"))));

        surrender(customer.token(), locker).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SURRENDER_PENDING"))
                .andExpect(jsonPath("$.surrenderRemarks").isEmpty());
    }

    @Test
    void onlyEmployeesWithTheAccountsPermissionCanDecide() throws Exception {
        NewCustomer customer = registerCustomer();
        String locker = rentLocker(customer);
        surrender(registerCustomer().token(), locker).andExpect(status().isForbidden());
        surrender(customer.token(), locker).andExpect(status().isOk());

        for (String token : List.of(customer.token(), staffLogin(TELLER), staffLogin("admin@bank.com", "Admin@123"))) {
            getAs(token, REQUESTS).andExpect(status().isForbidden());
            review(token, locker, true, null).andExpect(status().isForbidden());
        }
        review(staffLogin(SERVICE_OFFICER), locker, true, null).andExpect(status().isOk());
    }

    @Test
    void aSurrenderByAnEmployeeAtTheCounterIsDoneAtOnce() throws Exception {
        String locker = rentLocker(registerCustomer());
        surrender(staffLogin(TELLER), locker).andExpect(status().isForbidden());
        surrender(staffLogin(SERVICE_OFFICER), locker).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SURRENDERED"))
                .andExpect(jsonPath("$.surrenderReviewedBy").value(SERVICE_OFFICER));
    }

    @Test
    void onlyOneOfSeveralSimultaneousDecisionsCounts() throws Exception {
        NewCustomer customer = registerCustomer();
        String locker = rentLocker(customer);
        surrender(customer.token(), locker).andExpect(status().isOk());
        String manager = staffLogin(BRANCH_MANAGER);

        Callable<Integer> approve = () -> review(manager, locker, true, null).andReturn().getResponse().getStatus();
        Callable<Integer> reject = () -> review(manager, locker, false, "No").andReturn().getResponse().getStatus();
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            long ok = 0;
            for (var f : pool.invokeAll(List.of(approve, reject, approve, reject))) {
                if (f.get() == 200) ok++;
            }
            assertThat(ok).isEqualTo(1);
        } finally {
            pool.shutdown();
        }
    }
}
