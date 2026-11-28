package com.spendwise.expense.service;

import com.spendwise.expense.client.BudgetClient;
import com.spendwise.expense.client.CategoryClient;
import com.spendwise.expense.client.NotificationClient;
import com.spendwise.expense.dto.CategoryDto;
import com.spendwise.expense.dto.ExpenseDto;
import com.spendwise.expense.dto.ExpenseRequest;
import com.spendwise.expense.entity.Expense;
import com.spendwise.expense.entity.ExpenseStatus;
import com.spendwise.expense.exception.BadRequestException;
import com.spendwise.expense.exception.ResourceNotFoundException;
import com.spendwise.expense.repository.ExpenseRepository;
import org.junit.jupiter.api.BeforeEach;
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
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("ExpenseService Unit & Exception Tests")
class ExpenseServiceTest {

    @Mock
    private ExpenseRepository expenseRepository;

    @Mock
    private CategoryClient categoryClient;

    @Mock
    private BudgetClient budgetClient;

    @Mock
    private NotificationClient notificationClient;

    @InjectMocks
    private ExpenseService expenseService;

    private ExpenseRequest validRequest;
    private CategoryDto activeCategory;

    @BeforeEach
    void setUp() {
        validRequest = new ExpenseRequest();
        validRequest.setCategoryId(1L);
        validRequest.setAmount(new BigDecimal("2500.00"));
        validRequest.setCurrency("INR");
        validRequest.setDescription("Client travel flight ticket");
        validRequest.setExpenseDate(LocalDate.now());
        validRequest.setMerchantName("IndiGo Airlines");

        activeCategory = new CategoryDto();
        activeCategory.setId(1L);
        activeCategory.setName("Travel");
        activeCategory.setActive(true);
    }

    @Test
    @DisplayName("Unit Test: Create expense saves DRAFT expense with generated number")
    void createExpense_ValidRequest_ReturnsDraftExpenseDto() {
        when(categoryClient.getCategoryById(1L)).thenReturn(activeCategory);
        when(expenseRepository.findMaxId()).thenReturn(Optional.of(41L));
        when(expenseRepository.save(any(Expense.class))).thenAnswer(inv -> {
            Expense e = inv.getArgument(0);
            e.setId(42L);
            return e;
        });

        ExpenseDto result = expenseService.createExpense(
                validRequest, 10L, "emp1@spendwise.com", "Engineering");

        assertThat(result).isNotNull();
        assertThat(result.getId()).isEqualTo(42L);
        assertThat(result.getStatus()).isEqualTo("DRAFT");
        assertThat(result.getAmount()).isEqualByComparingTo("2500.00");
        assertThat(result.getCategoryName()).isEqualTo("Travel");
        assertThat(result.getDepartment()).isEqualTo("Engineering");
        assertThat(result.getExpenseNumber()).matches("EXP-\\d{4}-00042");
        verify(expenseRepository).save(any(Expense.class));
    }

    @Test
    @DisplayName("Unit Test: Submit DRAFT expense transitions status to SUBMITTED and notifies")
    void submitExpense_DraftExpense_TransitionsToSubmitted() {
        Expense draft = Expense.builder()
                .id(5L)
                .expenseNumber("EXP-2026-00005")
                .employeeId(10L)
                .employeeEmail("emp1@spendwise.com")
                .department("Engineering")
                .amount(new BigDecimal("1200.00"))
                .currency("INR")
                .status(ExpenseStatus.DRAFT)
                .build();

        when(expenseRepository.findById(5L)).thenReturn(Optional.of(draft));
        when(expenseRepository.save(any(Expense.class))).thenAnswer(inv -> inv.getArgument(0));

        ExpenseDto result = expenseService.submitExpense(5L, 10L);

        assertThat(result.getStatus()).isEqualTo("SUBMITTED");
        assertThat(result.getSubmittedAt()).isNotNull();
        verify(notificationClient).sendNotification(
                eq(10L), eq("emp1@spendwise.com"), eq("Expense Submitted"), anyString(), eq("EXPENSE_SUBMITTED"));
    }

    @Test
    @DisplayName("Unit Test: Approve SUBMITTED expense updates status, budget spending, and notifies employee")
    void approveExpense_SubmittedExpense_UpdatesStatusAndBudget() {
        Expense submitted = Expense.builder()
                .id(7L)
                .expenseNumber("EXP-2026-00007")
                .employeeId(10L)
                .employeeEmail("emp1@spendwise.com")
                .department("Engineering")
                .categoryId(1L)
                .amount(new BigDecimal("3500.00"))
                .currency("INR")
                .status(ExpenseStatus.SUBMITTED)
                .build();

        when(expenseRepository.findById(7L)).thenReturn(Optional.of(submitted));
        when(expenseRepository.save(any(Expense.class))).thenAnswer(inv -> inv.getArgument(0));

        ExpenseDto result = expenseService.approveExpense(7L, 2L, "Manager User");

        assertThat(result.getStatus()).isEqualTo("APPROVED");
        assertThat(result.getApprovedByName()).isEqualTo("Manager User");
        assertThat(result.getApprovedAt()).isNotNull();
        verify(budgetClient).updateSpending("Engineering", 1L, new BigDecimal("3500.00"));
        verify(notificationClient).sendNotification(
                eq(10L), eq("emp1@spendwise.com"), eq("Expense Approved"), anyString(), eq("EXPENSE_APPROVED"));
    }

    @Test
    @DisplayName("Exception Test: Approve nonexistent expense throws ResourceNotFoundException")
    void approveExpense_NonexistentExpense_ThrowsResourceNotFoundException() {
        when(expenseRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> expenseService.approveExpense(999L, 2L, "Manager User"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Expense not found with id: 999");

        verifyNoInteractions(budgetClient, notificationClient);
    }

    @Test
    @DisplayName("Exception Test: Approve DRAFT expense throws BadRequestException")
    void approveExpense_DraftExpense_ThrowsBadRequestException() {
        Expense draft = Expense.builder()
                .id(8L)
                .status(ExpenseStatus.DRAFT)
                .build();
        when(expenseRepository.findById(8L)).thenReturn(Optional.of(draft));

        assertThatThrownBy(() -> expenseService.approveExpense(8L, 2L, "Manager User"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Only SUBMITTED or UNDER_REVIEW expenses can be approved");

        verifyNoInteractions(budgetClient);
    }

    @Test
    @DisplayName("Exception Test: Reject expense without reason throws BadRequestException")
    void rejectExpense_BlankReason_ThrowsBadRequestException() {
        Expense submitted = Expense.builder()
                .id(9L)
                .status(ExpenseStatus.SUBMITTED)
                .build();
        when(expenseRepository.findById(9L)).thenReturn(Optional.of(submitted));

        assertThatThrownBy(() -> expenseService.rejectExpense(9L, 2L, "Manager User", "   "))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Rejection reason is required");
    }
}
