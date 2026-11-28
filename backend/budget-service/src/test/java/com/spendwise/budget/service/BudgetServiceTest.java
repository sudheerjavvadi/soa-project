package com.spendwise.budget.service;

import com.spendwise.budget.dto.BudgetDto;
import com.spendwise.budget.dto.BudgetRequest;
import com.spendwise.budget.entity.Budget;
import com.spendwise.budget.entity.BudgetStatus;
import com.spendwise.budget.exception.ResourceAlreadyExistsException;
import com.spendwise.budget.exception.ResourceNotFoundException;
import com.spendwise.budget.repository.BudgetRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("BudgetService Unit & Calculation Tests")
class BudgetServiceTest {

    @Mock
    private BudgetRepository budgetRepository;

    @InjectMocks
    private BudgetService budgetService;

    @Test
    @DisplayName("Unit Test: Create budget initializes zero spent, full remaining, and NORMAL status")
    void createBudget_ValidRequest_InitializesCorrectly() {
        BudgetRequest req = new BudgetRequest();
        req.setDepartment("Engineering");
        req.setCategoryId(1L);
        req.setCategoryName("Travel");
        req.setFinancialYear(2026);
        req.setMonth(11);
        req.setAllocatedAmount(new BigDecimal("50000.00"));

        when(budgetRepository.findByDepartmentAndCategoryIdAndFinancialYearAndMonth(
                "Engineering", 1L, 2026, 11)).thenReturn(Optional.empty());
        when(budgetRepository.save(any(Budget.class))).thenAnswer(inv -> {
            Budget b = inv.getArgument(0);
            b.setId(1L);
            return b;
        });

        BudgetDto result = budgetService.createBudget(req);

        assertThat(result.getSpentAmount()).isEqualByComparingTo("0.00");
        assertThat(result.getRemainingAmount()).isEqualByComparingTo("50000.00");
        assertThat(result.getUtilizationPercentage()).isEqualByComparingTo("0.00");
        assertThat(result.getStatus()).isEqualTo("NORMAL");
    }

    @Test
    @DisplayName("Unit Test: Spending reaching 85% transitions budget to WARNING")
    void updateSpending_ReachesWarningThreshold_SetsWarningStatus() {
        LocalDate now = LocalDate.now();
        Budget existing = Budget.builder()
                .id(1L)
                .department("Engineering")
                .categoryId(1L)
                .financialYear(now.getYear())
                .month(now.getMonthValue())
                .allocatedAmount(new BigDecimal("10000.00"))
                .spentAmount(new BigDecimal("5000.00"))
                .remainingAmount(new BigDecimal("5000.00"))
                .utilizationPercentage(new BigDecimal("50.00"))
                .status(BudgetStatus.NORMAL)
                .build();

        when(budgetRepository.findByDepartmentAndCategoryIdAndFinancialYearAndMonth(
                "Engineering", 1L, now.getYear(), now.getMonthValue()))
                .thenReturn(Optional.of(existing));
        when(budgetRepository.save(any(Budget.class))).thenAnswer(inv -> inv.getArgument(0));

        budgetService.updateSpending("Engineering", 1L, new BigDecimal("3500.00"));

        assertThat(existing.getSpentAmount()).isEqualByComparingTo("8500.00");
        assertThat(existing.getRemainingAmount()).isEqualByComparingTo("1500.00");
        assertThat(existing.getUtilizationPercentage()).isEqualByComparingTo("85.00");
        assertThat(existing.getStatus()).isEqualTo(BudgetStatus.WARNING);
        verify(budgetRepository).save(existing);
    }

    @Test
    @DisplayName("Unit Test: Spending exceeding 100% transitions budget to EXCEEDED with negative remaining")
    void updateSpending_ExceedsAllocated_SetsExceededStatus() {
        LocalDate now = LocalDate.now();
        Budget existing = Budget.builder()
                .id(2L)
                .department("Marketing")
                .categoryId(2L)
                .financialYear(now.getYear())
                .month(now.getMonthValue())
                .allocatedAmount(new BigDecimal("10000.00"))
                .spentAmount(new BigDecimal("9000.00"))
                .remainingAmount(new BigDecimal("1000.00"))
                .utilizationPercentage(new BigDecimal("90.00"))
                .status(BudgetStatus.CRITICAL)
                .build();

        when(budgetRepository.findByDepartmentAndCategoryIdAndFinancialYearAndMonth(
                "Marketing", 2L, now.getYear(), now.getMonthValue()))
                .thenReturn(Optional.of(existing));
        when(budgetRepository.save(any(Budget.class))).thenAnswer(inv -> inv.getArgument(0));

        budgetService.updateSpending("Marketing", 2L, new BigDecimal("2000.00"));

        assertThat(existing.getSpentAmount()).isEqualByComparingTo("11000.00");
        assertThat(existing.getRemainingAmount()).isEqualByComparingTo("-1000.00");
        assertThat(existing.getUtilizationPercentage()).isEqualByComparingTo("110.00");
        assertThat(existing.getStatus()).isEqualTo(BudgetStatus.EXCEEDED);
    }

    @Test
    @DisplayName("Exception Test: Duplicate budget throws ResourceAlreadyExistsException")
    void createBudget_Duplicate_ThrowsResourceAlreadyExistsException() {
        BudgetRequest req = new BudgetRequest();
        req.setDepartment("Engineering");
        req.setCategoryId(1L);
        req.setFinancialYear(2026);
        req.setMonth(11);
        req.setAllocatedAmount(new BigDecimal("10000.00"));

        when(budgetRepository.findByDepartmentAndCategoryIdAndFinancialYearAndMonth(
                "Engineering", 1L, 2026, 11)).thenReturn(Optional.of(new Budget()));

        assertThatThrownBy(() -> budgetService.createBudget(req))
                .isInstanceOf(ResourceAlreadyExistsException.class)
                .hasMessageContaining("Budget already exists");
    }

    @Test
    @DisplayName("Exception Test: Fetching nonexistent budget throws ResourceNotFoundException")
    void getBudgetById_Nonexistent_ThrowsResourceNotFoundException() {
        when(budgetRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> budgetService.getBudgetById(404L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Budget not found with id: 404");
    }
}
