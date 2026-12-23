package com.example.bankingmanagement;

import com.example.bankingmanagement.model.*;
import com.example.bankingmanagement.repository.*;
import com.example.bankingmanagement.service.BankingSchedulerService;
import com.example.bankingmanagement.service.MissedJobsRunner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Missed batch jobs are caught up once, on the balances of the day they were due. Uses its own database. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:missed_jobs;DB_CLOSE_DELAY=-1;MODE=MySQL")
class MissedJobsIntegrationTest {

    private static final YearMonth THIS_MONTH = YearMonth.now();
    /** A moment in this month after both jobs were due. */
    private static final LocalDateTime NOW = THIS_MONTH.atDay(1).atTime(12, 0);
    private static final LocalDateTime LONG_AGO = NOW.minusMonths(6);

    @Autowired BankingSchedulerService scheduler;
    @Autowired MissedJobsRunner runner;
    @Autowired BatchRunRepository runs;
    @Autowired AccountRepository accounts;
    @Autowired TransactionRepository transactions;
    @Autowired CustomerRepository customers;
    @Autowired StandingInstructionRepository standings;

    @BeforeEach
    void noRunsRecorded() {
        // Accounts of earlier tests must not take part in later ones.
        accounts.findAll().forEach(a -> {
            a.setStatus(AccountStatus.FROZEN);
            accounts.save(a);
        });
        runs.deleteAll();
    }

    @Test
    void startUpRecordsTheDailyBatchAndSkipsInterestWhenNoAccountIsOldEnough() {
        account("0.00", LocalDateTime.now());
        runner.onStartUp();
        assertThat(runs.findFirstByJobOrderByPeriodDesc("DAILY_BATCH")).isPresent();
        scheduler.runMissedJobs(NOW);
        assertThat(interestRuns()).isEmpty();
    }

    @Test
    void missedInterestIsPaidOnceOnTheBalanceOfTheFirst() {
        Account acc = account("12000.00", LONG_AGO);
        // 5000 came in and 1000 went out after the job was due: neither counts.
        move(acc, "5000.00", true, NOW.minusHours(1), "Cash");
        move(acc, "1000.00", false, NOW.minusHours(1), "Cash");
        assertThat(balance(acc)).isEqualByComparingTo("16000.00");

        scheduler.runMissedJobs(NOW);
        BigDecimal interest = balance(acc).subtract(new BigDecimal("16000.00"));
        assertThat(interest).isEqualByComparingTo(monthlyInterestOn("12000.00", acc));
        assertThat(interest).isPositive();

        // Restarts, the hourly check and the 1st-of-month schedule pay nothing more.
        BigDecimal after = balance(acc);
        scheduler.runMissedJobs(NOW);
        runner.onStartUp();
        scheduler.scheduledMonthlyInterest();
        assertThat(balance(acc)).isEqualByComparingTo(after);
    }

    @Test
    void everyMissedMonthSinceTheLastRecordedOneIsPaid() {
        recordInterest(THIS_MONTH.minusMonths(3));
        account("12000.00", LONG_AGO);
        scheduler.runMissedJobs(NOW);
        assertThat(interestRuns()).containsExactlyInAnyOrder(
                THIS_MONTH.minusMonths(3).toString(), THIS_MONTH.minusMonths(2).toString(),
                THIS_MONTH.minusMonths(1).toString(), THIS_MONTH.toString());
    }

    @Test
    void withNoRecordOnlyTheLatestMonthIsPaid() {
        account("12000.00", LONG_AGO);
        scheduler.runMissedJobs(NOW);
        assertThat(interestRuns()).containsExactly(THIS_MONTH.toString());
    }

    @Test
    void interestPaidBeforeRunsWereRecordedIsNotPaidAgain() {
        Account acc = account("12000.00", LONG_AGO);
        move(acc, "35.00", true, NOW.minusHours(2), "Monthly Savings Interest Credit (3.5% p.a.)");
        scheduler.runMissedJobs(NOW);
        assertThat(balance(acc)).isEqualByComparingTo("12035.00");
        assertThat(interestRuns()).containsExactly(THIS_MONTH.toString());
    }

    @Test
    void beforeTheJobIsDueNothingIsMissed() {
        recordInterest(THIS_MONTH.minusMonths(1));
        Account acc = account("12000.00", LONG_AGO);
        scheduler.runMissedJobs(THIS_MONTH.atDay(1).atTime(1, 59));
        assertThat(balance(acc)).isEqualByComparingTo("12000.00");
        assertThat(interestRuns()).containsExactly(THIS_MONTH.minusMonths(1).toString());
    }

    @Test
    void missedDailyBatchRunsOnceForTheLastDayItWasDue() {
        LocalDate today = LocalDate.now();
        recordInterest(THIS_MONTH);
        Account from = account("1000.00", LONG_AGO);
        Account to = account("0.00", LONG_AGO);
        StandingInstruction si = new StandingInstruction();
        si.setInstructionNumber("SI-" + UUID.randomUUID().toString().substring(0, 8));
        si.setCustomer(from.getCustomer());
        si.setSourceAccount(from);
        si.setTargetAccountNumber(to.getAccountNumber());
        si.setAmount(new BigDecimal("100.00"));
        si.setFrequency("DAILY");
        si.setNextRunDate(today);
        si.setActive(true);
        si.setCreatedAt(LocalDateTime.now());
        standings.save(si);

        // Just after midnight the last run due was yesterday's, so today's payment waits for 1:00 AM.
        scheduler.runMissedJobs(today.atTime(0, 30));
        assertThat(balance(from)).isEqualByComparingTo("1000.00");
        assertThat(runs.existsByJobAndPeriod("DAILY_BATCH", today.minusDays(1).toString())).isTrue();

        for (int start = 0; start < 3; start++) scheduler.runMissedJobs(today.atTime(9, 0));
        assertThat(balance(from)).isEqualByComparingTo("900.00");
        assertThat(balance(to)).isEqualByComparingTo("100.00");
        assertThat(runs.existsByJobAndPeriod("DAILY_BATCH", today.toString())).isTrue();
    }

    private BigDecimal monthlyInterestOn(String amount, Account acc) {
        String description = transactions.findAllByAccountIdOrderByCreatedAtDesc(acc.getId()).stream()
                .map(Transaction::getDescription).filter(d -> d.startsWith("Late Savings Interest for " + THIS_MONTH))
                .findFirst().orElseThrow();
        BigDecimal rate = new BigDecimal(description.replaceAll(".*\\((.*)% p\\.a\\.\\)", "$1"));
        return new BigDecimal(amount).multiply(rate).divide(new BigDecimal("1200"), 2, java.math.RoundingMode.HALF_UP);
    }

    private List<String> interestRuns() {
        return runs.findAll().stream().filter(r -> r.getJob().equals("SAVINGS_INTEREST")).map(BatchRun::getPeriod).toList();
    }

    private void recordInterest(YearMonth month) {
        BatchRun run = new BatchRun();
        run.setJob("SAVINGS_INTEREST");
        run.setPeriod(month.toString());
        run.setRanAt(LocalDateTime.now());
        runs.save(run);
    }

    private BigDecimal balance(Account acc) {
        return accounts.findById(acc.getId()).orElseThrow().getBalance();
    }

    private Account account(String balance, LocalDateTime openedAt) {
        Account a = new Account();
        a.setAccountNumber(String.valueOf(900000000000L + (long) (Math.random() * 99999999999L)));
        a.setAccountType(AccountType.SAVINGS);
        a.setStatus(AccountStatus.ACTIVE);
        a.setCustomer(customers.findAll().get(0));
        a.setBalance(new BigDecimal(balance));
        a.setCreatedAt(openedAt);
        a.setUpdatedAt(openedAt);
        return accounts.save(a);
    }

    private void move(Account acc, String amount, boolean in, LocalDateTime at, String description) {
        Account a = accounts.findById(acc.getId()).orElseThrow();
        BigDecimal value = new BigDecimal(amount);
        a.setBalance(in ? a.getBalance().add(value) : a.getBalance().subtract(value));
        a = accounts.save(a);
        Transaction t = new Transaction();
        t.setReferenceNumber("T-" + UUID.randomUUID().toString().substring(0, 12));
        t.setType(in ? TransactionType.DEPOSIT : TransactionType.WITHDRAWAL);
        t.setAmount(value);
        t.setBalanceAfter(a.getBalance());
        t.setDescription(description);
        t.setSourceAccount(in ? null : a);
        t.setTargetAccount(in ? a : null);
        t.setStatus(TransactionStatus.SUCCESS);
        t.setCreatedAt(at);
        transactions.save(t);
    }
}
