package com.example.bankingmanagement;

import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Shared helpers for the API tests. Each test makes its own customers, so the tests don't depend on
 * the seeded demo data or on the order they run in. Tests run with app.otp.demo-mode=true, so a
 * requested one-time code comes back in the reply.
 */
@SpringBootTest
abstract class ApiTestSupport {

    static final String TELLER = "teller@bank.com";
    static final String BRANCH_MANAGER = "branch.manager@bank.com";
    static final String STAFF_PASSWORD = "Emp@123";
    static final String CUSTOMER_PASSWORD = "Secret123";

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    record NewCustomer(String email, String token, long customerId) {
    }

    @BeforeEach
    void setUpMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    static JSONObject body(MvcResult result) throws Exception {
        return new JSONObject(result.getResponse().getContentAsString());
    }

    ResultActions postJson(String url, String token, JSONObject payload) throws Exception {
        var request = post(url).contentType(MediaType.APPLICATION_JSON).content(payload.toString());
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return mockMvc.perform(request);
    }

    String customerLogin(String email, String password) throws Exception {
        return body(postJson("/api/auth/login", null, new JSONObject().put("email", email).put("password", password))
                .andExpect(status().isOk()).andReturn()).getString("token");
    }

    String staffLogin(String email) throws Exception {
        return staffLogin(email, STAFF_PASSWORD);
    }

    String staffLogin(String email, String password) throws Exception {
        return body(postJson("/api/auth/staff/login", null, new JSONObject().put("email", email).put("password", password))
                .andExpect(status().isOk()).andReturn()).getString("token");
    }

    NewCustomer registerCustomer() throws Exception {
        return registerCustomer(null);
    }

    /** With no branch given, the customer joins the only open one. */
    NewCustomer registerCustomer(Long branchId) throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        String email = "cust-" + tag + "@example.com";
        String phone = "9" + String.format("%09d", ThreadLocalRandom.current().nextInt(1_000_000_000));
        StringBuilder pan = new StringBuilder();
        for (int i = 0; i < 5; i++) {
            pan.append((char) ('A' + ThreadLocalRandom.current().nextInt(26)));
        }
        pan.append(String.format("%04d", ThreadLocalRandom.current().nextInt(10_000)));
        pan.append((char) ('A' + ThreadLocalRandom.current().nextInt(26)));

        JSONObject reply = body(postJson("/api/auth/register", null, new JSONObject()
                .put("fullName", "Test Customer " + tag)
                .put("email", email)
                .put("password", CUSTOMER_PASSWORD)
                .put("phone", phone)
                .put("address", "12 Test Street, Pune")
                .put("panNumber", pan.toString())
                .put("branchId", branchId))
                .andExpect(status().isCreated()).andReturn());
        return new NewCustomer(email, reply.getString("token"), reply.getLong("customerId"));
    }

    /** The customer applies; the account stays PENDING. */
    String applyForAccount(NewCustomer customer, int openingBalance, String fundingAccount) throws Exception {
        return body(postJson("/api/accounts", customer.token(), new JSONObject()
                .put("accountType", "SAVINGS").put("initialDeposit", openingBalance).put("fundingAccountNumber", fundingAccount))
                .andExpect(status().isCreated()).andReturn()).getString("accountNumber");
    }

    ResultActions reviewAccount(String token, String accountNumber, boolean approve, String remarks) throws Exception {
        return mockMvc.perform(patch("/api/accounts/" + accountNumber + "/review")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(new JSONObject().put("approve", approve).put("remarks", remarks).toString()));
    }

    /** An account that is ready to use: the customer applies and the Branch Manager approves. */
    String openAccount(NewCustomer customer) throws Exception {
        String accountNumber = applyForAccount(customer, 0, null);
        reviewAccount(staffLogin(BRANCH_MANAGER), accountNumber, true, null).andExpect(status().isOk());
        return accountNumber;
    }

    void cashDeposit(String accountNumber, String amount) throws Exception {
        postJson("/api/transactions/deposit", staffLogin(TELLER), new JSONObject()
                .put("accountNumber", accountNumber).put("amount", new BigDecimal(amount)).put("description", "Cash"))
                .andExpect(status().isCreated());
    }

    BigDecimal balance(String token, String accountNumber) throws Exception {
        return new BigDecimal(body(mockMvc.perform(get("/api/accounts/" + accountNumber)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn()).get("balance").toString());
    }

    String requestOtp(String token, String email, String purpose) throws Exception {
        return body(postJson("/api/otp/send", token, new JSONObject()
                .put("email", email).put("purpose", purpose).put("channel", "EMAIL"))
                .andExpect(status().isOk()).andReturn()).getString("demoOtp");
    }
}
