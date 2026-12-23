package com.example.bankingmanagement;

import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class BankingFlowIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @BeforeEach
    void setup() {
        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    private String loginAndGetToken(String email, String password) throws Exception {
        String payload = new JSONObject()
                .put("email", email)
                .put("password", password)
                .toString();

        // Customers sign in on /api/auth/login; staff and admins only on the staff portal.
        int customerPortal = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andReturn().getResponse().getStatus();
        String loginPath = customerPortal == 403 ? "/api/auth/staff/login" : "/api/auth/login";
        MvcResult result = mockMvc.perform(post(loginPath)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();

        return new JSONObject(result.getResponse().getContentAsString()).getString("token");
    }

    /** Asks for a HIGH_VALUE_TRANSFER code; tests run with app.otp.demo-mode=true so it comes back in the reply. */
    private String highValueOtp(String token, String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/otp/send")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("email", email).put("purpose", "HIGH_VALUE_TRANSFER").put("channel", "EMAIL").toString()))
                .andExpect(status().isOk())
                .andReturn();
        return new JSONObject(res.getResponse().getContentAsString()).getString("demoOtp");
    }

    @Test
    void publicUiAndSwaggerDocsAreAccessible() throws Exception {
        for (String page : new String[]{
                "/index.html", "/login.html", "/register.html", "/dashboard.html",
                "/accounts.html", "/transactions.html", "/customers.html",
                "/employees.html", "/loans.html", "/investments.html",
                "/insurance.html", "/cards-beneficiaries.html",
                "/payments.html", "/services.html", "/approvals.html", "/notifications.html"
        }) {
            mockMvc.perform(get(page))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi").exists());

        String contactPayload = new JSONObject()
                .put("name", "Meera Nair")
                .put("email", "meera@example.com")
                .put("subject", "Home Loan Inquiry")
                .put("message", "Please share current interest rate options.")
                .toString();
        mockMvc.perform(post("/api/public/contact")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(contactPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.referenceNumber", startsWith("INQ-")))
                .andExpect(jsonPath("$.message").isNotEmpty());

        mockMvc.perform(post("/api/public/contact")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"email\":\"bad\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void loginRejectsInvalidCredentialsAndBasicAuthIsOff() throws Exception {
        String badPayload = new JSONObject()
                .put("email", "admin@bank.com")
                .put("password", "WrongPassword")
                .toString();

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(badPayload))
                .andExpect(status().isUnauthorized());

        // HTTP Basic is switched off: only a JWT from the login endpoints works.
        mockMvc.perform(get("/api/customers?page=0&size=5")
                        .with(httpBasic("branch.manager@bank.com", "Emp@123")))
                .andExpect(status().isForbidden());

        String managerToken = loginAndGetToken("branch.manager@bank.com", "Emp@123");
        mockMvc.perform(get("/api/customers?page=0&size=5")
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(greaterThanOrEqualTo(2))));

        // Staff can't use the customer login, and customers can't use the staff portal.
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("email", "teller@bank.com").put("password", "Emp@123").toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/auth/staff/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("email", "bob@bank.com").put("password", "Customer@123").toString()))
                .andExpect(status().isForbidden());
    }

    @Test
    void customerRegistrationValidationAndDuplicateHandling() throws Exception {
        String invalidPayload = new JSONObject()
                .put("fullName", "")
                .put("email", "not-an-email")
                .put("password", "123")
                .put("phone", "123")
                .put("address", "")
                .put("panNumber", "")
                .toString();

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        String registerPayload = new JSONObject()
                .put("fullName", "Rohan Patel")
                .put("email", "rohan@testbank.com")
                .put("password", "Secret@123")
                .put("phone", "9988776655")
                .put("address", "MG Road, Pune")
                .put("panNumber", "ROHAN1234P")
                .toString();

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.token").isNotEmpty());

        // Duplicate email should return 409 Conflict
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload))
                .andExpect(status().isConflict());
    }

    @Test
    void roleAccessAccountLifecycleAndAtomicTransactions() throws Exception {
        String aliceToken = loginAndGetToken("alice@bank.com", "Customer@123");
        String adminToken = loginAndGetToken("branch.manager@bank.com", "Emp@123");
        String tellerToken = loginAndGetToken("teller@bank.com", "Emp@123");

        // Customer cannot access the staff-only /api/customers list
        mockMvc.perform(get("/api/customers")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isForbidden());

        // Customer can access own profile
        mockMvc.perform(get("/api/customers/me")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("alice@bank.com"));

        // A customer can't conjure an opening balance: it must come from one of their accounts.
        mockMvc.perform(post("/api/accounts")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("accountType", "SAVINGS").put("initialDeposit", 2000.00).toString()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/accounts")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("accountType", "SAVINGS").put("initialDeposit", 2000.00)
                                .put("fundingAccountNumber", "100100000003").toString()))
                .andExpect(status().isBadRequest());

        // Alice opens a new SAVINGS account with 2000.00 moved from her current account
        String openAccountPayload = new JSONObject()
                .put("accountType", "SAVINGS")
                .put("initialDeposit", 2000.00)
                .put("fundingAccountNumber", "100100000002")
                .toString();

        MvcResult openRes = mockMvc.perform(post("/api/accounts")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(openAccountPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();

        String newAccountNumber = new JSONObject(openRes.getResponse().getContentAsString())
                .getString("accountNumber");

        // A bank employee approves it, and the opening balance moves in
        mockMvc.perform(patch("/api/accounts/" + newAccountNumber + "/review")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("approve", true).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.balance").value(2000.00));

        // Deposit 500.00
        String depositPayload = new JSONObject()
                .put("accountNumber", newAccountNumber)
                .put("amount", 500.00)
                .put("description", "Bonus")
                .toString();

        // Cash deposits happen at the counter: customers are refused, the teller succeeds.
        mockMvc.perform(post("/api/transactions/deposit")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(depositPayload))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/transactions/deposit")
                        .header("Authorization", "Bearer " + tellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(depositPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.balanceAfter").value(2500.00));

        // Withdraw beyond balance fails with 400
        String overWithdraw = new JSONObject()
                .put("accountNumber", newAccountNumber)
                .put("amount", 99999.00)
                .toString();

        mockMvc.perform(post("/api/transactions/withdraw")
                        .header("Authorization", "Bearer " + tellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(overWithdraw))
                .andExpect(status().isBadRequest());

        // Capture Bob's balance before transfer so test is order-independent
        MvcResult bobBeforeRes = mockMvc.perform(get("/api/accounts/100100000003")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        double bobBefore = new JSONObject(bobBeforeRes.getResponse().getContentAsString()).getDouble("balance");

        // Transfer 1000.00 from Alice's new account to Bob's seeded account 100100000003
        String transferPayload = new JSONObject()
                .put("fromAccountNumber", newAccountNumber)
                .put("toAccountNumber", "100100000003")
                .put("amount", 1000.00)
                .put("description", "Dinner split")
                .put("otpCode", highValueOtp(aliceToken, "alice@bank.com"))
                .toString();

        mockMvc.perform(post("/api/transactions/transfer")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.balanceAfter").value(1500.00));

        // Verify Bob's account was credited by exactly 1000.00
        mockMvc.perform(get("/api/accounts/100100000003")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(bobBefore + 1000.00));

        // Paginated transaction history for the account
        mockMvc.perform(get("/api/transactions/account/" + newAccountNumber + "?page=0&size=5")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3));

        // Admin freezes the account, then deposit must fail with 400
        String freezePayload = new JSONObject().put("status", "FROZEN").toString();
        mockMvc.perform(patch("/api/accounts/" + newAccountNumber + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(freezePayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FROZEN"));

        mockMvc.perform(post("/api/transactions/deposit")
                        .header("Authorization", "Bearer " + tellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(depositPayload))
                .andExpect(status().isBadRequest());
    }

    @Test
    void employeePermissionsAndBankingProductsEndToEnd() throws Exception {
        String adminToken = loginAndGetToken("admin@bank.com", "Admin@123");
        String tellerToken = loginAndGetToken("teller@bank.com", "Emp@123");
        String loanOfficerToken = loginAndGetToken("loan.officer@bank.com", "Emp@123");
        String wealthOfficerToken = loginAndGetToken("wealth.officer@bank.com", "Emp@123");
        String aliceToken = loginAndGetToken("alice@bank.com", "Customer@123");

        // 1. Admin creates a new Employee with ONLY MANAGE_LOANS permission
        String empPayload = new JSONObject()
                .put("fullName", "Kiran Rao")
                .put("email", "kiran.emp@bank.com")
                .put("password", "Emp@12345")
                .put("department", "Loans")
                .put("designation", "LOAN_OFFICER")
                .put("permissions", new org.json.JSONArray().put("MANAGE_LOANS"))
                .toString();

        MvcResult empRes = mockMvc.perform(post("/api/employees")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(empPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("EMPLOYEE"))
                .andReturn();

        long empId = new JSONObject(empRes.getResponse().getContentAsString()).getLong("id");
        String kiranToken = loginAndGetToken("kiran.emp@bank.com", "Emp@12345");

        // Kiran has MANAGE_LOANS only -> forbidden on customers, insurance, investments, employees
        mockMvc.perform(get("/api/customers").header("Authorization", "Bearer " + kiranToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/fds").header("Authorization", "Bearer " + kiranToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/employees").header("Authorization", "Bearer " + kiranToken))
                .andExpect(status().isForbidden());

        // Teller only works the cash counter: no customer list and no reports.
        mockMvc.perform(get("/api/customers").header("Authorization", "Bearer " + tellerToken))
                .andExpect(status().isForbidden());
        String csoToken = loginAndGetToken("cso@bank.com", "Emp@123");
        mockMvc.perform(get("/api/customers").header("Authorization", "Bearer " + csoToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/reports/summary").header("Authorization", "Bearer " + tellerToken))
                .andExpect(status().isForbidden());

        // Loan Officer has VIEW_REPORTS
        mockMvc.perform(get("/api/reports/summary").header("Authorization", "Bearer " + loanOfficerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCustomers").isNumber());

        // 2. Loans: Alice applies, Kiran (MANAGE_LOANS) approves & disburses, Alice pays EMI
        String loanReq = new JSONObject()
                .put("linkedAccountNumber", "100100000002")
                .put("loanType", "EDUCATION")
                .put("principalAmount", 12000.00)
                .put("tenureMonths", 12)
                .put("purpose", "Certification")
                .toString();

        MvcResult loanApplyRes = mockMvc.perform(post("/api/loans/apply")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loanReq))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();

        String loanNumber = new JSONObject(loanApplyRes.getResponse().getContentAsString()).getString("loanNumber");

        mockMvc.perform(patch("/api/loans/" + loanNumber + "/review")
                        .header("Authorization", "Bearer " + kiranToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("approve", true).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        mockMvc.perform(post("/api/loans/" + loanNumber + "/pay-emi")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emisPaid").value(1));

        // 3. FD, SIP, SWP lifecycle
        String fdReq = new JSONObject()
                .put("linkedAccountNumber", "100100000002")
                .put("principalAmount", 5000.00)
                .put("tenureMonths", 12)
                .toString();

        MvcResult fdRes = mockMvc.perform(post("/api/fds")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(fdReq))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andReturn();

        String fdNumber = new JSONObject(fdRes.getResponse().getContentAsString()).getString("fdNumber");
        mockMvc.perform(post("/api/fds/" + fdNumber + "/withdraw")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("BROKEN"));

        String sipReq = new JSONObject()
                .put("linkedAccountNumber", "100100000002")
                .put("fundName", "Bluechip Fund")
                .put("monthlyAmount", 1000.00)
                .put("totalInstallments", 6)
                .toString();

        MvcResult sipRes = mockMvc.perform(post("/api/sips")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sipReq))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.installmentsPaid").value(1))
                .andReturn();

        String sipNumber = new JSONObject(sipRes.getResponse().getContentAsString()).getString("sipNumber");
        mockMvc.perform(post("/api/sips/" + sipNumber + "/installment")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.installmentsPaid").value(2));

        String swpReq = new JSONObject()
                .put("linkedAccountNumber", "100100000002")
                .put("fundName", "Income Fund")
                .put("initialCorpus", 10000.00)
                .put("withdrawalAmount", 2000.00)
                .put("frequency", "MONTHLY")
                .toString();

        MvcResult swpRes = mockMvc.perform(post("/api/swps")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(swpReq))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.remainingCorpus").value(10000.00))
                .andReturn();

        String swpNumber = new JSONObject(swpRes.getResponse().getContentAsString()).getString("swpNumber");
        // The first payout is due next month, so paying it today is refused.
        mockMvc.perform(post("/api/swps/" + swpNumber + "/payout")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isBadRequest());

        // 4. Insurance Policy & Claim + Dynamic Permission Update
        String polReq = new JSONObject()
                .put("linkedAccountNumber", "100100000002")
                .put("insuranceType", "TERM")
                .put("coverageAmount", 100000.00)
                .put("tenureYears", 10)
                .toString();

        MvcResult polRes = mockMvc.perform(post("/api/insurance/policies")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(polReq))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andReturn();

        String policyNumber = new JSONObject(polRes.getResponse().getContentAsString()).getString("policyNumber");

        MvcResult clmRes = mockMvc.perform(post("/api/insurance/policies/" + policyNumber + "/claims")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("claimAmount", 5000.00).put("reason", "Medical").toString()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andReturn();

        String claimNumber = new JSONObject(clmRes.getResponse().getContentAsString()).getString("claimNumber");

        // Kiran lacks MANAGE_INSURANCE -> 403
        mockMvc.perform(patch("/api/insurance/claims/" + claimNumber + "/review")
                        .header("Authorization", "Bearer " + kiranToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("approve", true).put("approvedAmount", 5000.00).toString()))
                .andExpect(status().isForbidden());

        // Admin grants MANAGE_INSURANCE to Kiran -> now succeeds
        mockMvc.perform(put("/api/employees/" + empId + "/permissions")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject()
                                .put("permissions", new org.json.JSONArray().put("MANAGE_LOANS").put("MANAGE_INSURANCE"))
                                .toString()))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/insurance/claims/" + claimNumber + "/review")
                        .header("Authorization", "Bearer " + kiranToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("approve", true).put("approvedAmount", 4500.00).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.approvedAmount").value(4500.00));

        // Wealth officer also has MANAGE_INVESTMENTS
        mockMvc.perform(get("/api/sips").header("Authorization", "Bearer " + wealthOfficerToken))
                .andExpect(status().isOk());

        // 5. Debit Cards & Beneficiaries
        MvcResult cardRes = mockMvc.perform(post("/api/cards")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("linkedAccountNumber", "100100000002").put("dailyLimit", 30000.00).toString()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.maskedCardNumber", startsWith("**** **** **** ")))
                .andReturn();

        long cardId = new JSONObject(cardRes.getResponse().getContentAsString()).getLong("id");
        mockMvc.perform(patch("/api/cards/" + cardId + "/status")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("status", "BLOCKED").toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("BLOCKED"));

        MvcResult benRes = mockMvc.perform(post("/api/beneficiaries")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject()
                                .put("beneficiaryName", "Test Payee")
                                .put("accountNumber", "100100000003")
                                .put("bankName", "NovaBank")
                                .put("ifscCode", "NOVA0001001")
                                .toString()))
                .andExpect(status().isCreated())
                .andReturn();

        long benId = new JSONObject(benRes.getResponse().getContentAsString()).getLong("id");
        mockMvc.perform(delete("/api/beneficiaries/" + benId)
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isNoContent());
    }

    @Test
    void enterprise15FeaturesEndToEnd() throws Exception {
        String adminToken = loginAndGetToken("admin@bank.com", "Admin@123");
        String tellerToken = loginAndGetToken("teller@bank.com", "Emp@123");
        String loanOfficerToken = loginAndGetToken("loan.officer@bank.com", "Emp@123");
        String aliceToken = loginAndGetToken("alice@bank.com", "Customer@123");
        String bobToken = loginAndGetToken("bob@bank.com", "Customer@123");

        // 1. 2FA OTP login & High-Value Transfer OTP
        mockMvc.perform(patch("/api/auth/2fa")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("enabled", true).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.twoFactorEnabled").value(true));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("email", "alice@bank.com").put("password", "Customer@123").toString()))
                .andExpect(status().isForbidden());

        MvcResult loginOtpRes = mockMvc.perform(post("/api/auth/otp/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("email", "alice@bank.com").put("purpose", "LOGIN").toString()))
                .andExpect(status().isOk())
                .andReturn();
        String loginOtp = new JSONObject(loginOtpRes.getResponse().getContentAsString()).getString("demoOtp");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("email", "alice@bank.com").put("password", "Customer@123").put("otpCode", loginOtp).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());

        // Turning 2FA off needs the current password, so a stolen session can't switch it off.
        mockMvc.perform(patch("/api/auth/2fa")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("enabled", false).toString()))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/auth/2fa")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("enabled", false).put("currentPassword", "Customer@123").toString()))
                .andExpect(status().isOk());

        // High-value transfer (>= 50,000) requires OTP
        String highValTxNoOtp = new JSONObject()
                .put("fromAccountNumber", "100100000002")
                .put("toAccountNumber", "100100000003")
                .put("amount", 50000.00)
                .toString();
        mockMvc.perform(post("/api/transactions/transfer")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(highValTxNoOtp))
                .andExpect(status().isForbidden());

        MvcResult hvOtpRes = mockMvc.perform(post("/api/otp/send")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("email", "alice@bank.com").put("purpose", "HIGH_VALUE_TRANSFER").put("channel", "SMS").toString()))
                .andExpect(status().isOk())
                .andReturn();
        String hvOtp = new JSONObject(hvOtpRes.getResponse().getContentAsString()).getString("demoOtp");

        mockMvc.perform(post("/api/transactions/transfer")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject()
                                .put("fromAccountNumber", "100100000002")
                                .put("toAccountNumber", "100100000003")
                                .put("amount", 50000.00)
                                .put("otpCode", hvOtp)
                                .toString()))
                .andExpect(status().isCreated());

        // 2. Maker-Checker Dual Control (Teller submits, self-approval blocked, Loan Officer CHECKER approves)
        MvcResult aprRes = mockMvc.perform(post("/api/approvals/transfers")
                        .header("Authorization", "Bearer " + tellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject()
                                .put("fromAccountNumber", "100100000003")
                                .put("toAccountNumber", "100100000002")
                                .put("amount", 5000.00)
                                .put("description", "Dual control test")
                                .toString()))
                .andExpect(status().isCreated())
                .andReturn();
        String aprNumber = new JSONObject(aprRes.getResponse().getContentAsString()).getString("requestNumber");

        mockMvc.perform(patch("/api/approvals/" + aprNumber + "/review")
                        .header("Authorization", "Bearer " + tellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("approve", true).toString()))
                .andExpect(status().isForbidden());

        String opsManagerToken = loginAndGetToken("ops.manager@bank.com", "Emp@123");
        mockMvc.perform(patch("/api/approvals/" + aprNumber + "/review")
                        .header("Authorization", "Bearer " + opsManagerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("approve", true).put("remarks", "Verified").toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        // 3. UPI & QR Payments
        mockMvc.perform(get("/api/upi/resolve?vpa=bob@novabank")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.qrPayload", startsWith("upi://pay?")));

        // Alice already sent ₹50,000 today, so even a small UPI payment needs a code now.
        JSONObject upiPay = new JSONObject()
                .put("fromAccountNumber", "100100000001")
                .put("toVpa", "bob@novabank")
                .put("amount", 200.00);
        mockMvc.perform(post("/api/upi/pay")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(upiPay.toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/upi/pay")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(upiPay.put("otpCode", highValueOtp(aliceToken, "alice@bank.com")).toString()))
                .andExpect(status().isCreated());

        // 4. External Transfers (IMPS instant + NEFT)
        mockMvc.perform(post("/api/external-transfers")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject()
                                .put("sourceAccountNumber", "100100000001")
                                .put("beneficiaryName", "External Vendor")
                                .put("destinationAccountNumber", "9988776655")
                                .put("destinationBankName", "ICICI Bank")
                                .put("routingCode", "ICIC0000123")
                                .put("rail", "IMPS")
                                .put("amount", 500.00)
                                .put("otpCode", highValueOtp(aliceToken, "alice@bank.com"))
                                .toString()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.clearingStatus").value("SETTLED"));

        // 5. Bill Payments & Standing Instructions
        mockMvc.perform(post("/api/bills/pay")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject()
                                .put("accountNumber", "100100000001")
                                .put("category", "ELECTRICITY")
                                .put("billerName", "BESCOM")
                                .put("consumerNumber", "C-9981")
                                .put("amount", 350.00)
                                .put("otpCode", highValueOtp(aliceToken, "alice@bank.com"))
                                .toString()))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/standing-instructions")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject()
                                .put("sourceAccountNumber", "100100000001")
                                .put("targetAccountNumber", "100100000003")
                                .put("amount", 100.00)
                                .put("frequency", "MONTHLY")
                                .toString()))
                .andExpect(status().isCreated());

        // 6. Cheque Book, Stop Payment & Clear
        MvcResult bookRes = mockMvc.perform(post("/api/cheques/books")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("accountNumber", "100100000001").put("totalLeaves", 5).toString()))
                .andExpect(status().isCreated())
                .andReturn();
        long startLeaf = new JSONObject(bookRes.getResponse().getContentAsString()).getLong("startLeafNumber");

        mockMvc.perform(post("/api/cheques/" + startLeaf + "/stop")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("STOPPED"));

        mockMvc.perform(post("/api/cheques/clear")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("chequeNumber", String.valueOf(startLeaf + 1)).put("payeeName", "Vendor").put("amount", 250.00).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLEARED"));

        // 7. Credit Cards (Issue, Spend, Statement, Pay)
        MvcResult ccRes = mockMvc.perform(post("/api/credit-cards")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("linkedAccountNumber", "100100000001").put("creditLimit", 50000.00).toString()))
                .andExpect(status().isCreated())
                .andReturn();
        long ccId = new JSONObject(ccRes.getResponse().getContentAsString()).getLong("id");

        mockMvc.perform(post("/api/credit-cards/" + ccId + "/spend")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("amount", 1000.00).put("merchant", "Retail Store").toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rewardPoints").value(10));

        mockMvc.perform(post("/api/credit-cards/" + ccId + "/generate-statement")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalDue").value(1000.00));

        mockMvc.perform(post("/api/credit-cards/" + ccId + "/pay")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("amount", 1000.00).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outstandingBalance").value(0));

        // 8. Recurring Deposits (RD)
        MvcResult rdRes = mockMvc.perform(post("/api/rds")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("linkedAccountNumber", "100100000001").put("monthlyInstallment", 500.00).put("tenureMonths", 6).toString()))
                .andExpect(status().isCreated())
                .andReturn();
        String rdNum = new JSONObject(rdRes.getResponse().getContentAsString()).getString("rdNumber");

        mockMvc.perform(post("/api/rds/" + rdNum + "/installment")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.installmentsPaid").value(2));

        // 9. Lockers & Forex
        MvcResult lkrRes = mockMvc.perform(post("/api/lockers/allocate")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("linkedAccountNumber", "100100000001").put("size", "SMALL").toString()))
                .andExpect(status().isCreated())
                .andReturn();
        String lkrNum = new JSONObject(lkrRes.getResponse().getContentAsString()).getString("lockerNumber");

        mockMvc.perform(post("/api/lockers/" + lkrNum + "/access")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/forex/buy")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("linkedInrAccountNumber", "100100000001").put("currency", "EUR").put("amount", 912.00).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(10.00));

        // 10. Joint Account & Nominee
        mockMvc.perform(post("/api/accounts/100100000001/joint-holders")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("customerId", 2).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jointHolderNames", hasItem("Bob Verma")));

        mockMvc.perform(get("/api/accounts/100100000001")
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/nominees")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject()
                                .put("assetType", "ACCOUNT")
                                .put("assetReference", "100100000001")
                                .put("nomineeName", "Bob Verma")
                                .put("relationship", "Brother")
                                .put("sharePercentage", 100)
                                .toString()))
                .andExpect(status().isCreated());

        // 11. PDF / CSV Statements & Tax Certificate
        mockMvc.perform(get("/api/statements/account/100100000001/csv")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Reference,Type,SourceAccount")));

        mockMvc.perform(get("/api/statements/account/100100000001/pdf")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF));

        mockMvc.perform(get("/api/statements/loan/LN-SEED-0002/amortization/pdf")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF));

        mockMvc.perform(get("/api/statements/tax-certificate/1/pdf")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF));

        // 12. Notifications & Support Disputes
        mockMvc.perform(get("/api/notifications/unread-count")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount", greaterThanOrEqualTo(1)));

        MvcResult tktRes = mockMvc.perform(post("/api/support/tickets")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject()
                                .put("category", "CHARGEBACK")
                                .put("disputedAmount", 100.00)
                                .put("subject", "Duplicate charge")
                                .put("description", "Merchant charged twice")
                                .toString()))
                .andExpect(status().isCreated())
                .andReturn();
        String tktNum = new JSONObject(tktRes.getResponse().getContentAsString()).getString("ticketNumber");

        // Complaints are handled by customer service, not the cash counter.
        String supportToken = loginAndGetToken("cso@bank.com", "Emp@123");
        mockMvc.perform(patch("/api/support/tickets/" + tktNum + "/resolve")
                        .header("Authorization", "Bearer " + tellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("status", "RESOLVED").put("resolutionNotes", "Refunded").put("refundAmount", 100.00).toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/support/tickets/" + tktNum + "/resolve")
                        .header("Authorization", "Bearer " + supportToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("status", "RESOLVED").put("resolutionNotes", "Refunded").put("refundAmount", 100.00).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));

        // 13. Scheduled Batch Jobs (Admin)
        mockMvc.perform(post("/api/scheduler/run-daily")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.standingInstructionsExecuted", greaterThanOrEqualTo(1)));

        mockMvc.perform(post("/api/scheduler/run-monthly-interest")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.savingsAccountsCredited", greaterThanOrEqualTo(1)));

        // Savings interest is credited once a month: a second run is refused.
        mockMvc.perform(post("/api/scheduler/run-monthly-interest")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().is4xxClientError());

        // 14. Actuator, Prometheus & Custom Micrometer Metrics + Rate-Limit Headers
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        // Metrics are not public any more: anonymous scrapes are refused, the admin can read them.
        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/actuator/prometheus")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("bank_transfers_count_total")));

        mockMvc.perform(get("/actuator/metrics/bank.transfers.count")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/actuator/metrics/bank.transfers.count")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("bank.transfers.count"));

        mockMvc.perform(post("/api/auth/staff/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("email", "admin@bank.com").put("password", "Admin@123").toString()))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-RateLimit-Limit"))
                .andExpect(header().exists("X-RateLimit-Remaining"));
    }
}
