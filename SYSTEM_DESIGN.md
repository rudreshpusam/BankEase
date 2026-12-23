# Banking Management System — Enterprise System Design & Architecture

This document explains the **system design, architecture, security & maker-checker controls, database schema, and batch automation** used in this project so you can easily walk through it in interviews or project demos.

---

## 1. Architecture Pattern: Layered (N-Tier) Monolith + Event-Driven Alerts + Scheduled Batch Jobs

```mermaid
flowchart TB
    Client["Multi-Page Web UI / Swagger UI / REST Client"]
    Security["Security Layer (JwtAuthenticationFilter + SecurityConfig + 2FA OTP)"]
    Controller["Controller Layer (@RestController + @Valid + GlobalExceptionHandler)"]
    Service["Service Layer (@Service + @Transactional + Permission & Dual-Control Guards)"]
    Scheduler["Scheduled Batch Engine (@Scheduled Daily Batch + Monthly Savings Interest)"]
    Repo["Repository Layer (Spring Data JPA + Pessimistic Row Locks)"]
    DB[("MySQL Database")]

    Client -->|"HTTP + JSON + JWT / Basic Auth"| Security
    Security --> Controller
    Controller --> Service
    Scheduler --> Service
    Service --> Repo
    Repo --> DB
```

---

## 2. Role, Per-Task Permission & Dual-Control Model

| Role | Scope |
|---|---|
| **`ADMIN`** | IT only: creates branches and employees, assigns each employee's branch, bank role and permissions, runs batch jobs, sees reports. Does no customer or bank-counter work. |
| **`EMPLOYEE`** | Has a bank role (`Designation`) and accesses **only** modules matching their `Permission` set, and **only** the customers of their own branch |
| **`CUSTOMER`** | Own profile, primary/joint accounts, UPI, cards, loans, wealth, insurance, support |

### Granular Permissions (`Permission` Enum)
`MANAGE_CUSTOMERS`, `MANAGE_ACCOUNTS`, `PROCESS_TRANSACTIONS`, `MANAGE_LOANS`, `MANAGE_INVESTMENTS`, `MANAGE_INSURANCE`, `MANAGE_CARDS`, `MANAGE_SUPPORT`, `CHECKER`, `VIEW_REPORTS`.

### Bank Roles (`Designation` Enum) and Approval Limits
Each employee has a role. Picking a role gives its default permissions; the admin can then tick or untick single permissions for that person (`PUT /api/employees/{id}/permissions`, roles listed at `GET /api/employees/designations`).

| Role | Default permissions | Loan approval | Claim payout | Checker approval |
|---|---|---|---|---|
| Branch Manager | All | No limit | No limit | No limit |
| Operations Manager | Accounts, Cash & payments, Cards, Support, Checker, Reports | ₹5,00,000 | ₹2,00,000 | ₹10,00,000 |
| Loan Officer | Loans, Reports | ₹5,00,000 | ₹2,00,000 | ₹2,00,000 |
| Relationship Manager | Customers, Investments, Insurance, Reports | ₹5,00,000 | ₹2,00,000 | ₹2,00,000 |
| Customer Service Officer | Customers, Accounts, Cards, Support | ₹5,00,000 | ₹2,00,000 | ₹2,00,000 |
| Treasury Officer | Propose rates, Reports | ₹5,00,000 | ₹2,00,000 | ₹2,00,000 |
| Teller | Cash & payments | ₹5,00,000 | ₹2,00,000 | ₹2,00,000 |

A limit only applies when the employee also has the matching permission. An approval above the limit is refused (`403`) with a message naming the Branch Manager; a Loan Officer sends such a loan to the checker queue ("Send to Branch Manager"). Approving a loan from the checker queue also needs the `MANAGE_LOANS` permission.

### Branches (`branches` table)
* Each branch has a name, city and its own IFSC code (`NOVA0` + 6 characters). The admin manages them at `GET/POST /api/branches` and `PUT /api/branches/{id}`. The registration page reads the open ones from `GET /api/public/branches`.
* **A customer has one home branch, and an employee works in one branch.** Accounts, loans, cards, claims and requests store no branch of their own: they belong to the branch of their customer. A joint account belongs to its main holder's branch.
* **Enforced in the backend:** `CurrentUserService` checks the permission *and* the branch. Lists are filtered in the query (`branchesFor(permission)`), and opening or deciding a single record of another branch gives `403`. An employee without a branch sees nothing.
* **The one exception is a cash deposit:** staff with `PROCESS_TRANSACTIONS` can take one for an account of any branch, but aren't shown its balance. Withdrawals, look-ups and statements are for the own branch only.
* Transfers work between all branches. A high-value transfer is decided in the **sender's** branch.
* Interest rates are the same for the whole bank, so any Branch Manager can approve a rate change. Reports show the whole bank to the admin and one branch to an employee.
* Staff with `MANAGE_CUSTOMERS` can move their customer to another branch (`PATCH /api/customers/{id}/branch`). Account numbers stay the same, waiting requests go along, and the customer is alerted about the new IFSC code. The admin moves employees on the Employees page.
* An IFSC code can't change while the branch has customers, and a branch can't close while it has customers or employees.
* **Regions later:** `branchesFor` returns a *set* of branches, so a Regional Manager would only need a set with more than one branch in it.

### Separate Login Portals
* **Customers** sign in to NetBanking at `/login` (`POST /api/auth/login`), which also offers Register and Forgot password.
* **Employees and the admin** sign in on the staff portal at `/staff/login` (`POST /api/auth/staff/login`), which has no Register link.
* The backend enforces the split after checking the password: a staff account on the customer login, or a customer account on the staff portal, gets `403` with a message pointing to the right page.

### Demo Logins (seeded)
Customers use `/login`; everyone else uses `/staff/login`.

| Who | Email | Password |
|---|---|---|
| Admin (IT) | admin@bank.com | Admin@123 |
| Branch Manager (Kavita Rao) | branch.manager@bank.com | Emp@123 |
| Operations Manager (Rahul Iyer) | ops.manager@bank.com | Emp@123 |
| Loan Officer (Arjun Mehta) | loan.officer@bank.com | Emp@123 |
| Relationship Manager (Neha Kapoor) | wealth.officer@bank.com | Emp@123 |
| Customer Service Officer (Sanjay Gupta) | cso@bank.com | Emp@123 |
| Treasury Officer (Meera Joshi) | treasury@bank.com | Emp@123 |
| Teller (Priya Nair) | teller@bank.com | Emp@123 |
| Customers | alice@bank.com, bob@bank.com | Customer@123 |

Loan `LN-SEED-0003` (₹8,00,000 home loan for Alice) is above the Loan Officer's limit, to show the Branch Manager hand-off. All demo people are in the Main Branch. On a database seeded before roles existed, start-up gives the demo employees their roles and adds the missing ones.

### Interest Rates (`interest_rates` table, `RateCode` enum)
* Every published rate (savings, FD slabs, RD slabs, loan types) lives in `interest_rates` with its full history; V4 seeds the rates that used to be hard-coded.
* A **Treasury Officer** (`PROPOSE_RATES`) proposes a change with a start date and reason (`POST /api/rates/proposals`). A different person with `APPROVE_RATES` (the **Branch Manager**) approves or rejects it (`PATCH /api/rates/proposals/{id}/review`). Only one pending change per rate.
* New FDs, RDs and loans lock the rate in force on the day they are opened; existing ones never change. Savings interest uses the rate in force on each monthly credit date.
* `GET /api/rates/current` is public (today's rates plus any approved upcoming change); `GET /api/rates/history` is for Treasury and the Branch Manager.

### Maker-Checker (Dual Control)
* One employee (**Maker**) submits a high-value transfer or loan disbursement to `/api/approvals`.
* A **different** employee with `CHECKER` permission approves or rejects it within their checker limit; self-approval is blocked (`403 Forbidden`).

---

## 3. Complete Banking Features Implemented
1. **Core Accounts & Joint Accounts:** `SAVINGS` / `CURRENT`, lifecycle status, secondary joint holders.
2. **2FA / OTP & Password Reset:** 6-digit OTP verification for 2FA login, password reset, beneficiary addition, and high-value transfers (`>= ₹50,000`).
3. **UPI & QR Payments:** `@novabank` VPA mapping, `upi://pay` QR URI generation, instant atomic UPI transfers.
4. **External Bank Rails:** `IMPS` (instant), `NEFT`, `RTGS` (min ₹2L), `SWIFT` (international) with clearing statuses (`INITIATED` → `SETTLED`).
5. **Bill Payments & Standing Instructions:** Utility/mobile/DTH/credit-card bill payments + recurring daily/weekly/monthly auto-transfers.
6. **Cheque Management:** Cheque book issuance, leaf tracking, cheque clearing (with bounce protection), and stop-payment.
7. **Loans & Amortization:** Home/Personal/Auto/Education/Business loans, EMI calculation, disbursement, EMI payments, PDF amortization schedule.
8. **Wealth Products:** Fixed Deposits (`FD`), Recurring Deposits (`RD`), `SIP`, and `SWP`.
9. **Insurance & Claims:** Policy purchase, premium renewal, claim filing, and claim review/settlement.
10. **Cards:** Debit cards (masked numbers, block/unblock, daily limits) & Credit cards (credit limits, reward points, monthly statements, minimum due, late fees, bill payments).
11. **Lockers & Multi-Currency Forex:** Safe deposit lockers with visit logs + multi-currency Forex wallets (`USD`, `EUR`, `GBP`, `AED`, `SGD`, `JPY`).
12. **Statements, Tax & Nominees:** Downloadable **PDF & CSV** account statements, Loan Amortization PDFs, Annual Interest & TDS Tax Certificate PDFs, and legal Nominee registry.
13. **`@Scheduled` Automation, Alerts & Disputes:** Daily auto-debit/settlement batch, monthly savings interest credit, Email/SMS/Push/In-App alerts, and support dispute tickets with refund workflow.

---

## 4. Security and Money-Safety Rules
* **Cash only at the counter:** cash deposits and withdrawals need `PROCESS_TRANSACTIONS` (Teller, Operations Manager, Branch Manager). Customers move money by transfer, UPI, other banks, bills or repeat payments.
* **New accounts need approval:** an account a customer applies for is `PENDING` and can't be used until an employee with `MANAGE_ACCOUNTS` (Customer Service Officer, Operations Manager, Branch Manager) approves it, or rejects it with a reason. Both are final. Accounts opened by staff are active at once, because the employee checks the customer at the counter. A customer's opening balance moves only on approval; if the money is no longer there, the account opens with ₹0.
* **Locker surrenders need approval:** a customer's request makes the locker `SURRENDER_PENDING`. It stays theirs, and visits still work, until an employee with `MANAGE_ACCOUNTS` approves it (`SURRENDERED`) or rejects it with a reason (back to `OCCUPIED`; the customer can ask again). A surrender made by that staff at the counter takes effect at once.
* **Opening balance:** a new account opens with ₹0, or its opening balance moves from another active account of the **same customer** (recorded as a transfer). Staff with `PROCESS_TRANSACTIONS` may instead take the opening balance as cash. The maximum is ₹1 crore.
* **High-value code (`HighValueGuard`):** transfer, UPI, other-bank transfers, bill payments and repeat-payment setup need a one-time code (`HIGH_VALUE_TRANSFER`) once a payment, **or the customer's payments for the day together**, reach ₹50,000.
* **One-time codes:** stored only as a SHA-256 hash, compared in constant time, valid for 5 minutes, and burnt after 5 wrong tries. The code is returned in the API reply **only** when `app.otp.demo-mode=true`. Asking for a code for an unknown email gets the same reply as for a real one.
* **Sessions:** HTTP Basic is off; only JWTs from `/api/auth/login` (customers) and `/api/auth/staff/login` (staff and admin) work. A password reset or deactivating an employee signs out every token issued before it. Turning 2FA off needs the current password.
* **Passwords and PAN:** at least 8 characters with a letter and a number; PAN must look like `ABCDE1234F`.
* **Balances stay private:** the balance stored on a transfer is the sender's, so it is left out for the receiver and for staff who can't see the sending account (transaction lists and statements).
* **No double payouts:** money tables carry a `version` column (optimistic locking). Two requests that change the same FD, RD, loan, card, account and so on at once give one success and one `409 Conflict`.
* **Batch jobs:** each item (standing instruction, FD maturity, SIP, SWP, RD, late fee) runs in its own transaction, so one bad item doesn't roll back the rest. Savings interest is recorded in `batch_runs` and can run only once per month. An SWP payout can't be paid before its due date.
* **Missed batch jobs (`MissedJobsRunner`):** on start-up, and every hour, the app checks `batch_runs` and runs the daily batch (due 1:00 AM) and savings interest (due 2:00 AM on the 1st) if they were missed. Late interest is paid for every month since the last recorded one, on the balance the account had on that 1st and at that day's rate, so late deposits and accounts opened later earn nothing for it. With no recorded run, only the latest month is checked, and an account that already has that month's interest credit is skipped. The admin's buttons remain as a backup.
* **Other limits:** credit card limit up to ₹2,00,000; insurance claims can't add up to more than the cover; list pages return at most 200 rows; CSV statements neutralise formulas (`=`, `+`, `-`, `@`); unexpected errors return a generic message (details go to the log).
* **Metrics:** `/actuator/prometheus` is no longer public.

## 5. Configuration (environment variables)
| Variable | Default | What it does |
|---|---|---|
| `APP_JWT_SECRET` | empty | Key for signing tokens (at least 32 bytes). If empty, a random key is made at start-up and everyone is signed out on restart. **Set it in production.** |
| `APP_OTP_DEMO_MODE` | `false` | `true` shows one-time codes on screen (local demo without email). Keep `false` in production and configure mail. |
| `APP_SEED_ENABLED` | `true` | Loads the demo customers and staff. `docker-compose.yml` sets it to `false`. |
| `APP_BATCH_CATCH_UP` | `true` | Run missed batch jobs on start-up and every hour. |
| `APP_RATE_LIMIT_TRUST_FORWARDED_FOR` | `false` | Trust `X-Forwarded-For` for rate limiting. Turn on only behind your own proxy. |
| `SPRING_JPA_SHOW_SQL` | `false` | Log SQL. |
| `MYSQL_ROOT_PASSWORD` | required in Docker | Database password. Copy `.env.example` to `.env` and fill it in. |

Migration `V5__security_hardening.sql` adds the `version` columns, OTP hash and attempts, `users.credentials_changed_at` and the `batch_runs` table. It runs automatically on the next start.

Migration `V6__account_approval.sql` adds the requested opening balance and the approval record (who, when, note) to `accounts`. Existing accounts keep their status.

Migration `V8__branches.sql` adds the `branches` table and puts every existing customer and employee in one `Main Branch` (IFSC `NOVA0001001`).

## 6. Tests
Run `mvn test` (uses H2, no MySQL needed). 67 tests:
* `BankingFlowIntegrationTest`: end-to-end tour of all features with the current rules.
* `MoneyFlowIntegrationTest`: staff-only cash, exact transfers, failed transfers change nothing, other customers' accounts blocked, funded account opening, the ₹50,000 daily code rule, and races (parallel withdrawals never overdraw; breaking one FD six times at once pays once).
* `AccountApprovalIntegrationTest`: a customer's new account is unusable until approved, who may decide, rejection reasons, the status buttons can't skip the approval, and the opening balance moves once, on approval.
* `AuthSecurityIntegrationTest`: login portals, password and PAN rules, OTP brute-force lock, sign-out after password reset or deactivation, 2FA off needs password, Basic auth and anonymous metrics off.
* `RolesAndRatesIntegrationTest`: admin is IT-only, staff stay in their role, Loan Officer limit, rate maker-checker.
* `BranchIntegrationTest`: another branch's staff see empty lists and get `403` on every single record, requests go to the customer's branch, transfers and deposits across branches, moving customers and employees, reports per branch, and the rules for adding and closing branches.
* Unit tests: `HighValueGuardTest`, `StatementCsvSafetyTest`, `RateLimitFilterTest`.
