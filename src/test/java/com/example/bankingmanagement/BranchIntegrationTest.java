package com.example.bankingmanagement;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Employees see and serve only the customers of their own branch. The seeded demo customers (Alice has one
 * of almost everything) and staff are in the Main Branch, so each test adds another branch and tries to
 * reach them from there. It has its own database, because the other tests expect a single branch.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:branches;DB_CLOSE_DELAY=-1;MODE=MySQL")
class BranchIntegrationTest extends ApiTestSupport {

    private static final String ALICE_SAVINGS = "100100000001";
    private static final String ALICE_CURRENT = "100100000002";
    private static final String MAIN_IFSC = "NOVA0001001";

    /** Every list that shows customers' data to staff. */
    private static final String[] STAFF_LISTS = {
            "/api/customers", "/api/accounts", "/api/transactions", "/api/approvals", "/api/loans",
            "/api/fds", "/api/rds", "/api/sips", "/api/swps", "/api/insurance/policies", "/api/insurance/claims",
            "/api/cards", "/api/credit-cards", "/api/beneficiaries", "/api/nominees", "/api/lockers",
            "/api/forex/wallets", "/api/upi", "/api/support/tickets", "/api/bills", "/api/standing-instructions",
            "/api/external-transfers", "/api/cheques/books", "/api/accounts/pending", "/api/lockers/surrender-requests"
    };

    @Autowired
    JdbcTemplate jdbc;

    String admin;
    long pune;
    String puneManager;
    String mainManager;

    @BeforeEach
    void addPuneBranch() throws Exception {
        admin = staffLogin("admin@bank.com", "Admin@123");
        mainManager = staffLogin(BRANCH_MANAGER);
        pune = addBranch();
        puneManager = staffLogin(addEmployee("BRANCH_MANAGER", pune).getString("email"));
    }

    private static JSONObject branch(String name, String ifsc) {
        return new JSONObject().put("name", name).put("city", "Pune").put("ifscCode", ifsc);
    }

    private long addBranch() throws Exception {
        String tag = String.format("%06d", ThreadLocalRandom.current().nextInt(100_000, 1_000_000));
        return body(postJson("/api/branches", admin, branch("Pune " + tag, "NOVA0" + tag))
                .andExpect(status().isCreated()).andReturn()).getLong("id");
    }

    private JSONObject newEmployee(String role, Long branchId) {
        return new JSONObject().put("fullName", "Test " + role).put("password", STAFF_PASSWORD).put("department", "Test")
                .put("email", UUID.randomUUID() + "@bank.com").put("designation", role).put("branchId", branchId);
    }

    private JSONObject addEmployee(String role, long branchId) throws Exception {
        return body(postJson("/api/employees", admin, newEmployee(role, branchId)).andExpect(status().isCreated()).andReturn());
    }

    private ResultActions call(String method, String token, String url, JSONObject payload) throws Exception {
        var request = request(HttpMethod.valueOf(method), url).header("Authorization", "Bearer " + token);
        if (payload != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(payload.toString());
        }
        return mockMvc.perform(request);
    }

    private ResultActions getAs(String token, String url) throws Exception {
        return call("GET", token, url, null);
    }

    private String openAccount(NewCustomer customer, String manager) throws Exception {
        String account = applyForAccount(customer, 0, null);
        reviewAccount(manager, account, true, null).andExpect(status().isOk());
        return account;
    }

    private long idOf(String table, String email) {
        return jdbc.queryForObject("SELECT id FROM " + table + " WHERE email = ?", Long.class, email);
    }

    private long aliceId() {
        return idOf("customers", "alice@bank.com");
    }

    @Test
    void existingPeopleStartInTheMainBranch() throws Exception {
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM users u LEFT JOIN branches b ON b.id = u.branch_id"
                + " WHERE u.email IN ('teller@bank.com', 'branch.manager@bank.com') AND b.name = 'Main Branch'", Integer.class)).isEqualTo(2);
        getAs(mainManager, "/api/customers/" + aliceId()).andExpect(status().isOk())
                .andExpect(jsonPath("$.branchName").value("Main Branch"))
                .andExpect(jsonPath("$.ifscCode").value(MAIN_IFSC));
    }

    @Test
    void listsShowOnlyTheEmployeesOwnBranch() throws Exception {
        for (String url : STAFF_LISTS) {
            getAs(puneManager, url).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        }
        // The same lists aren't empty for everyone: the demo data shows up in its own branch.
        for (int i = 0; i < 19; i++) {
            assertThat(body(getAs(mainManager, STAFF_LISTS[i]).andExpect(status().isOk()).andReturn()).getInt("totalElements"))
                    .as(STAFF_LISTS[i]).isPositive();
        }

        NewCustomer customer = registerCustomer(pune);
        String account = applyForAccount(customer, 0, null);
        getAs(puneManager, "/api/accounts/pending").andExpect(jsonPath("$.content[*].accountNumber").value(hasItem(account)));
        getAs(mainManager, "/api/accounts/pending?size=200").andExpect(jsonPath("$.content[*].accountNumber").value(not(hasItem(account))));
        getAs(puneManager, "/api/customers").andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void anotherBranchsManagerCantOpenOrDecideAnything() throws Exception {
        long alice = aliceId();
        long card = jdbc.queryForObject("SELECT MIN(id) FROM debit_cards WHERE customer_id = ?", Long.class, alice);
        long creditCard = jdbc.queryForObject("SELECT MIN(id) FROM credit_cards WHERE customer_id = ?", Long.class, alice);
        JSONObject approve = new JSONObject().put("approve", true).put("remarks", "ok");
        JSONObject reject = new JSONObject().put("approve", false).put("remarks", "no");
        JSONObject profile = new JSONObject().put("fullName", "Changed").put("phone", "9000000001").put("address", "X");
        String waiting = applyForAccount(registerCustomer(mainBranch()), 0, null);

        Object[][] calls = {
                {"GET", "/api/customers/" + alice, null},
                {"PUT", "/api/customers/" + alice, profile},
                {"DELETE", "/api/customers/" + alice, null},
                {"PATCH", "/api/customers/" + alice + "/branch", new JSONObject().put("branchId", pune)},
                {"GET", "/api/accounts/" + ALICE_SAVINGS, null},
                {"GET", "/api/accounts/customer/" + alice, null},
                {"PATCH", "/api/accounts/" + ALICE_SAVINGS + "/status", new JSONObject().put("status", "FROZEN")},
                {"PATCH", "/api/accounts/" + waiting + "/review", approve},
                {"PATCH", "/api/accounts/" + waiting + "/review", reject},
                {"POST", "/api/accounts", new JSONObject().put("customerId", alice).put("accountType", "SAVINGS")},
                {"POST", "/api/accounts/" + ALICE_SAVINGS + "/joint-holders", new JSONObject().put("customerId", alice)},
                {"POST", "/api/transactions/withdraw", new JSONObject().put("accountNumber", ALICE_SAVINGS).put("amount", 1)},
                {"GET", "/api/transactions/account/" + ALICE_SAVINGS, null},
                {"GET", "/api/statements/account/" + ALICE_SAVINGS + "/csv", null},
                {"GET", "/api/statements/account/" + ALICE_SAVINGS + "/pdf", null},
                {"GET", "/api/statements/loan/LN-SEED-0002/amortization/pdf", null},
                {"GET", "/api/statements/tax-certificate/" + alice + "/pdf", null},
                {"PATCH", "/api/loans/LN-SEED-0003/review", approve},
                {"PATCH", "/api/loans/LN-SEED-0003/review", reject},
                {"POST", "/api/approvals/loans/LN-SEED-0003", null},
                {"POST", "/api/approvals/transfers", new JSONObject().put("fromAccountNumber", ALICE_CURRENT)
                        .put("toAccountNumber", ALICE_SAVINGS).put("amount", 100)},
                {"PATCH", "/api/approvals/APR-SEED-0001/review", approve},
                {"PATCH", "/api/approvals/APR-SEED-0001/review", reject},
                {"PATCH", "/api/insurance/claims/CLM-SEED-0001/review", approve},
                {"PATCH", "/api/insurance/claims/CLM-SEED-0001/review", reject},
                {"PATCH", "/api/cards/" + card + "/status", new JSONObject().put("status", "BLOCKED")},
                {"GET", "/api/credit-cards/" + creditCard + "/statements", null},
                {"POST", "/api/credit-cards/" + creditCard + "/generate-statement", null},
                {"GET", "/api/lockers/LKR-SEED01/logs", null},
                {"POST", "/api/lockers/LKR-SEED01/access", new JSONObject()},
                {"POST", "/api/lockers/LKR-SEED01/surrender", null},
                {"POST", "/api/lockers/allocate", new JSONObject().put("linkedAccountNumber", ALICE_SAVINGS).put("size", "SMALL")},
                {"PATCH", "/api/support/tickets/TKT-SEED-0001/resolve", new JSONObject().put("status", "RESOLVED").put("resolutionNotes", "x")},
        };
        for (Object[] c : calls) {
            call((String) c[0], puneManager, (String) c[1], (JSONObject) c[2])
                    .andExpect(result -> assertThat(result.getResponse().getStatus()).as(c[0] + " " + c[1]).isEqualTo(403))
                    .andExpect(jsonPath("$.message").value(containsString("another branch")));
        }
        reviewAccount(mainManager, waiting, true, null).andExpect(status().isOk());
    }

    private long mainBranch() {
        return jdbc.queryForObject("SELECT id FROM branches WHERE ifsc_code = ?", Long.class, MAIN_IFSC);
    }

    @Test
    void moneyMovesBetweenBranchesWithoutShowingTheOtherSidesBalance() throws Exception {
        NewCustomer sender = registerCustomer(mainBranch());
        NewCustomer receiver = registerCustomer(pune);
        String from = openAccount(sender, mainManager);
        String to = openAccount(receiver, puneManager);
        cashDeposit(from, "1000.00");

        postJson("/api/transactions/transfer", sender.token(), new JSONObject()
                .put("fromAccountNumber", from).put("toAccountNumber", to).put("amount", 400))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.balanceAfter").value(600.0));
        assertThat(balance(receiver.token(), to)).isEqualByComparingTo("400");

        // Both branches see the transfer, but the balance on it is the sender's.
        for (String token : new String[]{puneManager, receiver.token()}) {
            getAs(token, "/api/transactions/account/" + to).andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].amount").value(400.0))
                    .andExpect(jsonPath("$.content[0].balanceAfter").isEmpty());
        }
        getAs(receiver.token(), "/api/statements/account/" + to + "/csv").andExpect(status().isOk())
                .andExpect(content().string(not(containsString("600.00"))));
        getAs(mainManager, "/api/transactions/account/" + from)
                .andExpect(jsonPath("$.content[0].balanceAfter").value(600.0));
    }

    @Test
    void aTellerCanTakeADepositForAnyBranchButNothingElse() throws Exception {
        String account = openAccount(registerCustomer(pune), puneManager);
        String mainTeller = staffLogin(TELLER);
        JSONObject cash = new JSONObject().put("accountNumber", account).put("amount", 250);

        postJson("/api/transactions/deposit", mainTeller, cash).andExpect(status().isCreated())
                .andExpect(jsonPath("$.balanceAfter").isEmpty());
        postJson("/api/transactions/withdraw", mainTeller, cash).andExpect(status().isForbidden());
        getAs(mainTeller, "/api/accounts?size=200").andExpect(jsonPath("$.content[*].accountNumber").value(not(hasItem(account))));

        String puneTeller = staffLogin(addEmployee("TELLER", pune).getString("email"));
        postJson("/api/transactions/withdraw", puneTeller, cash).andExpect(status().isCreated())
                .andExpect(jsonPath("$.balanceAfter").value(0.0));
        assertThat(balance(puneManager, account)).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void aHighValueTransferIsDecidedInTheSendersBranch() throws Exception {
        String to = openAccount(registerCustomer(mainBranch()), mainManager);
        String from = openAccount(registerCustomer(pune), puneManager);
        cashDeposit(from, "900.00");
        String teller = staffLogin(addEmployee("TELLER", pune).getString("email"));
        String number = body(postJson("/api/approvals/transfers", teller, new JSONObject()
                .put("fromAccountNumber", from).put("toAccountNumber", to).put("amount", 900))
                .andExpect(status().isCreated()).andReturn()).getString("requestNumber");

        getAs(mainManager, "/api/approvals?size=200").andExpect(jsonPath("$.content[*].requestNumber").value(not(hasItem(number))));
        JSONObject approve = new JSONObject().put("approve", true);
        call("PATCH", mainManager, "/api/approvals/" + number + "/review", approve).andExpect(status().isForbidden());
        call("PATCH", puneManager, "/api/approvals/" + number + "/review", approve).andExpect(status().isOk());
        assertThat(balance(mainManager, to)).isEqualByComparingTo("900");
    }

    @Test
    void movingACustomerMovesTheirAccountsAndWaitingRequests() throws Exception {
        NewCustomer customer = registerCustomer(mainBranch());
        String account = applyForAccount(customer, 0, null);
        JSONObject toPune = new JSONObject().put("branchId", pune);
        String url = "/api/customers/" + customer.customerId() + "/branch";

        call("PATCH", customer.token(), url, toPune).andExpect(status().isForbidden());
        call("PATCH", admin, url, toPune).andExpect(status().isForbidden());
        call("PATCH", mainManager, url, toPune).andExpect(status().isOk()).andExpect(jsonPath("$.branchId").value(pune));

        getAs(mainManager, "/api/customers/" + customer.customerId()).andExpect(status().isForbidden());
        reviewAccount(mainManager, account, true, null).andExpect(status().isForbidden());
        reviewAccount(puneManager, account, true, null).andExpect(status().isOk());
        getAs(customer.token(), "/api/notifications")
                .andExpect(jsonPath("$.content[*].title").value(hasItem("Your branch has changed")));
    }

    @Test
    void aJointAccountStaysWithItsMainHoldersBranch() throws Exception {
        NewCustomer owner = registerCustomer(mainBranch());
        NewCustomer second = registerCustomer(pune);
        String account = openAccount(owner, mainManager);
        JSONObject holder = new JSONObject().put("customerId", second.customerId());
        postJson("/api/accounts/" + account + "/joint-holders", mainManager, holder).andExpect(status().isForbidden());
        postJson("/api/accounts/" + account + "/joint-holders", owner.token(), holder).andExpect(status().is2xxSuccessful());

        getAs(second.token(), "/api/accounts/" + account).andExpect(status().isOk());
        getAs(puneManager, "/api/accounts/customer/" + second.customerId()).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        getAs(puneManager, "/api/accounts/" + account).andExpect(status().isForbidden());
    }

    @Test
    void movingAnEmployeeAppliesToTheirCurrentSignIn() throws Exception {
        JSONObject teller = addEmployee("TELLER", pune);
        String token = staffLogin(teller.getString("email"));
        getAs(token, "/api/accounts").andExpect(jsonPath("$.totalElements").value(0));
        call("PUT", admin, "/api/employees/" + teller.getLong("id") + "/permissions", new JSONObject().put("branchId", mainBranch()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.branchName").value("Main Branch"))
                .andExpect(jsonPath("$.permissions[0]").value("PROCESS_TRANSACTIONS"));
        getAs(token, "/api/accounts").andExpect(jsonPath("$.content[*].accountNumber").value(hasItem(ALICE_SAVINGS)));
    }

    @Test
    void anEmployeeWithoutABranchSeesNothing() throws Exception {
        String email = addEmployee("BRANCH_MANAGER", pune).getString("email");
        String token = staffLogin(email);
        jdbc.update("UPDATE users SET branch_id = NULL WHERE email = ?", email);
        for (String url : STAFF_LISTS) {
            getAs(token, url).andExpect(status().isForbidden());
        }
        getAs(token, "/api/accounts/" + ALICE_SAVINGS).andExpect(status().isForbidden());
    }

    @Test
    void theAdminManagesEveryBranchButDoesNoCustomerWork() throws Exception {
        for (String url : STAFF_LISTS) {
            getAs(admin, url).andExpect(status().isForbidden());
        }
        String account = applyForAccount(registerCustomer(pune), 0, null);
        reviewAccount(admin, account, true, null).andExpect(status().isForbidden());
        postJson("/api/transactions/deposit", admin, new JSONObject().put("accountNumber", ALICE_SAVINGS).put("amount", 1))
                .andExpect(status().isForbidden());
        getAs(admin, "/api/branches").andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + pune + ")].customerCount").value(1))
                .andExpect(jsonPath("$[?(@.id == " + pune + ")].managerNames[0]").value("Test BRANCH_MANAGER"));
    }

    @Test
    void reportsCoverTheEmployeesBranchAndTheWholeBankForTheAdmin() throws Exception {
        NewCustomer customer = registerCustomer(pune);
        cashDeposit(openAccount(customer, puneManager), "123.00");
        // Asked one after the other, so a cached answer for one branch would show up in the next.
        int main = body(getAs(mainManager, "/api/reports/summary").andReturn()).getInt("totalCustomers");
        getAs(puneManager, "/api/reports/summary").andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCustomers").value(1))
                .andExpect(jsonPath("$.totalEmployees").value(1))
                .andExpect(jsonPath("$.totalAccounts").value(1))
                .andExpect(jsonPath("$.totalTransactions").value(1))
                .andExpect(jsonPath("$.totalBankBalance").value(123.0));
        assertThat(body(getAs(admin, "/api/reports/summary").andReturn()).getInt("totalCustomers")).isGreaterThan(main);
        getAs(customer.token(), "/api/reports/summary").andExpect(status().isForbidden());
        getAs(staffLogin(TELLER), "/api/reports/summary").andExpect(status().isForbidden());
    }

    @Test
    void onlyTheAdminManagesBranches() throws Exception {
        for (String token : new String[]{mainManager, registerCustomer(pune).token()}) {
            getAs(token, "/api/branches").andExpect(status().isForbidden());
            postJson("/api/branches", token, branch("Mine", "NOVA0999999")).andExpect(status().isForbidden());
            call("PUT", token, "/api/branches/" + pune, branch("Mine", "NOVA0999999")).andExpect(status().isForbidden());
        }
        postJson("/api/branches", admin, branch("Main branch", "NOVA0999999")).andExpect(status().isConflict());
        postJson("/api/branches", admin, branch("Copy", MAIN_IFSC)).andExpect(status().isConflict());
        postJson("/api/branches", admin, branch("Wrong bank", "HDFC0001234")).andExpect(status().isBadRequest());
    }

    @Test
    void aBranchClosesOnlyWhenNobodyIsLeftInIt() throws Exception {
        long empty = addBranch();
        JSONObject details = branch("Closing " + empty, "NOVA0C" + String.format("%05d", empty));
        call("PUT", admin, "/api/branches/" + empty, details.put("active", false)).andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        postJson("/api/employees", admin, newEmployee("TELLER", empty)).andExpect(status().isBadRequest());
        JSONArray open = new JSONArray(mockMvc.perform(request(HttpMethod.GET, "/api/public/branches"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(open.toString()).doesNotContain("Closing").contains("Main Branch");

        String tag = String.format("NOVA0P%05d", pune);
        call("PUT", admin, "/api/branches/" + pune, branch("Pune " + tag, tag).put("active", false)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("1 employee")));
        registerCustomer(pune);
        call("PUT", admin, "/api/branches/" + pune, branch("Pune " + tag, tag)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("IFSC")));
    }

    @Test
    void withSeveralBranchesOneMustBeChosen() throws Exception {
        postJson("/api/employees", admin, newEmployee("TELLER", null)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Choose a branch."));
        postJson("/api/auth/register", null, new JSONObject().put("fullName", "No Branch").put("email", "nobranch@example.com")
                .put("password", CUSTOMER_PASSWORD).put("phone", "9000000009").put("address", "Pune").put("panNumber", "ZZZZZ9999Z"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Choose a branch."));
        // Staff don't choose: a customer they add joins their own branch.
        postJson("/api/customers", puneManager, new JSONObject().put("fullName", "Walk In").put("email", UUID.randomUUID() + "@example.com")
                .put("phone", "8" + String.format("%09d", ThreadLocalRandom.current().nextInt(1_000_000_000)))
                .put("address", "Pune").put("panNumber", "WALKI" + String.format("%04d", pune) + "N"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.branchId").value(pune));
    }
}
