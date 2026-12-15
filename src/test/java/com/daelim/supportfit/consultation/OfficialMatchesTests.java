package com.daelim.supportfit.consultation;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties="supportfit.privacy-version=test-v1")
@Transactional
class OfficialMatchesTests {
    @Autowired OfficialMatches matches;
    @Autowired ConsultationSessionService sessions;
    @Autowired ChatTurnService chat;
    @Autowired ChatAgeProfile profiles;
    @Autowired RegionProfile regions;
    @Autowired InterestProfile interests;
    @Autowired SampleChecklist preparation;
    @Autowired JdbcTemplate jdbc;

    @Autowired InterviewGuidance interviews;
    @Autowired OfficialReviewHistory history;

    @Test void recordsGeneralMatchesOncePerProfile() {
        var session = sessions.create(true, "test-v1");
        var id = session.sessionId();
        var token = session.sessionToken();
        var candidates = matches.evaluate(id, token).getBody().candidates();
        matches.evaluate(id, token);
        var entries = history.history(id, token).getBody();
        assertThat(entries).isNotEmpty().noneMatch(ReviewSnapshots.Snapshot::stale);
        assertThat(entries).hasSize((int) candidates.stream()
                .filter(item -> !item.guided() && item.interview() == null).count());
        regions.update(id, token, profiles.get(id, token).profileVersion(), RegionProfile.Region.ANSAN);
        matches.evaluate(id, token);
        var revised = history.history(id, token).getBody();
        assertThat(revised.stream().filter(ReviewSnapshots.Snapshot::stale).count()).isEqualTo(entries.size());
        assertThat(revised).anyMatch(entry -> !entry.stale());
    }

    @Test void comparesHouseholdAndIncomeWithoutGuessingAmounts() {
        seedChildBenefit();
        jdbc.update("""
                update ansan_body set conditions_json='[{"field":"HOUSEHOLD_SIZE","expression":"3인 이상 가구","evidence":"가구"},
                {"field":"MEDIAN_INCOME","expression":"중위소득 150% 미만","evidence":"소득"}]'
                where source_title='아이키움지원금'
                """);
        var session = sessions.create(true, "test-v1");
        var id = session.sessionId();
        var token = session.sessionToken();
        assertThat(chat.send(id, token, "[아이키움지원금] 내 조건 확인해줘").reply().getContent()).contains("몇 인");
        assertThat(chat.send(id, token, "3인 가구입니다").reply().getContent()).contains("중위소득");
        assertThat(chat.send(id, token, "300만원").reply().getContent()).contains("중위소득");
        assertThat(chat.send(id, token, "149.9%").reply().getContent()).contains("150% 미만 — 일치");
        chat.send(id, token, "다시 확인하기");
        chat.send(id, token, "4명");
        assertThat(chat.send(id, token, "150%").reply().getContent()).contains("150% 미만 — 불일치");
    }

    @Test void comparesEachIncomeLimitAndKeepsYesNoAnswersSeparate() {
        seedChildBenefit();
        jdbc.update("""
                update ansan_body set conditions_json='[
                    {"field":"MEDIAN_INCOME","expression":"중위소득 100% 이하","evidence":"유형 A"},
                    {"field":"MEDIAN_INCOME","expression":"중위소득 100％이하","evidence":"반복"},
                    {"field":"MEDIAN_INCOME","expression":"중위소득 150% 이하","evidence":"유형 B"}]'
                where source_title='아이키움지원금'
                """);
        var session = sessions.create(true, "test-v1");
        var id = session.sessionId();
        var token = session.sessionToken();
        chat.send(id, token, "[아이키움지원금] 내 조건 확인해줘");
        var result = chat.send(id, token, "120%").reply().getContent();
        assertThat(result).contains("100% 이하 — 불일치", "150% 이하 — 일치", "대상 유형별").doesNotContain("100％");
        chat.send(id, token, "다시 확인하기");
        assertThat(chat.send(id, token, "아니요").reply().getContent()).contains("150% 이하");
        assertThat(chat.send(id, token, "네").reply().getContent()).contains("100% 이하 — 불일치", "150% 이하 — 일치");
    }

    private void seedChildBenefit() {
        jdbc.update("insert into ansan_notice_index values('B0214','777',current_date,'아이키움지원금','아이키움지원금',current_timestamp)");
        jdbc.update("""
                insert into ansan_body(source_board,source_number,source_title,checked_at,candidate,evidence,conditions_json) values('B0214','777','아이키움지원금',current_timestamp,true,'신청기간 : 매월 1일~15일',
                '[{"field":"CHILD_MONTHS","expression":"24개월 ~ 47개월 아동","evidence":"아동"},
                  {"field":"MEDIAN_INCOME","expression":"기준중위소득 150%이하","evidence":"소득"}]')
                """);
    }

    @Test void answersInterruptionAndResumesOnlyMissingFields() {
        seedChildBenefit();
        var session = sessions.create(true, "test-v1");
        var id = session.sessionId();
        var token = session.sessionToken();
        var first = chat.send(id, token, "아이키움지원금 받을 수 있어요?").reply();
        assertThat(first.getContent()).contains("24개월").doesNotContain("소득");
        assertThat(chat.send(id, token, "아이가 30개월이에요").reply().getContent()).contains("소득").doesNotContain("24개월");
        assertThat(chat.send(id, token, "신청은 언제 해요?").reply().getContent()).contains("매월", "소득");
        assertThat(chat.send(id, token, "그만").reply().getContent()).contains("멈출게요");
        var next = chat.send(id, token, "이어서 확인").reply();
        assertThat(next.getContent()).contains("소득").doesNotContain("24개월");
        assertThatThrownBy(() -> chat.send(id, token, "네", first.getId())).isInstanceOf(ResponseStatusException.class);
    }

    @Test void usesMonthsInOpeningAndStopsOnAnUnmetCondition() {
        seedChildBenefit();
        var session = sessions.create(true, "test-v1");
        var id = session.sessionId();
        var token = session.sessionToken();
        var first = chat.send(id, token, "아이가 30개월인데 아이키움지원금 받을 수 있어요?").reply();
        assertThat(first.getContent()).contains("30개월", "소득").doesNotContain("개월 수로");
        chat.send(id, token, "다시 확인하기");
        var mismatch = chat.send(id, token, "10개월이에요").reply();
        assertThat(mismatch.getContent()).contains("불일치").doesNotContain("소득");
    }

    @Test void distinguishesSkippedAnswersFromNegativeAndAllowsRevision() {
        seedChildBenefit();
        var session = sessions.create(true, "test-v1");
        var id = session.sessionId();
        var token = session.sessionToken();
        var first = chat.send(id, token, "[아이키움지원금] 내 조건 확인해줘").reply();
        var next = chat.send(id, token, "건너뛰기", first.getId()).reply();
        var done = chat.send(id, token, "아니요", next.getId()).reply();
        assertThat(done.getContent()).contains("아동 — 미확인", "150%이하 — 불일치");
        assertThat(chat.send(id, token, "아이키움지원금").reply().getContent()).contains("미확인");
        assertThat(chat.send(id, token, "다시 확인하기").reply().getContent()).contains("개월 수로");
    }

    @Test void correctsOneAnswerAndPreservesOtherAnswersAcrossInterruptions() {
        seedChildBenefit();
        var session = sessions.create(true, "test-v1");
        var id = session.sessionId();
        var token = session.sessionToken();
        chat.send(id, token, "[아이키움지원금] 내 조건 확인해줘");
        var income = chat.send(id, token, "30개월").reply();
        assertThat(income.guided().choices()).contains("아동 월령 수정");
        var result = chat.send(id, token, "160%").reply();
        assertThat(result.guided().choices()).contains("소득 답변 수정");
        var edit = chat.send(id, token, "소득 답변 수정", result.getId()).reply();
        assertThat(edit.getContent()).contains("150%이하");
        assertThat(chat.send(id, token, "신청 기간은요?", edit.getId()).reply().getContent()).contains("150%이하");
        assertThat(chat.send(id, token, "300만원").reply().getContent()).contains("150%이하");
        var updated = chat.send(id, token, "120%").reply();
        assertThat(updated.getContent()).contains("아동 — 일치", "150%이하 — 일치").doesNotContain("불일치");
        assertThatThrownBy(() -> chat.send(id, token, "소득 답변 수정", result.getId()))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test void resumesEditingFromTheRecentNoticeList() {
        seedChildBenefit();
        var session = sessions.create(true, "test-v1");
        var id = session.sessionId();
        var token = session.sessionToken();
        String open = "[아이키움지원금] 내 조건 확인해줘";
        chat.send(id, token, open);
        chat.send(id, token, "30개월");
        var done = ChatController.Entry.from(chat.send(id, token, "120%").reply());
        assertThat(done.candidateTitle()).isEqualTo("아이키움지원금");
        assertThat(done.questionPending()).isFalse();
        chat.send(id, token, "소득 답변 수정", done.id());
        chat.send(id, token, "그만");
        var resumed = ChatController.Entry.from(chat.send(id, token, open).reply());
        assertThat(resumed.questionPending()).isTrue();
        assertThat(resumed.content()).contains("150%이하").doesNotContain("개월 수로");
        assertThat(chat.send(id, token, "160%").reply().getContent()).contains("아동 — 일치", "150%이하 — 불일치");
    }

    @Test void pagesThroughCitySearchWithoutRepeatingTheKeyword() {
        for (int n = 1; n <= 4; n++) {
            jdbc.update("insert into ansan_notice_index values('B0214',?,current_date,?,?,current_timestamp)",
                    String.valueOf(n), "테스트공고" + n, "테스트공고" + n);
        }
        var session = sessions.create(true, "test-v1");
        var id = session.sessionId();
        var token = session.sessionToken();
        assertThat(chat.send(id, token, "테스트 공고 찾아줘").reply().getContent())
                .contains("4건 중 1~3번째", "테스트공고4").doesNotContain("테스트공고1");
        assertThat(chat.send(id, token, "더 보여줘").reply().getContent())
                .contains("4건 중 4~4번째", "테스트공고1").doesNotContain("테스트공고4");
        assertThat(chat.send(id, token, "다음").reply().getContent()).contains("마지막 결과");
    }

    @Test void resumesPendingQuestionBeforeOnboardingAndKeepsTheNoticeAcrossAcknowledgements() {
        var session = sessions.create(true, "test-v1");
        var id = session.sessionId();
        String token = session.sessionToken();
        assertThat(chat.send(id, token, "준비 서류는요?").reply().getContent()).contains("어떤 공고");
        var reply = chat.send(id, token, "노인일자리").reply();
        assertThat(reply.getContent()).contains("참여신청서");
        assertThat(chat.send(id, token, "고마워요").reply().getNoticeVersionId()).isEqualTo(reply.getNoticeVersionId());
        assertThat(chat.send(id, token, "언제까지야?").reply().getContent()).contains("2026-12-11");
        assertThat(chat.send(id, token, "청년 공고 찾아줘").reply().getContent()).startsWith("안산시청 제목 검색 · 청년\n");
        assertThat(chat.send(id, token, "마감은요?").reply().getContent()).contains("어떤 공고");
    }

    @Test void answersFollowUpsFromTheReviewedNoticeAndSwitchesOnExplicitTitle() {
        var session = sessions.create(true, "test-v1");
        var id = session.sessionId();
        String token = session.sessionToken();
        regions.update(id, token, 1, RegionProfile.Region.ANSAN);
        profiles.review(id, token, new ChatAgeProfile.Review(2, null, null, null, 2001));
        var reply = chat.send(id, token, "노인일자리 준비 서류는요?").reply();
        assertThat(reply.getNoticeVersionId()).isNotNull();
        var documents = reply.getContent();
        assertThat(documents).contains("주민등록등본", "참여신청서", "안산시 노인복지과", "해당자");
        assertThat(chat.send(id, token, "그럼 마감은요?").reply().getContent()).contains("2026-12-11");
        assertThat(chat.send(id, token, "면접복장 어떻게 신청해요?").reply().getContent())
                .contains("구직인증번호", "안산시 일자리센터").doesNotContain("노인일자리");
        assertThat(chat.send(id, token, "월세랑 면접 신청 기간은?").reply().getContent()).contains("어떤 공고");
    }

    @Test void confirmedBirthYearAppliesBeforeRegistrationAndPreservesNegativeAnswers() {
        var session = sessions.create(true, "test-v1");
        var id = session.sessionId();
        int year = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Seoul")).getYear();
        var older = new ChatAgeProfile.View(2, null, "CONFIRMED", null, null, year - 70);
        assertThat(interviews.read(id, older).status()).isEqualTo("조건 불일치");
        assertThat(interviews.read(id, older).steps()).isEmpty();
        var younger = new ChatAgeProfile.View(3, null, "CONFIRMED", null, null, year - 25);
        assertThat(interviews.read(id, younger).steps()).singleElement()
                .extracting(InterviewGuidance.Step::field).isEqualTo(InterviewGuidance.Field.REGISTERED);
        interviews.answer(id, session.sessionToken(), InterviewGuidance.Field.REGISTERED, InterviewGuidance.Answer.NO, 0);
        assertThat(interviews.read(id, younger).status()).isEqualTo("조건 불일치");
    }

    @Test void personalTakeHomePayDoesNotConfirmTheHouseholdIncomeCriterion() {
        var session = sessions.create(true, "test-v1");
        chat.send(session.sessionId(), session.sessionToken(), "안산에 살고 세후 월급은 200만원이에요.");
        var age = profiles.get(session.sessionId(), session.sessionToken());
        var result = RentNoticeReview.evaluate(age, new RentNoticeReview.Answers(2001, false,
                RentNoticeReview.Answer.YES, RentNoticeReview.Answer.NO));
        assertThat(result.status()).isEqualTo("추가 확인 필요");
        assertThat(result.reasons()).anyMatch(reason -> reason.contains("가구 소득"));
    }

    @Test void interviewAnswersCanBeCorrectedAndStaleRequestsAreRejected() {
        var session = sessions.create(true, "test-v1");
        var id = session.sessionId();
        var token = session.sessionToken();
        var field = InterviewGuidance.Field.REGISTERED;
        interviews.answer(id, token, field, InterviewGuidance.Answer.NO, 0);
        var first = history.history(id, token).getBody().get(0);
        assertThat(first.status()).isEqualTo("조건 불일치");
        assertThat(first.stale()).isFalse();
        var age = profiles.get(id, token);
        assertThat(interviews.read(id, age).status()).isEqualTo("조건 불일치");
        assertThat(interviews.read(id, age).steps()).hasSize(1);
        assertThatThrownBy(() -> interviews.answer(id, token, field, InterviewGuidance.Answer.YES, 0))
                .isInstanceOf(ResponseStatusException.class);
        interviews.answer(id, token, field, InterviewGuidance.Answer.YES, 1);
        var previous = history.history(id, token).getBody().get(0);
        assertThat(previous.stale()).isTrue();
        assertThat(previous.reasons()).isEqualTo(first.reasons());
        interviews.answer(id, token, InterviewGuidance.Field.AGE, InterviewGuidance.Answer.YES, 2);
        interviews.answer(id, token, InterviewGuidance.Field.INTERVIEW, InterviewGuidance.Answer.YES, 3);
        interviews.answer(id, token, InterviewGuidance.Field.REMAINING, InterviewGuidance.Answer.UNKNOWN, 4);
        assertThat(interviews.read(id, age).status()).isEqualTo("추가 확인 필요");
        interviews.answer(id, token, InterviewGuidance.Field.REMAINING, InterviewGuidance.Answer.YES, 5);
        assertThat(history.history(id, token).getBody()).hasSize(3).first().satisfies(latest -> {
            assertThat(latest.revision()).isEqualTo(6);
            assertThat(latest.stale()).isFalse();
        });
        var review = interviews.read(id, age);
        assertThat(review.status()).isEqualTo("조건 충족 가능");
        assertThat(review.reasons().stream().map(review.evidenceOrdinals()::get).toList())
                .containsExactly(1, 1, 2, 1, 3);
    }

    @Test void failedSourcesAreDistinguishedFromNoDataAndCachedResultsStayUsable() {
        var created = sessions.create(true, "test-v1");
        jdbc.update("""
                insert into ingestion_run(id,source_id,started_at,finished_at,status)
                select random_uuid(),id,current_timestamp,current_timestamp,'FAILED' from data_source where enabled
                """);
        assertThat(matches.get(created.sessionId(), created.sessionToken()).getBody().state()).isEqualTo("RESULTS");
        jdbc.update("update program set current_version_id=null");
        assertThatThrownBy(() -> matches.get(created.sessionId(), created.sessionToken())).isInstanceOf(DataUnavailableException.class);
        jdbc.update("update ingestion_run set status='SUCCEEDED'");
        assertThat(matches.get(created.sessionId(), created.sessionToken()).getBody().state()).isEqualTo("NO_DATA");
    }

    @Test void confirmsRegionFiltersReviewedProgramsAndRestoresPreparation() {
        var created = sessions.create(true, "test-v1");
        var id = created.sessionId();
        String token = created.sessionToken();
        chat.send(id, token, "경기도 안산시에 사는 25살입니다.");
        var profile = profiles.summary(id, token);
        assertThat(profile.region().state()).isEqualTo("PROPOSED");
        assertThat(matches.get(id, token).getBody().candidates()).hasSize(5);
        regions.update(id, token, profile.age().profileVersion(), RegionProfile.Region.OTHER);
        assertThat(matches.get(id, token).getBody().candidates()).allMatch(item -> !item.notice().ansanOnly());
        assertThatThrownBy(() -> regions.update(id, token, profile.age().profileVersion(), RegionProfile.Region.ANSAN))
                .isInstanceOf(ResponseStatusException.class);
        regions.update(id, token, profiles.get(id, token).profileVersion(), RegionProfile.Region.ANSAN);
        interests.update(id, token, profiles.get(id, token).profileVersion(), List.of(InterestProfile.Field.EMPLOYMENT));
        var candidate = matches.get(id, token).getBody().candidates().stream()
                .filter(item -> item.notice().title().contains("면접복장")).findFirst().orElseThrow();
        assertThat(candidate.notice().title()).contains("면접복장");
        assertThat(candidate.notice().status()).isEqualTo("접수 상태 확인 필요");
        var saved = preparation.set(id, token, "ansan-interview-2026-v1", SampleChecklist.Item.JOB_ID, true, 1);
        assertThat(preparation.get(id, token, "ansan-interview-2026-v1")).isEqualTo(saved);
        jdbc.update("update data_source set enabled=false");
        assertThat(matches.get(id, token).getBody().state()).isEqualTo("NO_DATA");
    }
}
