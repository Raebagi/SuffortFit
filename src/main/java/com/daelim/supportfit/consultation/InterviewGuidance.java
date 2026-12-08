package com.daelim.supportfit.consultation;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.UUID;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class InterviewGuidance {
    enum Answer { YES, NO, UNKNOWN }
    enum Field {
        REGISTERED("안산시에 주민등록이 되어 있나요?", "안산시 주민등록"),
        AGE("공고의 18~39세 연령 범위에 해당하나요?", "18~39세 연령"),
        INTERVIEW("예정된 채용 면접이 있나요?", "채용 면접 예정"),
        REMAINING("올해 이 사업의 대여 횟수가 3회 미만인가요?", "연간 대여 횟수");
        final String question;
        final String label;
        Field(String question, String label) { this.question = question; this.label = label; }
    }
    record Step(Field field, String question, Answer answer) {}
    record Review(int revision, String status, List<String> reasons, List<Step> steps) {}
    private final JdbcTemplate jdbc;
    private final ConsultationSessionService sessions;
    private final EntityManager entities;
    private final RentAnswerRepository notices;
    private final ChatMessages messages;
    private final ChatAgeProfile profiles;
    private final ReviewSnapshots snapshots;

    InterviewGuidance(JdbcTemplate jdbc, ConsultationSessionService sessions, EntityManager entities,
                      RentAnswerRepository notices, ChatMessages messages, ChatAgeProfile profiles, ReviewSnapshots snapshots) {
        this.snapshots = snapshots;
        this.profiles = profiles;
        this.jdbc = jdbc;
        this.sessions = sessions;
        this.entities = entities;
        this.notices = notices;
        this.messages = messages;
    }

    Review read(UUID id, ChatAgeProfile.View age) {
        var answers = new EnumMap<Field, Answer>(Field.class);
        int revision = jdbc.query("select field_key,answer,revision from interview_answer where session_id=?", rs -> {
            int latest = 0;
            while (rs.next()) {
                answers.put(Field.valueOf(rs.getString(1)), Answer.valueOf(rs.getString(2)));
                latest = Math.max(latest, rs.getInt(3));
            }
            return latest;
        }, id);
        var steps = new ArrayList<Step>();
        var reasons = new ArrayList<String>();
        boolean mismatch = false;
        for (Field field : Field.values()) {
            Answer answer = answers.get(field);
            if (field == Field.AGE && answer == null && age.birthYear() != null) {
                Boolean eligible = age.matchesBirthYearRange(java.time.LocalDate.now(java.time.ZoneId.of("Asia/Seoul")), 18, 39);
                if (eligible != null) {
                    answers.put(field, eligible ? Answer.YES : Answer.NO);
                    reasons.add("출생연도 기준 만 18~39세 조건 " + (eligible ? "충족" : "불일치"));
                    mismatch = !eligible;
                    continue;
                }
            }
            if (field == Field.AGE && answer == null && !mismatch && "CONFIRMED".equals(age.state())
                    && age.ageBasis() == ChatAgeProfile.Basis.INTERNATIONAL && age.years() != null
                    && java.time.LocalDate.now(java.time.ZoneId.of("Asia/Seoul")).equals(age.ageAsOf())) {
                boolean eligible = age.years() >= 18 && age.years() <= 39;
                answers.put(field, eligible ? Answer.YES : Answer.NO);
                reasons.add(eligible ? "오늘 확인한 만 나이가 18~39세 범위입니다." : "오늘 확인한 만 나이가 18~39세 범위를 벗어납니다.");
                mismatch = !eligible;
                continue;
            }
            if (mismatch && answer == null) continue;
            steps.add(new Step(field, field.question, answer));
            if (answer == null) break;
            reasons.add(field.label + switch (answer) {
                case YES -> " 확인됨"; case NO -> " 조건 불일치"; case UNKNOWN -> " 추가 확인 필요";
            });
            mismatch |= answer == Answer.NO;
        }
        boolean complete = answers.size() == Field.values().length && !answers.containsValue(Answer.UNKNOWN);
        String status = mismatch ? "조건 불일치" : complete ? "조건 충족 가능" : "추가 확인 필요";
        if (complete && !mismatch) reasons.add("남은 예산과 접수 가능 일정은 안산시에서 확인하세요.");
        return new Review(revision, status, reasons, steps);
    }

    @Transactional
    public List<ChatController.Entry> answer(UUID id, String token, Field field, Answer value, int expectedRevision) {
        var session = sessions.requireOwnedSession(id, token);
        entities.refresh(session, LockModeType.PESSIMISTIC_WRITE);
        notices.requireAvailable(SampleChecklist.INTERVIEW_VERSION);
        var age = profiles.get(id, token);
        var current = read(id, age);
        if (current.revision() != expectedRevision) throw new ResponseStatusException(HttpStatus.CONFLICT);
        var step = current.steps().stream().filter(s -> s.field() == field).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT));
        if (step.answer() == value) return List.of();
        jdbc.update("""
                merge into interview_answer(session_id,field_key,answer,revision)
                key(session_id,field_key) values(?,?,?,?)
                """, id, field.name(), value.name(), expectedRevision + 1);
        var result = read(id, age);
        if (result.steps().stream().noneMatch(s -> s.answer() == null)) {
            snapshots.save(id, SampleChecklist.INTERVIEW_VERSION, result.revision(), age.profileVersion(),
                    result.status(), result.reasons());
        }
        String label = switch (value) { case YES -> "예"; case NO -> "아니요"; case UNKNOWN -> "모르겠어요"; };
        var now = java.time.Instant.now();
        var user = ConsultationMessage.userInput(session, "면접복장 · " + field.question + " " + label, now);
        user.markProcessed();
        String reply = result.steps().stream().filter(s -> s.answer() == null).map(Step::question).findFirst()
                .orElse(result.status() + " · " + String.join(" · ", result.reasons()));
        var assistant = ConsultationMessage.reply(session, "면접복장 · " + reply, now.plusMillis(1));
        messages.saveAll(List.of(user, assistant));
        return List.of(ChatController.Entry.from(user), ChatController.Entry.from(assistant));
    }
}
