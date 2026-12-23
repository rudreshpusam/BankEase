package com.example.bankingmanagement.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** A transaction note must never run as a spreadsheet formula when a customer opens the CSV statement. */
class StatementCsvSafetyTest {

    @Test
    void formulasAreNeutralised() {
        assertThat(StatementService.csvSafe("=HYPERLINK(\"http://evil\")")).isEqualTo("'=HYPERLINK('http://evil')");
        assertThat(StatementService.csvSafe("+1+1")).startsWith("'");
        assertThat(StatementService.csvSafe("-2+3")).startsWith("'");
        assertThat(StatementService.csvSafe("@SUM(A1)")).startsWith("'");
        assertThat(StatementService.csvSafe("\tcmd")).startsWith("'");
    }

    @Test
    void ordinaryTextIsKept() {
        assertThat(StatementService.csvSafe("Rent for March")).isEqualTo("Rent for March");
        assertThat(StatementService.csvSafe("He said \"hi\"")).isEqualTo("He said 'hi'");
        assertThat(StatementService.csvSafe(null)).isEmpty();
        assertThat(StatementService.csvSafe("")).isEmpty();
    }
}
