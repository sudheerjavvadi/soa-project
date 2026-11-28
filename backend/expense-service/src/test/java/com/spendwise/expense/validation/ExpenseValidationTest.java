package com.spendwise.expense.validation;

import com.spendwise.expense.dto.ExpenseRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ExpenseRequest Validation Tests")
class ExpenseValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    private ExpenseRequest buildValidRequest() {
        ExpenseRequest req = new ExpenseRequest();
        req.setCategoryId(1L);
        req.setAmount(new BigDecimal("500.00"));
        req.setCurrency("INR");
        req.setDescription("Team lunch meeting");
        req.setExpenseDate(LocalDate.now());
        return req;
    }

    @Test
    @DisplayName("Validation Test: Valid ExpenseRequest passes with zero violations")
    void validExpenseRequest_PassesValidation() {
        ExpenseRequest req = buildValidRequest();

        Set<ConstraintViolation<ExpenseRequest>> violations = validator.validate(req);

        assertThat(violations).isEmpty();
    }

    @Test
    @DisplayName("Validation Test: Reject expense with negative amount")
    void negativeAmount_FailsValidation() {
        ExpenseRequest req = buildValidRequest();
        req.setAmount(new BigDecimal("-150.00"));

        Set<ConstraintViolation<ExpenseRequest>> violations = validator.validate(req);

        assertThat(violations)
                .isNotEmpty()
                .extracting(ConstraintViolation::getMessage)
                .contains("Amount must be greater than 0");
    }

    @Test
    @DisplayName("Validation Test: Reject expense with zero amount")
    void zeroAmount_FailsValidation() {
        ExpenseRequest req = buildValidRequest();
        req.setAmount(BigDecimal.ZERO);

        Set<ConstraintViolation<ExpenseRequest>> violations = validator.validate(req);

        assertThat(violations)
                .isNotEmpty()
                .extracting(ConstraintViolation::getMessage)
                .contains("Amount must be greater than 0");
    }

    @Test
    @DisplayName("Validation Test: Reject expense with short description")
    void shortDescription_FailsValidation() {
        ExpenseRequest req = buildValidRequest();
        req.setDescription("Food");

        Set<ConstraintViolation<ExpenseRequest>> violations = validator.validate(req);

        assertThat(violations)
                .isNotEmpty()
                .extracting(ConstraintViolation::getMessage)
                .contains("Description must be between 5 and 500 characters");
    }

    @Test
    @DisplayName("Validation Test: Reject expense with future date")
    void futureExpenseDate_FailsValidation() {
        ExpenseRequest req = buildValidRequest();
        req.setExpenseDate(LocalDate.now().plusDays(3));

        Set<ConstraintViolation<ExpenseRequest>> violations = validator.validate(req);

        assertThat(violations)
                .isNotEmpty()
                .extracting(ConstraintViolation::getMessage)
                .contains("Expense date cannot be in the future");
    }
}
