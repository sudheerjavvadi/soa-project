package com.spendwise.budget.integration;

import com.spendwise.budget.dto.BudgetDto;
import com.spendwise.budget.dto.BudgetRequest;
import com.spendwise.budget.entity.Budget;
import com.spendwise.budget.entity.BudgetStatus;
import com.spendwise.budget.repository.BudgetRepository;
import com.spendwise.budget.service.BudgetService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("BudgetService Database Integration Tests")
class BudgetServiceIntegrationTest {

    @Autowired
    private BudgetService budgetService;

    @Autowired
    private BudgetRepository budgetRepository;

    @Test
    @DisplayName("Integration Test: Approval spending update recalculates and persists budget in H2 database")
    void updateSpending_PersistsRecalculatedBudgetInDatabase() {
        LocalDate now = LocalDate.now();
        BudgetRequest req = new BudgetRequest();
        req.setDepartment("Engineering");
        req.setCategoryId(1L);
        req.setCategoryName("Travel");
        req.setFinancialYear(now.getYear());
        req.setMonth(now.getMonthValue());
        req.setAllocatedAmount(new BigDecimal("10000.00"));

        BudgetDto created = budgetService.createBudget(req);
        assertThat(created.getStatus()).isEqualTo("NORMAL");

        // Simulate approving an expense of 8,200 INR
        budgetService.updateSpending("Engineering", 1L, new BigDecimal("8200.00"));

        Budget updated = budgetRepository.findById(created.getId()).orElseThrow();
        assertThat(updated.getSpentAmount()).isEqualByComparingTo("8200.00");
        assertThat(updated.getRemainingAmount()).isEqualByComparingTo("1800.00");
        assertThat(updated.getUtilizationPercentage()).isEqualByComparingTo("82.00");
        assertThat(updated.getStatus()).isEqualTo(BudgetStatus.WARNING);
    }
}
