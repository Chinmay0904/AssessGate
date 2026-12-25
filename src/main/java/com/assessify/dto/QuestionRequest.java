package com.assessify.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/**
 * Question editor payload: the question text, its marks, exactly four options and one correct answer.
 */
public class QuestionRequest {

    @NotBlank(message = "Question text is required")
    @Size(min = 5, max = 1000, message = "Question text must be between 5 and 1000 characters")
    private String questionText;

    @NotNull(message = "Marks are required")
    @DecimalMin(value = "0.5", message = "Marks must be at least 0.5")
    @DecimalMax(value = "100", message = "Marks must be at most 100")
    @Digits(integer = 3, fraction = 2, message = "Marks may have at most 2 decimals")
    private BigDecimal points;

    @NotBlank(message = "Option A is required")
    @Size(max = 500, message = "Option text must be at most 500 characters")
    private String option1;

    @NotBlank(message = "Option B is required")
    @Size(max = 500, message = "Option text must be at most 500 characters")
    private String option2;

    @NotBlank(message = "Option C is required")
    @Size(max = 500, message = "Option text must be at most 500 characters")
    private String option3;

    @NotBlank(message = "Option D is required")
    @Size(max = 500, message = "Option text must be at most 500 characters")
    private String option4;

    @NotNull(message = "Select the correct option")
    @Min(value = 1, message = "Correct option must be A, B, C or D")
    @Max(value = 4, message = "Correct option must be A, B, C or D")
    private Integer correctOption;

    public List<String> optionTexts() {
        return java.util.Arrays.asList(option1, option2, option3, option4);
    }

    public String getQuestionText() {
        return questionText;
    }

    public void setQuestionText(String questionText) {
        this.questionText = questionText == null ? null : questionText.strip();
    }

    public BigDecimal getPoints() {
        return points;
    }

    public void setPoints(BigDecimal points) {
        this.points = points;
    }

    public String getOption1() {
        return option1;
    }

    public void setOption1(String option1) {
        this.option1 = option1;
    }

    public String getOption2() {
        return option2;
    }

    public void setOption2(String option2) {
        this.option2 = option2;
    }

    public String getOption3() {
        return option3;
    }

    public void setOption3(String option3) {
        this.option3 = option3;
    }

    public String getOption4() {
        return option4;
    }

    public void setOption4(String option4) {
        this.option4 = option4;
    }

    public Integer getCorrectOption() {
        return correctOption;
    }

    public void setCorrectOption(Integer correctOption) {
        this.correctOption = correctOption;
    }
}
