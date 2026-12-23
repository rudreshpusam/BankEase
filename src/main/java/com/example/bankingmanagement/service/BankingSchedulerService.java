package com.example.bankingmanagement.service;

import com.example.bankingmanagement.model.*;
import com.example.bankingmanagement.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import com.example.bankingmanagement.exception.InvalidAccountStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;

@Service
@RequiredArgsConstructor
@Slf4j
public class BankingSchedulerService {

    private final StandingInstructionRepository standingRepository;
    private final ExternalTransferRepository externalTransferRepository;
    private final FixedDepositRepository fdRepository;
    private final SipPlanRepository sipRepository;
    private final SwpPlanRepository swpRepository;
    private final RecurringDepositRepository rdRepository;
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final CreditCardStatementRepository statementRepository;
    private final CreditCardRepository creditCardRepository;
    private final TransactionService transactionService;
    private final NotificationService notificationService;
    private final InterestRateService interestRateService;

    private final BatchRunRepository batchRunRepository;
    private final PlatformTransactionManager transactionManager;

    private static final String DAILY_JOB = "DAILY_BATCH";
    private static final String INTEREST_JOB = "SAVINGS_INTEREST";
    private static final String INTEREST_DESCRIPTION = "Monthly Savings Interest Credit";
    /** Keep these two in step with the cron times below. */
    private static final LocalTime DAILY_TIME = LocalTime.of(1, 0);
    private static final LocalTime INTEREST_TIME = LocalTime.of(2, 0);

    /** The schedule, the catch-up and the admin's buttons take turns. */
    private final ReentrantLock runLock = new ReentrantLock();

    /** Fresh copy of the account inside the item's transaction; its @Version stops lost updates. */
    private Account freshAccount(Account stale) {
        return accountRepository.findById(stale.getId())
                .orElseThrow(() -> new IllegalStateException("Account vanished: " + stale.getAccountNumber()));
    }

    @Scheduled(cron = "0 0 1 * * *")
    public Map<String, Integer> runDailyBatch() {
        return runDailyBatchFor(LocalDate.now());
    }

    /**
     * Does everything due up to the given day. Safe to repeat: each item moves its own next date (or
     * status) in the same transaction as the money. The day is recorded only at the end, so a run cut
     * off halfway is finished by the next one.
     */
    private Map<String, Integer> runDailyBatchFor(LocalDate day) {
        runLock.lock();
        try {
            Map<String, Integer> summary = new LinkedHashMap<>();
            summary.put("standingInstructionsExecuted", processStandingInstructions(day));
            summary.put("externalTransfersSettled", settleExternalTransfers());
            summary.put("fixedDepositsMatured", processMaturedFds(day));
            summary.put("sipInstallmentsProcessed", processDueSips(day));
            summary.put("swpPayoutsProcessed", processDueSwps(day));
            summary.put("rdInstallmentsProcessed", processDueRds(day));
            summary.put("creditCardLateFeesApplied", applyOverdueCardLateFees(day));

            recordDailyRun(day, summary.values().stream().mapToInt(Integer::intValue).sum());
            log.info("Daily Banking Batch Completed: {}", summary);
            return summary;
        } finally {
            runLock.unlock();
        }
    }

    private void recordDailyRun(LocalDate day, int processed) {
        BatchRun run = batchRunRepository.findByJobAndPeriod(DAILY_JOB, day.toString()).orElseGet(BatchRun::new);
        run.setJob(DAILY_JOB);
        run.setPeriod(day.toString());
        run.setRanAt(LocalDateTime.now());
        run.setResultCount(run.getResultCount() + processed);
        try {
            batchRunRepository.saveAndFlush(run);
        } catch (org.springframework.dao.DataIntegrityViolationException race) {
            log.info("Daily batch for {} was already recorded by another run.", day);
        }
    }

    /** Scheduled run: skips quietly if this month was already credited. */
    @Scheduled(cron = "0 0 2 1 * *")
    public void scheduledMonthlyInterest() {
        try {
            creditMonthlySavingsInterest();
        } catch (InvalidAccountStateException alreadyDone) {
            log.info(alreadyDone.getMessage());
        }
    }

    /**
     * Credits one month of savings interest at the rate in force today. Each month can be credited
     * only once: the run is recorded first, and a second run for the same month is refused.
     */
    public int creditMonthlySavingsInterest() {
        runLock.lock();
        try {
            BatchRun run = claimInterestMonth(YearMonth.now());
            // The savings rate in force on the credit date (set by Treasury, approved by the Branch Manager).
            BigDecimal annualRate = interestRateService.rateOn(RateCode.SAVINGS, LocalDate.now());
            String description = INTEREST_DESCRIPTION + " (" + rateText(annualRate) + "% p.a.)";
            int credited = 0;
            for (Account account : activeSavingsAccounts()) {
                if (creditInterest(account, annualRate, description, "monthly interest", Account::getBalance)) credited++;
            }
            return finishInterestRun(run, credited);
        } finally {
            runLock.unlock();
        }
    }

    /**
     * Runs whatever should have run by {@code now} but didn't, because the app was off or the computer
     * was asleep. Called on start-up and every hour by {@link MissedJobsRunner}. Does nothing when
     * nothing was missed.
     */
    public void runMissedJobs(LocalDateTime now) {
        runLock.lock();
        try {
            LocalDate lastDailyDue = now.toLocalTime().isBefore(DAILY_TIME) ? now.toLocalDate().minusDays(1) : now.toLocalDate();
            boolean dailyDone = batchRunRepository.findFirstByJobOrderByPeriodDesc(DAILY_JOB)
                    .map(run -> !LocalDate.parse(run.getPeriod()).isBefore(lastDailyDue))
                    .orElse(false);
            if (!dailyDone) {
                log.info("The daily batch for {} was missed. Running it now.", lastDailyDue);
                runDailyBatchFor(lastDailyDue);
            }

            YearMonth lastInterestDue = YearMonth.from(now);
            if (now.isBefore(interestDueAt(lastInterestDue))) lastInterestDue = lastInterestDue.minusMonths(1);
            // Months before the first recorded run are unknown, so without a record only the latest one is checked.
            YearMonth month = batchRunRepository.findFirstByJobOrderByPeriodDesc(INTEREST_JOB)
                    .map(run -> YearMonth.parse(run.getPeriod()).plusMonths(1))
                    .orElse(lastInterestDue);
            for (; !month.isAfter(lastInterestDue); month = month.plusMonths(1)) {
                creditMissedInterest(month);
            }
        } finally {
            runLock.unlock();
        }
    }

    /**
     * Pays a missed month as if it had run on time: on the balance each account had on the 1st at 2:00 AM
     * and at the rate in force that day. Later deposits, and accounts opened later, earn nothing for it.
     */
    private void creditMissedInterest(YearMonth month) {
        LocalDateTime dueAt = interestDueAt(month);
        List<Account> accounts = activeSavingsAccounts().stream()
                .filter(a -> a.getCreatedAt() == null || a.getCreatedAt().isBefore(dueAt))
                .toList();
        if (accounts.isEmpty()) return; // nobody banked here yet, so nothing was missed

        BatchRun run;
        try {
            run = claimInterestMonth(month);
        } catch (InvalidAccountStateException alreadyDone) {
            log.info(alreadyDone.getMessage());
            return;
        }
        BigDecimal annualRate = interestRateService.rateOn(RateCode.SAVINGS, dueAt.toLocalDate());
        String description = "Late Savings Interest for " + month + " (" + rateText(annualRate) + "% p.a.)";
        LocalDateTime from = month.atDay(1).atStartOfDay();
        LocalDateTime to = month.plusMonths(1).atDay(1).atStartOfDay();
        int credited = 0;
        for (Account account : accounts) {
            if (creditInterest(account, annualRate, description, "interest for " + month, acc -> {
                // Older versions paid interest without recording the run, so look for the credit itself too.
                if (transactionRepository.countBankCredits(acc.getId(), INTEREST_DESCRIPTION, from, to) > 0) throw new SkipItem();
                return acc.getBalance()
                        .subtract(transactionRepository.sumInFrom(acc.getId(), dueAt))
                        .add(transactionRepository.sumOutFrom(acc.getId(), dueAt));
            })) credited++;
        }
        finishInterestRun(run, credited);
        log.info("Savings interest for {} was missed. Credited {} accounts now.", month, credited);
    }

    private static LocalDateTime interestDueAt(YearMonth month) {
        return month.atDay(1).atTime(INTEREST_TIME);
    }

    private static String rateText(BigDecimal annualRate) {
        return annualRate.stripTrailingZeros().toPlainString();
    }

    private List<Account> activeSavingsAccounts() {
        return accountRepository.findByAccountTypeAndStatus(AccountType.SAVINGS, AccountStatus.ACTIVE);
    }

    /** Records the month before any money moves, so the same month can never be credited twice. */
    private BatchRun claimInterestMonth(YearMonth month) {
        String period = month.toString();
        batchRunRepository.findByJobAndPeriod(INTEREST_JOB, period).ifPresent(previous -> {
            throw new InvalidAccountStateException("Savings interest for " + period + " was already credited on "
                    + previous.getRanAt().toLocalDate() + ". It can only run once a month.");
        });
        BatchRun run = new BatchRun();
        run.setJob(INTEREST_JOB);
        run.setPeriod(period);
        run.setRanAt(LocalDateTime.now());
        run.setResultCount(0);
        try {
            return batchRunRepository.saveAndFlush(run); // unique (job, period) also stops two runs at once
        } catch (org.springframework.dao.DataIntegrityViolationException race) {
            throw new InvalidAccountStateException("Savings interest for " + period + " is already being credited.");
        }
    }

    private int finishInterestRun(BatchRun run, int credited) {
        run.setResultCount(credited);
        batchRunRepository.save(run);
        return credited;
    }

    /** Credits one month's interest on the balance that {@code balanceToUse} gives for the account. */
    private boolean creditInterest(Account stale, BigDecimal annualRate, String description, String what,
                                   Function<Account, BigDecimal> balanceToUse) {
        return runItemCounting("interest " + stale.getAccountNumber(), () -> {
            Account acc = freshAccount(stale);
            if (acc.getStatus() != AccountStatus.ACTIVE) throw new SkipItem();
            BigDecimal interest = balanceToUse.apply(acc).multiply(annualRate)
                    .divide(new BigDecimal("1200"), 2, RoundingMode.HALF_UP);
            if (interest.compareTo(BigDecimal.ZERO) <= 0) throw new SkipItem();

            LocalDateTime now = LocalDateTime.now();
            BigDecimal newBalance = acc.getBalance().add(interest);
            acc.setBalance(newBalance);
            acc.setUpdatedAt(now);
            accountRepository.save(acc);
            recordSystemTx(TransactionType.DEPOSIT, interest, newBalance, description, null, acc, now);
            notificationService.notifyCustomer(acc.getCustomer(), "Savings Interest Credited",
                    "INR " + interest + " " + what + " credited to " + acc.getAccountNumber(),
                    NotificationType.CREDIT, "EMAIL");
        });
    }

    /** Thrown inside an item to skip it without logging it as a failure. */
    private static final class SkipItem extends RuntimeException {
        SkipItem() { super("nothing to do", null, false, false); }
    }

    /**
     * Runs one item in its own transaction, so one failure doesn't undo the rest of the batch.
     * A conflict with a customer's own action at the same moment (optimistic lock) skips the item;
     * it is picked up again on the next run.
     */
    private boolean runItemCounting(String what, Runnable work) {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        try {
            tx.executeWithoutResult(status -> work.run());
            return true;
        } catch (SkipItem skip) {
            return false;
        } catch (RuntimeException ex) {
            log.warn("Batch item {} skipped: {}", what, ex.getMessage());
            return false;
        }
    }

    private int processStandingInstructions(LocalDate today) {
        int count = 0;
        for (StandingInstruction stale : standingRepository.findByActiveTrueAndNextRunDateLessThanEqual(today)) {
            if (runItemCounting("standing instruction " + stale.getInstructionNumber(), () -> {
                StandingInstruction si = standingRepository.findById(stale.getId()).orElseThrow();
                if (!si.isActive() || si.getNextRunDate().isAfter(today)) throw new SkipItem();
                transactionService.executeApprovedSystemTransfer(
                        si.getSourceAccount().getAccountNumber(),
                        si.getTargetAccountNumber(),
                        si.getAmount(),
                        "Standing Instruction " + si.getInstructionNumber()
                );
                si.setExecutionsCount(si.getExecutionsCount() + 1);
                si.setNextRunDate(switch (si.getFrequency()) {
                    case "DAILY" -> today.plusDays(1);
                    case "WEEKLY" -> today.plusWeeks(1);
                    default -> today.plusMonths(1);
                });
                standingRepository.save(si);
            })) count++;
        }
        return count;
    }

    private int settleExternalTransfers() {
        int count = 0;
        for (ExternalTransfer stale : externalTransferRepository.findByClearingStatus(ClearingStatus.INITIATED)) {
            if (runItemCounting("external transfer " + stale.getReferenceNumber(), () -> {
                ExternalTransfer ext = externalTransferRepository.findById(stale.getId()).orElseThrow();
                if (ext.getClearingStatus() != ClearingStatus.INITIATED) throw new SkipItem();
                ext.setClearingStatus(ClearingStatus.SETTLED);
                ext.setSettledAt(LocalDateTime.now());
                externalTransferRepository.save(ext);
            })) count++;
        }
        return count;
    }

    private int processMaturedFds(LocalDate today) {
        int count = 0;
        for (FixedDeposit stale : fdRepository.findByStatusAndMaturityDateLessThanEqual(FdStatus.ACTIVE, today)) {
            if (runItemCounting("FD " + stale.getFdNumber(), () -> {
                FixedDeposit fd = fdRepository.findById(stale.getId()).orElseThrow();
                if (fd.getStatus() != FdStatus.ACTIVE) throw new SkipItem();
                Account account = freshAccount(fd.getLinkedAccount());
                if (account.getStatus() != AccountStatus.ACTIVE) throw new SkipItem();
                LocalDateTime now = LocalDateTime.now();
                BigDecimal newBal = account.getBalance().add(fd.getMaturityAmount());
                account.setBalance(newBal);
                account.setUpdatedAt(now);
                accountRepository.save(account);
                fd.setStatus(FdStatus.MATURED);
                fdRepository.save(fd);
                recordSystemTx(TransactionType.DEPOSIT, fd.getMaturityAmount(), newBal,
                        "Auto FD maturity credit (" + fd.getFdNumber() + ")", null, account, now);
            })) count++;
        }
        return count;
    }

    private int processDueSips(LocalDate today) {
        int count = 0;
        for (SipPlan stale : sipRepository.findByStatusAndNextInstallmentDateLessThanEqual(PlanStatus.ACTIVE, today)) {
            if (runItemCounting("SIP " + stale.getSipNumber(), () -> {
                SipPlan sip = sipRepository.findById(stale.getId()).orElseThrow();
                if (sip.getStatus() != PlanStatus.ACTIVE || sip.getNextInstallmentDate().isAfter(today)) throw new SkipItem();
                Account acc = freshAccount(sip.getLinkedAccount());
                if (acc.getStatus() != AccountStatus.ACTIVE || acc.getBalance().compareTo(sip.getMonthlyAmount()) < 0) throw new SkipItem();
                LocalDateTime now = LocalDateTime.now();
                BigDecimal newBal = acc.getBalance().subtract(sip.getMonthlyAmount());
                acc.setBalance(newBal);
                acc.setUpdatedAt(now);
                accountRepository.save(acc);

                sip.setInstallmentsPaid(sip.getInstallmentsPaid() + 1);
                sip.setTotalInvested(sip.getTotalInvested().add(sip.getMonthlyAmount()));
                sip.setEstimatedValue(sip.getEstimatedValue().multiply(new BigDecimal("1.01"))
                        .add(sip.getMonthlyAmount()).setScale(2, RoundingMode.HALF_UP));
                sip.setNextInstallmentDate(today.plusMonths(1));
                if (sip.getInstallmentsPaid() >= sip.getTotalInstallments()) sip.setStatus(PlanStatus.COMPLETED);
                sipRepository.save(sip);

                recordSystemTx(TransactionType.WITHDRAWAL, sip.getMonthlyAmount(), newBal,
                        "Auto SIP debit (" + sip.getSipNumber() + ")", acc, null, now);
            })) count++;
        }
        return count;
    }

    private int processDueSwps(LocalDate today) {
        int count = 0;
        for (SwpPlan stale : swpRepository.findByStatusAndNextPayoutDateLessThanEqual(PlanStatus.ACTIVE, today)) {
            if (runItemCounting("SWP " + stale.getSwpNumber(), () -> {
                SwpPlan swp = swpRepository.findById(stale.getId()).orElseThrow();
                if (swp.getStatus() != PlanStatus.ACTIVE || swp.getNextPayoutDate().isAfter(today)) throw new SkipItem();
                Account acc = freshAccount(swp.getLinkedAccount());
                if (acc.getStatus() != AccountStatus.ACTIVE) throw new SkipItem();
                BigDecimal payout = swp.getWithdrawalAmount().min(swp.getRemainingCorpus());
                if (payout.compareTo(BigDecimal.ZERO) <= 0) throw new SkipItem();

                LocalDateTime now = LocalDateTime.now();
                BigDecimal newBal = acc.getBalance().add(payout);
                acc.setBalance(newBal);
                acc.setUpdatedAt(now);
                accountRepository.save(acc);

                swp.setRemainingCorpus(swp.getRemainingCorpus().subtract(payout));
                swp.setPayoutsCompleted(swp.getPayoutsCompleted() + 1);
                swp.setNextPayoutDate(swp.getFrequency() == SwpFrequency.QUARTERLY ? today.plusMonths(3) : today.plusMonths(1));
                if (swp.getRemainingCorpus().compareTo(BigDecimal.ZERO) == 0) swp.setStatus(PlanStatus.COMPLETED);
                swpRepository.save(swp);

                recordSystemTx(TransactionType.DEPOSIT, payout, newBal,
                        "Auto SWP payout (" + swp.getSwpNumber() + ")", null, acc, now);
            })) count++;
        }
        return count;
    }

    private int processDueRds(LocalDate today) {
        int count = 0;
        for (RecurringDeposit stale : rdRepository.findByStatusAndNextInstallmentDateLessThanEqual(FdStatus.ACTIVE, today)) {
            if (runItemCounting("RD " + stale.getRdNumber(), () -> {
                RecurringDeposit rd = rdRepository.findById(stale.getId()).orElseThrow();
                if (rd.getStatus() != FdStatus.ACTIVE || rd.getNextInstallmentDate().isAfter(today)
                        || rd.getInstallmentsPaid() >= rd.getTenureMonths()) throw new SkipItem();
                Account acc = freshAccount(rd.getLinkedAccount());
                if (acc.getStatus() != AccountStatus.ACTIVE || acc.getBalance().compareTo(rd.getMonthlyInstallment()) < 0) throw new SkipItem();

                LocalDateTime now = LocalDateTime.now();
                BigDecimal newBal = acc.getBalance().subtract(rd.getMonthlyInstallment());
                acc.setBalance(newBal);
                acc.setUpdatedAt(now);
                accountRepository.save(acc);

                rd.setInstallmentsPaid(rd.getInstallmentsPaid() + 1);
                rd.setTotalDeposited(rd.getTotalDeposited().add(rd.getMonthlyInstallment()));
                rd.setNextInstallmentDate(today.plusMonths(1));
                rdRepository.save(rd);

                recordSystemTx(TransactionType.WITHDRAWAL, rd.getMonthlyInstallment(), newBal,
                        "Auto RD installment (" + rd.getRdNumber() + ")", acc, null, now);
            })) count++;
        }
        return count;
    }

    private int applyOverdueCardLateFees(LocalDate today) {
        int count = 0;
        BigDecimal lateFee = new BigDecimal("500.00");
        for (CreditCardStatement stale : statementRepository.findByPaidFalseAndLateFeeAppliedFalseAndDueDateBefore(today)) {
            if (runItemCounting("late fee " + stale.getId(), () -> {
                CreditCardStatement s = statementRepository.findById(stale.getId()).orElseThrow();
                if (s.isPaid() || s.isLateFeeApplied()) throw new SkipItem();
                s.setLateFeeApplied(true);
                s.setTotalDue(s.getTotalDue().add(lateFee));
                CreditCard card = creditCardRepository.findById(s.getCreditCard().getId()).orElseThrow();
                card.setOutstandingBalance(card.getOutstandingBalance().add(lateFee));
                card.setAvailableLimit(card.getCreditLimit().subtract(card.getOutstandingBalance()).max(BigDecimal.ZERO));
                creditCardRepository.save(card);
                statementRepository.save(s);
            })) count++;
        }
        return count;
    }

    private void recordSystemTx(TransactionType type, BigDecimal amount, BigDecimal balanceAfter,
                                String desc, Account src, Account dst, LocalDateTime now) {
        Transaction tx = new Transaction();
        tx.setReferenceNumber("TXN-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase());
        tx.setType(type);
        tx.setAmount(amount);
        tx.setBalanceAfter(balanceAfter);
        tx.setDescription(desc);
        tx.setSourceAccount(src);
        tx.setTargetAccount(dst);
        tx.setStatus(TransactionStatus.SUCCESS);
        tx.setCreatedAt(now);
        transactionRepository.save(tx);
    }
}
