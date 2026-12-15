package com.daelim.supportfit.consultation;

import static org.junit.jupiter.api.Assertions.*;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class RentNoticeReviewTests {
    private final ChatAgeProfile.View age = new ChatAgeProfile.View(1, 19, "CONFIRMED",
            ChatAgeProfile.Basis.INTERNATIONAL, LocalDate.of(2026, 12, 1));

    @Test void asksOnlyWhenBirthYearCouldChangeResult() {
        assertEquals("SEPARATE", RentNoticeReview.evaluate(age,
                new RentNoticeReview.Answers(null, false, null, null)).next());
        var boundary = new ChatAgeProfile.View(1, 18, "CONFIRMED",
                ChatAgeProfile.Basis.INTERNATIONAL, LocalDate.of(2026, 12, 1));
        assertEquals("YEAR", RentNoticeReview.evaluate(boundary,
                new RentNoticeReview.Answers(null, false, null, null)).next());
    }

    @Test void stopsOnMismatchAndKeepsIncomeUnresolved() {
        assertEquals("조건 불일치", RentNoticeReview.evaluate(age,
                new RentNoticeReview.Answers(1990, false, null, null)).status());
        assertEquals("추가 확인 필요", RentNoticeReview.evaluate(age,
                new RentNoticeReview.Answers(2007, false, RentNoticeReview.Answer.YES,
                        RentNoticeReview.Answer.NO)).status());
    }
}
