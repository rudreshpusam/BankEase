package com.example.bankingmanagement;

import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Core money movement: deposits, withdrawals, transfers, the high-value code rule and races. */
class MoneyFlowIntegrationTest extends ApiTestSupport {

    @Test
    void customersCannotDepositOrWithdrawCashButTellersCan() throws Exception {
        NewCustomer alice = registerCustomer();
        String account = openAccount(alice);

        postJson("/api/transactions/deposit", alice.token(), new JSONObject()
                .put("accountNumber", account).put("amount", 5000))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", containsString("can't deposit cash online")));
        postJson("/api/transactions/withdraw", alice.token(), new JSONObject()
                .put("accountNumber", account).put("amount", 1))
                .andExpect(status().isForbidden());

        cashDeposit(account, "5000.00");
        postJson("/api/transactions/withdraw", staffLogin(TELLER), new JSONObject()
                .put("accountNumber", account).put("amount", 1500))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.balanceAfter").value(3500.00));

        assertThat(balance(alice.token(), account)).isEqualByComparingTo("3500.00");
    }

    @Test
    void transfersMoveExactAmountsAndFailedTransfersChangeNothing() throws Exception {
        NewCustomer alice = registerCustomer();
        NewCustomer bob = registerCustomer();
        String aliceAccount = openAccount(alice);
        String bobAccount = openAccount(bob);
        cashDeposit(aliceAccount, "10000.00");

        // Not enough money: 400 and both balances stay the same.
        postJson("/api/transactions/transfer", alice.token(), new JSONObject()
                .put("fromAccountNumber", aliceAccount).put("toAccountNumber", bobAccount).put("amount", 20000))
                .andExpect(status().isBadRequest());
        assertThat(balance(alice.token(), aliceAccount)).isEqualByComparingTo("10000.00");
        assertThat(balance(bob.token(), bobAccount)).isEqualByComparingTo("0.00");

        // Bob can't spend from Alice's account, or even look at it.
        postJson("/api/transactions/transfer", bob.token(), new JSONObject()
                .put("fromAccountNumber", aliceAccount).put("toAccountNumber", bobAccount).put("amount", 100))
                .andExpect(status().isForbidden());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/accounts/" + aliceAccount)
                        .header("Authorization", "Bearer " + bob.token()))
                .andExpect(status().isForbidden());

        postJson("/api/transactions/transfer", alice.token(), new JSONObject()
                .put("fromAccountNumber", aliceAccount).put("toAccountNumber", bobAccount).put("amount", 1234.50))
                .andExpect(status().isCreated());
        assertThat(balance(alice.token(), aliceAccount)).isEqualByComparingTo("8765.50");
        assertThat(balance(bob.token(), bobAccount)).isEqualByComparingTo("1234.50");
    }

    @Test
    void openingBalanceMustComeFromTheCustomersOwnAccount() throws Exception {
        NewCustomer alice = registerCustomer();
        NewCustomer bob = registerCustomer();
        String aliceMain = openAccount(alice);
        String bobMain = openAccount(bob);
        cashDeposit(aliceMain, "6000.00");
        cashDeposit(bobMain, "6000.00");

        JSONObject unfunded = new JSONObject().put("accountType", "CURRENT").put("initialDeposit", 2000);
        postJson("/api/accounts", alice.token(), unfunded).andExpect(status().isBadRequest());
        postJson("/api/accounts", alice.token(), new JSONObject(unfunded.toString()).put("fundingAccountNumber", bobMain))
                .andExpect(status().isBadRequest());
        postJson("/api/accounts", alice.token(), new JSONObject(unfunded.toString()).put("initialDeposit", 9000).put("fundingAccountNumber", aliceMain))
                .andExpect(status().isBadRequest());

        String second = body(postJson("/api/accounts", alice.token(), new JSONObject(unfunded.toString()).put("fundingAccountNumber", aliceMain))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn()).getString("accountNumber");
        reviewAccount(staffLogin(BRANCH_MANAGER), second, true, null).andExpect(status().isOk());

        assertThat(balance(alice.token(), aliceMain)).isEqualByComparingTo("4000.00");
        assertThat(balance(alice.token(), second)).isEqualByComparingTo("2000.00");
        assertThat(balance(bob.token(), bobMain)).isEqualByComparingTo("6000.00");
    }

    @Test
    void paymentsThatAddUpToFiftyThousandADayNeedACode() throws Exception {
        NewCustomer alice = registerCustomer();
        NewCustomer bob = registerCustomer();
        String aliceAccount = openAccount(alice);
        String bobAccount = openAccount(bob);
        cashDeposit(aliceAccount, "100000.00");

        JSONObject first = new JSONObject().put("fromAccountNumber", aliceAccount).put("toAccountNumber", bobAccount).put("amount", 30000);
        postJson("/api/transactions/transfer", alice.token(), first).andExpect(status().isCreated());

        // ₹25,000 on its own is small, but together with the ₹30,000 it passes ₹50,000.
        JSONObject second = new JSONObject().put("fromAccountNumber", aliceAccount).put("toAccountNumber", bobAccount).put("amount", 25000);
        postJson("/api/transactions/transfer", alice.token(), second)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", containsString("one-time code")));
        postJson("/api/transactions/transfer", alice.token(), new JSONObject(second.toString()).put("otpCode", "000000"))
                .andExpect(status().isForbidden());

        String code = requestOtp(alice.token(), alice.email(), "HIGH_VALUE_TRANSFER");
        postJson("/api/transactions/transfer", alice.token(), new JSONObject(second.toString()).put("otpCode", code))
                .andExpect(status().isCreated());
        // A code works once.
        postJson("/api/transactions/transfer", alice.token(), new JSONObject(second.toString()).put("amount", 10).put("otpCode", code))
                .andExpect(status().isForbidden());

        assertThat(balance(alice.token(), aliceAccount)).isEqualByComparingTo("45000.00");
    }

    @Test
    void parallelWithdrawalsNeverOverdraw() throws Exception {
        NewCustomer alice = registerCustomer();
        String account = openAccount(alice);
        cashDeposit(account, "10000.00");
        String teller = staffLogin(TELLER);
        String payload = new JSONObject().put("accountNumber", account).put("amount", 2000).toString();

        List<Integer> statuses = runTogether(10, () -> mockMvc.perform(post("/api/transactions/withdraw")
                        .header("Authorization", "Bearer " + teller)
                        .contentType("application/json").content(payload))
                .andReturn().getResponse().getStatus());

        long ok = statuses.stream().filter(s -> s == 201).count();
        assertThat(statuses).allMatch(s -> s == 201 || s == 400 || s == 409);
        BigDecimal left = balance(alice.token(), account);
        assertThat(left).isGreaterThanOrEqualTo(BigDecimal.ZERO);
        assertThat(left).isEqualByComparingTo(new BigDecimal(10000 - 2000 * ok));
        assertThat(ok).isBetween(1L, 5L);
    }

    @Test
    void breakingTheSameDepositTwiceAtOncePaysOnce() throws Exception {
        NewCustomer alice = registerCustomer();
        String account = openAccount(alice);
        cashDeposit(account, "20000.00");

        String fdNumber = body(postJson("/api/fds", alice.token(), new JSONObject()
                .put("linkedAccountNumber", account).put("principalAmount", 10000).put("tenureMonths", 12))
                .andExpect(status().isCreated()).andReturn()).getString("fdNumber");
        assertThat(balance(alice.token(), account)).isEqualByComparingTo("10000.00");

        List<Integer> statuses = runTogether(6, () -> mockMvc.perform(post("/api/fds/" + fdNumber + "/withdraw")
                        .header("Authorization", "Bearer " + alice.token()))
                .andReturn().getResponse().getStatus());

        assertThat(statuses.stream().filter(s -> s == 200).count()).isEqualTo(1);
        assertThat(statuses).allMatch(s -> s == 200 || s == 400 || s == 409);
        BigDecimal after = balance(alice.token(), account);
        assertThat(after).isGreaterThan(new BigDecimal("10000.00"));
        assertThat(after).isLessThanOrEqualTo(new BigDecimal("20001.00"));
    }

    /** Starts all calls at the same moment and returns their HTTP statuses. */
    private static List<Integer> runTogether(int count, Callable<Integer> call) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(count);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return call.call();
                }));
            }
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> f : futures) {
                statuses.add(f.get());
            }
            return statuses;
        } finally {
            pool.shutdownNow();
        }
    }
}
