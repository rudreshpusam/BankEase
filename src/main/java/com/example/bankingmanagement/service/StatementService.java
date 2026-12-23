package com.example.bankingmanagement.service;

import com.example.bankingmanagement.exception.ResourceNotFoundException;
import com.example.bankingmanagement.model.*;
import com.example.bankingmanagement.repository.*;
import com.example.bankingmanagement.security.CurrentUserService;
import com.lowagie.text.Document;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class StatementService {

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final LoanRepository loanRepository;
    private final CustomerRepository customerRepository;
    private final FixedDepositRepository fdRepository;
    private final RecurringDepositRepository rdRepository;
    private final CurrentUserService currentUserService;

    public String generateAccountCsv(String accountNumber) {
        Account account = accountRepository.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + accountNumber));
        currentUserService.assertAccountAccess(account, Permission.PROCESS_TRANSACTIONS);

        List<Transaction> txs = transactionRepository.findAllByAccountIdOrderByCreatedAtDesc(account.getId());
        StringBuilder sb = new StringBuilder();
        sb.append("Reference,Type,SourceAccount,TargetAccount,Amount,BalanceAfter,Description,Timestamp\n");
        for (Transaction tx : txs) {
            sb.append(tx.getReferenceNumber()).append(',')
              .append(tx.getType()).append(',')
              .append(tx.getSourceAccount() != null ? tx.getSourceAccount().getAccountNumber() : "").append(',')
              .append(tx.getTargetAccount() != null ? tx.getTargetAccount().getAccountNumber() : "").append(',')
              .append(tx.getAmount()).append(',')
              .append(balanceText(tx)).append(',')
              .append('"').append(csvSafe(tx.getDescription())).append('"').append(',')
              .append(tx.getCreatedAt()).append('\n');
        }
        return sb.toString();
    }

    public byte[] generateAccountPdf(String accountNumber) {
        Account account = accountRepository.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + accountNumber));
        currentUserService.assertAccountAccess(account, Permission.PROCESS_TRANSACTIONS);

        List<Transaction> txs = transactionRepository.findAllByAccountIdOrderByCreatedAtDesc(account.getId());
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document();
        PdfWriter.getInstance(doc, out);
        doc.open();

        Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16);
        doc.add(new Paragraph("NovaBank — Account Statement", titleFont));
        doc.add(new Paragraph("Account Number: " + account.getAccountNumber() + " (" + account.getAccountType() + ")"));
        doc.add(new Paragraph("Account Holder: " + account.getCustomer().getFullName()));
        doc.add(new Paragraph("Current Balance: INR " + account.getBalance()));
        doc.add(new Paragraph("Generated Date: " + LocalDate.now()));
        doc.add(new Paragraph(" "));

        PdfPTable table = new PdfPTable(5);
        table.setWidthPercentage(100);
        table.addCell("Reference");
        table.addCell("Type");
        table.addCell("Amount (INR)");
        table.addCell("Balance After");
        table.addCell("Description");

        for (Transaction tx : txs) {
            table.addCell(tx.getReferenceNumber());
            table.addCell(tx.getType().name());
            table.addCell(tx.getAmount().toString());
            table.addCell(balanceText(tx));
            table.addCell(tx.getDescription() != null ? tx.getDescription() : "-");
        }
        doc.add(table);
        doc.close();
        return out.toByteArray();
    }

    /** Empty for money received from an account the reader can't see, because the balance is the sender's. */
    private String balanceText(Transaction tx) {
        return currentUserService.canSeeBalance(tx.balanceAccount()) ? tx.getBalanceAfter().toString() : "";
    }

    public byte[] generateLoanAmortizationPdf(String loanNumber) {
        Loan loan = loanRepository.findByLoanNumber(loanNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Loan not found: " + loanNumber));
        currentUserService.assertCustomerAccess(loan.getCustomer().getId(), Permission.MANAGE_LOANS);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document();
        PdfWriter.getInstance(doc, out);
        doc.open();

        Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16);
        doc.add(new Paragraph("NovaBank — Loan Amortization Schedule", titleFont));
        doc.add(new Paragraph("Loan Number: " + loan.getLoanNumber() + " (" + loan.getLoanType() + ")"));
        doc.add(new Paragraph("Borrower: " + loan.getCustomer().getFullName()));
        doc.add(new Paragraph("Principal: INR " + loan.getPrincipalAmount() + " | Rate: " + loan.getAnnualInterestRate() + "% | EMI: INR " + loan.getEmiAmount()));
        doc.add(new Paragraph(" "));

        PdfPTable table = new PdfPTable(5);
        table.setWidthPercentage(100);
        table.addCell("Month");
        table.addCell("EMI (INR)");
        table.addCell("Principal Paid");
        table.addCell("Interest Paid");
        table.addCell("Ending Balance");

        BigDecimal balance = loan.getPrincipalAmount();
        double monthlyRate = loan.getAnnualInterestRate().doubleValue() / 1200.0;
        for (int m = 1; m <= loan.getTenureMonths(); m++) {
            BigDecimal interest = balance.multiply(BigDecimal.valueOf(monthlyRate)).setScale(2, RoundingMode.HALF_UP);
            BigDecimal principalPaid = loan.getEmiAmount().subtract(interest);
            if (principalPaid.compareTo(balance) > 0 || m == loan.getTenureMonths()) {
                principalPaid = balance;
            }
            BigDecimal emiUsed = principalPaid.add(interest).setScale(2, RoundingMode.HALF_UP);
            balance = balance.subtract(principalPaid).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);

            table.addCell(String.valueOf(m));
            table.addCell(emiUsed.toString());
            table.addCell(principalPaid.toString());
            table.addCell(interest.toString());
            table.addCell(balance.toString());
        }

        doc.add(table);
        doc.close();
        return out.toByteArray();
    }

    public byte[] generateTaxCertificatePdf(Long customerId) {
        currentUserService.assertCustomerAccess(customerId, Permission.VIEW_REPORTS);
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + customerId));

        List<FixedDeposit> fds = fdRepository.findByCustomerId(customerId);
        List<RecurringDeposit> rds = rdRepository.findByCustomerId(customerId);

        BigDecimal projectedFdInterest = fds.stream()
                .map(fd -> fd.getMaturityAmount().subtract(fd.getPrincipalAmount()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal projectedRdInterest = rds.stream()
                .map(rd -> rd.getMaturityAmount().subtract(rd.getMonthlyInstallment().multiply(BigDecimal.valueOf(rd.getTenureMonths()))))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalInterest = projectedFdInterest.add(projectedRdInterest).setScale(2, RoundingMode.HALF_UP);
        BigDecimal tdsDeducted = totalInterest.compareTo(new BigDecimal("40000.00")) > 0
                ? totalInterest.multiply(new BigDecimal("0.10")).setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document();
        PdfWriter.getInstance(doc, out);
        doc.open();

        Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16);
        doc.add(new Paragraph("NovaBank — Annual Interest & TDS Tax Certificate", titleFont));
        doc.add(new Paragraph("Customer: " + customer.getFullName() + " | PAN: " + customer.getPanNumber()));
        doc.add(new Paragraph("Assessment Year: " + LocalDate.now().getYear() + "-" + (LocalDate.now().getYear() + 1)));
        doc.add(new Paragraph(" "));
        doc.add(new Paragraph("Active/Total FDs: " + fds.size() + " | Projected FD Interest: INR " + projectedFdInterest));
        doc.add(new Paragraph("Active/Total RDs: " + rds.size() + " | Projected RD Interest: INR " + projectedRdInterest));
        doc.add(new Paragraph("Total Interest Income: INR " + totalInterest));
        doc.add(new Paragraph("Estimated TDS (10% above INR 40,000 threshold): INR " + tdsDeducted));
        doc.close();
        return out.toByteArray();
    }

    /** Stops a description like "=HYPERLINK(...)" from running as a formula when the CSV is opened in Excel. */
    static String csvSafe(String text) {
        if (text == null) {
            return "";
        }
        String clean = text.replace("\"", "'");
        if (!clean.isEmpty() && "=+-@\t\r".indexOf(clean.charAt(0)) >= 0) {
            clean = "'" + clean;
        }
        return clean;
    }
}
