package com.example.bankingmanagement.config;

import com.example.bankingmanagement.model.*;
import com.example.bankingmanagement.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;

@Component
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
public class DataLoader implements CommandLineRunner {

    private final UserRepository userRepository;
    private final BranchRepository branchRepository;
    private final CustomerRepository customerRepository;
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final LoanRepository loanRepository;
    private final FixedDepositRepository fdRepository;
    private final SipPlanRepository sipRepository;
    private final SwpPlanRepository swpRepository;
    private final RecurringDepositRepository rdRepository;
    private final InsurancePolicyRepository policyRepository;
    private final InsuranceClaimRepository claimRepository;
    private final DebitCardRepository cardRepository;
    private final CreditCardRepository creditCardRepository;
    private final BeneficiaryRepository beneficiaryRepository;
    private final UpiProfileRepository upiRepository;
    private final LockerRepository lockerRepository;
    private final ForexWalletRepository forexWalletRepository;
    private final NomineeRepository nomineeRepository;
    private final SupportTicketRepository ticketRepository;
    private final ApprovalRequestRepository approvalRepository;
    private final NotificationRepository notificationRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(String... args) {
        if (userRepository.count() > 0) {
            upgradeDemoStaff();
            return;
        }

        LocalDateTime now = LocalDateTime.now();

        User admin = new User();
        admin.setEmail("admin@bank.com");
        admin.setPassword(passwordEncoder.encode("Admin@123"));
        admin.setFullName("Bank Administrator");
        admin.setRole(Role.ADMIN);
        admin.setActive(true);
        admin.setCreatedAt(now);
        userRepository.save(admin);

        for (DemoEmployee demo : DEMO_EMPLOYEES) {
            saveEmployee(demo, now);
        }

        Customer alice = saveCustomer(
                "Alice Sharma", "alice@bank.com", "9876543210",
                "MG Road, Bengaluru", LocalDate.of(1996, 5, 14), "ABCDE1234F");
        User aliceUser = saveCustomerUser("alice@bank.com", "Customer@123", alice, now);

        Customer bob = saveCustomer(
                "Bob Verma", "bob@bank.com", "9123456780",
                "Linking Road, Mumbai", LocalDate.of(1994, 9, 22), "FGHIJ5678K");
        saveCustomerUser("bob@bank.com", "Customer@123", bob, now);

        Account aliceSavings = saveAccount("100100000001", AccountType.SAVINGS, new BigDecimal("25000.00"), alice, now);
        Account aliceCurrent = saveAccount("100100000002", AccountType.CURRENT, new BigDecimal("75000.00"), alice, now);
        Account bobSavings = saveAccount("100100000003", AccountType.SAVINGS, new BigDecimal("15000.00"), bob, now);

        saveTx("TXN-SEED-0001", TransactionType.DEPOSIT, new BigDecimal("30000.00"), new BigDecimal("30000.00"),
                "Initial account opening deposit", null, aliceSavings, now.minusDays(2));
        saveTx("TXN-SEED-0002", TransactionType.DEPOSIT, new BigDecimal("75000.00"), new BigDecimal("75000.00"),
                "Business float deposit", null, aliceCurrent, now.minusDays(1));
        saveTx("TXN-SEED-0003", TransactionType.DEPOSIT, new BigDecimal("10000.00"), new BigDecimal("10000.00"),
                "Initial account opening deposit", null, bobSavings, now.minusDays(1));
        saveTx("TXN-SEED-0004", TransactionType.TRANSFER, new BigDecimal("5000.00"), new BigDecimal("25000.00"),
                "Rent split transfer to Bob", aliceSavings, bobSavings, now.minusHours(4));

        loanRepository.save(new Loan(null, "LN-SEED-0001", bob, bobSavings, LoanType.PERSONAL,
                new BigDecimal("50000.00"), new BigDecimal("11.50"), 12,
                new BigDecimal("4430.78"), new BigDecimal("50000.00"), 0,
                LoanStatus.PENDING, "Home renovation", null, now.minusHours(3), now.minusHours(3)));

        loanRepository.save(new Loan(null, "LN-SEED-0002", alice, aliceSavings, LoanType.AUTO,
                new BigDecimal("100000.00"), new BigDecimal("9.25"), 24,
                new BigDecimal("4580.02"), new BigDecimal("92500.00"), 2,
                LoanStatus.APPROVED, "Car upgrade", "loan.officer@bank.com", now.minusDays(30), now.minusDays(1)));

        saveLargeDemoLoan(alice, aliceSavings, now);

        fdRepository.save(new FixedDeposit(null, "FD-SEED-0001", alice, aliceCurrent,
                new BigDecimal("50000.00"), new BigDecimal("7.00"), 12,
                new BigDecimal("53592.95"), FdStatus.ACTIVE,
                LocalDate.now().minusMonths(2), LocalDate.now().plusMonths(10), now.minusMonths(2)));

        sipRepository.save(new SipPlan(null, "SIP-SEED-0001", alice, aliceSavings,
                "Nifty 50 Index Fund", new BigDecimal("2500.00"), 24, 3,
                new BigDecimal("7500.00"), new BigDecimal("7650.75"), new BigDecimal("12.00"),
                PlanStatus.ACTIVE, LocalDate.now().plusWeeks(2), now.minusMonths(3)));

        swpRepository.save(new SwpPlan(null, "SWP-SEED-0001", alice, aliceCurrent,
                "Balanced Advantage Fund", new BigDecimal("60000.00"), new BigDecimal("55000.00"),
                new BigDecimal("5000.00"), SwpFrequency.MONTHLY, 1,
                PlanStatus.ACTIVE, LocalDate.now().plusWeeks(3), now.minusMonths(1)));

        rdRepository.save(new RecurringDeposit(null, "RD-SEED-0001", alice, aliceSavings,
                new BigDecimal("3000.00"), 12, 2, new BigDecimal("6000.00"),
                new BigDecimal("7.25"), new BigDecimal("37413.75"), FdStatus.ACTIVE,
                LocalDate.now().plusWeeks(1), LocalDate.now().plusMonths(10), now.minusMonths(2)));

        InsurancePolicy policy = policyRepository.save(new InsurancePolicy(null, "POL-SEED-0001", alice, aliceSavings,
                InsuranceType.HEALTH, new BigDecimal("500000.00"), new BigDecimal("10000.00"),
                5, PolicyStatus.ACTIVE, LocalDate.now().minusMonths(4),
                LocalDate.now().plusMonths(8), LocalDate.now().plusYears(5), now.minusMonths(4)));

        claimRepository.save(new InsuranceClaim(null, "CLM-SEED-0001", policy,
                new BigDecimal("18000.00"), null, "Hospitalization reimbursement",
                ClaimStatus.SUBMITTED, null, now.minusDays(1), null));

        cardRepository.save(new DebitCard(null, "4532111122223333", "ALICE SHARMA",
                alice, aliceSavings, LocalDate.now().plusYears(4),
                new BigDecimal("50000.00"), CardStatus.ACTIVE, now.minusDays(10)));

        creditCardRepository.save(new CreditCard(null, "5241111122224444", "ALICE SHARMA",
                alice, aliceSavings, new BigDecimal("100000.00"), new BigDecimal("92500.00"),
                new BigDecimal("7500.00"), 75L, 1, LocalDate.now().plusYears(4),
                CardStatus.ACTIVE, now.minusMonths(1)));

        beneficiaryRepository.save(new Beneficiary(null, alice, "Bob Verma",
                "100100000003", "NovaBank", "NOVA0001001", "Bob", now.minusDays(5)));

        upiRepository.save(new UpiProfile(null, "alice@novabank", aliceSavings, alice,
                "upi://pay?pa=alice@novabank&pn=Alice+Sharma&cu=INR", true, now.minusDays(5)));
        upiRepository.save(new UpiProfile(null, "bob@novabank", bobSavings, bob,
                "upi://pay?pa=bob@novabank&pn=Bob+Verma&cu=INR", true, now.minusDays(5)));

        lockerRepository.save(new Locker(null, "LKR-SEED01", alice, aliceCurrent,
                LockerSize.MEDIUM, new BigDecimal("3000.00"), LockerStatus.OCCUPIED,
                LocalDate.now().minusMonths(3), LocalDate.now().plusMonths(9), now.minusMonths(3),
                null, null, null, null));

        forexWalletRepository.save(new ForexWallet(null, "FX-USD-SEED01", alice, aliceCurrent,
                "USD", new BigDecimal("250.00"), now.minusDays(7), now.minusDays(7)));

        nomineeRepository.save(new Nominee(null, alice, "ACCOUNT", "100100000001",
                "Bob Verma", "Brother", LocalDate.of(1994, 9, 22), 100, now.minusDays(5)));

        ticketRepository.save(new SupportTicket(null, "TKT-SEED-0001", alice, DisputeCategory.GENERAL,
                "TXN-SEED-0004", new BigDecimal("5000.00"), "Confirm transfer receipt",
                "Need confirmation copy for rent split transfer.", TicketStatus.OPEN,
                null, null, now.minusHours(2), null));

        approvalRepository.save(new ApprovalRequest(null, "APR-SEED-0001", ApprovalActionType.HIGH_VALUE_TRANSFER,
                "100100000002", "100100000003", null, new BigDecimal("10000.00"),
                "Corporate vendor settlement (Maker-Checker demo)", "teller@bank.com", null,
                ApprovalStatus.PENDING, null, now.minusHours(1), null));

        notificationRepository.save(new Notification(null, aliceUser, "Welcome to NovaBank",
                "Your core banking, UPI, wealth, cards, and insurance services are active.",
                NotificationType.SYSTEM, "IN_APP", false, now.minusHours(1)));

        log.info("DataLoader seeded full enterprise banking dataset.");
    }

    /** Demo staff: one employee for each bank role. Every demo employee signs in with Emp@123. */
    private record DemoEmployee(String code, String name, String email, String dept, Designation designation) { }

    private static final List<DemoEmployee> DEMO_EMPLOYEES = List.of(
            new DemoEmployee("EMP-1000", "Kavita Rao", "branch.manager@bank.com", "Branch Management", Designation.BRANCH_MANAGER),
            new DemoEmployee("EMP-1004", "Rahul Iyer", "ops.manager@bank.com", "Operations", Designation.OPERATIONS_MANAGER),
            new DemoEmployee("EMP-1002", "Arjun Mehta", "loan.officer@bank.com", "Credit & Loans", Designation.LOAN_OFFICER),
            new DemoEmployee("EMP-1003", "Neha Kapoor", "wealth.officer@bank.com", "Wealth & Insurance", Designation.RELATIONSHIP_MANAGER),
            new DemoEmployee("EMP-1005", "Sanjay Gupta", "cso@bank.com", "Customer Service", Designation.CUSTOMER_SERVICE_OFFICER),
            new DemoEmployee("EMP-1006", "Meera Joshi", "treasury@bank.com", "Treasury", Designation.TREASURY_OFFICER),
            new DemoEmployee("EMP-1001", "Priya Nair", "teller@bank.com", "Retail Banking", Designation.TELLER)
    );

    private static final String DEMO_EMPLOYEE_PASSWORD = "Emp@123";

    /**
     * Databases seeded before employee roles existed: give the demo staff their role and its default
     * permissions, add the demo staff that are missing, and add the large demo loan. Employees the admin
     * created, and demo staff that already have a role, are left alone.
     */
    private void upgradeDemoStaff() {
        LocalDateTime now = LocalDateTime.now();
        int changed = 0;
        for (DemoEmployee demo : DEMO_EMPLOYEES) {
            User existing = userRepository.findByEmail(demo.email()).orElse(null);
            if (existing == null) {
                saveEmployee(demo, now);
                changed++;
            } else if (existing.getRole() == Role.EMPLOYEE && existing.getDesignation() == null) {
                existing.setDesignation(demo.designation());
                existing.setPermissions(new HashSet<>(demo.designation().getDefaultPermissions()));
                existing.setDepartment(demo.dept());
                userRepository.save(existing);
                changed++;
            }
        }
        if (loanRepository.findByLoanNumber("LN-SEED-0003").isEmpty()) {
            customerRepository.findByEmail("alice@bank.com").ifPresent(alice ->
                    accountRepository.findByAccountNumber("100100000001").ifPresent(acc -> saveLargeDemoLoan(alice, acc, now)));
        }
        if (changed > 0) {
            log.info("DataLoader set up bank roles for {} demo employees.", changed);
        }
    }

    /** A home loan above the Loan Officer's ₹5 lakh limit, so only the Branch Manager can approve it. */
    private void saveLargeDemoLoan(Customer customer, Account account, LocalDateTime now) {
        loanRepository.save(new Loan(null, "LN-SEED-0003", customer, account, LoanType.HOME,
                new BigDecimal("800000.00"), new BigDecimal("8.50"), 240,
                new BigDecimal("6942.59"), new BigDecimal("800000.00"), 0,
                LoanStatus.PENDING, "Flat purchase (needs Branch Manager approval)", null, now.minusHours(2), now.minusHours(2)));
    }

    private void saveEmployee(DemoEmployee demo, LocalDateTime now) {
        User emp = new User();
        emp.setEmployeeCode(demo.code());
        emp.setFullName(demo.name());
        emp.setEmail(demo.email());
        emp.setPassword(passwordEncoder.encode(DEMO_EMPLOYEE_PASSWORD));
        emp.setDepartment(demo.dept());
        emp.setDesignation(demo.designation());
        emp.setBranch(mainBranch());
        emp.setRole(Role.EMPLOYEE);
        emp.setActive(true);
        emp.setPermissions(new HashSet<>(demo.designation().getDefaultPermissions()));
        emp.setCreatedAt(now);
        userRepository.save(emp);
    }

    /** The migration that added branches created this one. */
    private Branch mainBranch() {
        return branchRepository.findFirstByOrderByIdAsc().orElseThrow();
    }

    private Customer saveCustomer(String name, String email, String phone, String address, LocalDate dob, String pan) {
        Customer c = new Customer();
        c.setFullName(name);
        c.setEmail(email);
        c.setPhone(phone);
        c.setAddress(address);
        c.setDateOfBirth(dob);
        c.setPanNumber(pan);
        c.setCreatedAt(LocalDate.now());
        c.setHomeBranch(mainBranch());
        return customerRepository.save(c);
    }

    private User saveCustomerUser(String email, String rawPassword, Customer customer, LocalDateTime now) {
        User u = new User();
        u.setEmail(email);
        u.setPassword(passwordEncoder.encode(rawPassword));
        u.setFullName(customer.getFullName());
        u.setRole(Role.CUSTOMER);
        u.setActive(true);
        u.setCustomer(customer);
        u.setCreatedAt(now);
        return userRepository.save(u);
    }

    private Account saveAccount(String accountNumber, AccountType type, BigDecimal balance, Customer customer, LocalDateTime now) {
        Account a = new Account();
        a.setAccountNumber(accountNumber);
        a.setAccountType(type);
        a.setBalance(balance);
        a.setStatus(AccountStatus.ACTIVE);
        a.setCustomer(customer);
        a.setCreatedAt(now);
        a.setUpdatedAt(now);
        return accountRepository.save(a);
    }

    private void saveTx(String ref, TransactionType type, BigDecimal amount, BigDecimal balanceAfter,
                        String desc, Account src, Account dst, LocalDateTime createdAt) {
        Transaction t = new Transaction();
        t.setReferenceNumber(ref);
        t.setType(type);
        t.setAmount(amount);
        t.setBalanceAfter(balanceAfter);
        t.setDescription(desc);
        t.setSourceAccount(src);
        t.setTargetAccount(dst);
        t.setStatus(TransactionStatus.SUCCESS);
        t.setCreatedAt(createdAt);
        transactionRepository.save(t);
    }
}
