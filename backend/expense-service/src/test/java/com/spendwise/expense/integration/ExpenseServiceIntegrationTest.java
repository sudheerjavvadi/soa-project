package com.spendwise.expense.integration;

import com.spendwise.expense.client.BudgetClient;
import com.spendwise.expense.client.CategoryClient;
import com.spendwise.expense.client.NotificationClient;
import com.spendwise.expense.dto.CategoryDto;
import com.spendwise.expense.dto.ExpenseDto;
import com.spendwise.expense.dto.ExpenseRequest;
import com.spendwise.expense.entity.Expense;
import com.spendwise.expense.entity.ExpenseStatus;
import com.spendwise.expense.exception.ResourceNotFoundException;
import com.spendwise.expense.repository.ExpenseRepository;
import com.spendwise.expense.service.ExpenseService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("ExpenseService Database Integration Tests")
class ExpenseServiceIntegrationTest {

    @Autowired
    private ExpenseService expenseService;

    @Autowired
    private ExpenseRepository expenseRepository;

    @MockBean
    private CategoryClient categoryClient;

    @MockBean
    private BudgetClient budgetClient;

    @MockBean
    private NotificationClient notificationClient;

    @BeforeEach
    void setUp() {
        CategoryDto travel = new CategoryDto();
        travel.setId(1L);
        travel.setName("Travel");
        travel.setActive(true);
        when(categoryClient.getCategoryById(1L)).thenReturn(travel);
    }

    @Test
    @DisplayName("Integration Test: Create expense persists entity in H2 database")
    void createExpense_PersistsToDatabase() {
        ExpenseRequest req = new ExpenseRequest();
        req.setCategoryId(1L);
        req.setAmount(new BigDecimal("4200.50"));
        req.setCurrency("INR");
        req.setDescription("Flight booking for client demo");
        req.setExpenseDate(LocalDate.now());
        req.setMerchantName("Air India");

        ExpenseDto created = expenseService.createExpense(
                req, 101L, "emp1@spendwise.com", "Engineering");

        assertThat(created.getId()).isNotNull();
        assertThat(created.getStatus()).isEqualTo("DRAFT");

        Expense savedInDb = expenseRepository.findById(created.getId()).orElseThrow();
        assertThat(savedInDb.getAmount()).isEqualByComparingTo("4200.50");
        assertThat(savedInDb.getEmployeeEmail()).isEqualTo("emp1@spendwise.com");
        assertThat(savedInDb.getDepartment()).isEqualTo("Engineering");
        assertThat(savedInDb.getCategoryName()).isEqualTo("Travel");
        assertThat(savedInDb.getStatus()).isEqualTo(ExpenseStatus.DRAFT);
    }

    @Test
    @DisplayName("Integration Test: Submit and approve expense updates database and triggers BudgetClient")
    void submitAndApproveExpense_UpdatesDatabaseAndCallsBudgetUpdate() {
        ExpenseRequest req = new ExpenseRequest();
        req.setCategoryId(1L);
        req.setAmount(new BigDecimal("3000.00"));
        req.setCurrency("INR");
        req.setDescription("Hotel accommodation for conference");
        req.setExpenseDate(LocalDate.now());

        ExpenseDto created = expenseService.createExpense(
                req, 102L, "emp2@spendwise.com", "Engineering");
        ExpenseDto submitted = expenseService.submitExpense(created.getId(), 102L);
        assertThat(submitted.getStatus()).isEqualTo("SUBMITTED");

        ExpenseDto approved = expenseService.approveExpense(
                created.getId(), 201L, "Manager One");

        assertThat(approved.getStatus()).isEqualTo("APPROVED");

        Expense fromDb = expenseRepository.findById(created.getId()).orElseThrow();
        assertThat(fromDb.getStatus()).isEqualTo(ExpenseStatus.APPROVED);
        assertThat(fromDb.getApprovedBy()).isEqualTo(201L);
        assertThat(fromDb.getApprovedByName()).isEqualTo("Manager One");

        verify(budgetClient).updateSpending("Engineering", 1L, new BigDecimal("3000.00"));
        verify(notificationClient).sendNotification(
                eq(102L), eq("emp2@spendwise.com"), eq("Expense Approved"), anyString(), eq("EXPENSE_APPROVED"));
    }

    @Test
    @DisplayName("Integration Test: Approving nonexistent expense ID throws ResourceNotFoundException")
    void approveNonexistentExpense_ThrowsResourceNotFoundException() {
        assertThatThrownBy(() -> expenseService.approveExpense(88888L, 201L, "Manager One"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Expense not found with id: 88888");
    }
}
