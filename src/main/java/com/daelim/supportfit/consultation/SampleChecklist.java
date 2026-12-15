package com.daelim.supportfit.consultation;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class SampleChecklist {
    static final UUID INTERVIEW_VERSION = UUID.fromString("00000000-0000-4000-8000-000000000013");
    enum Item {
        AGE("공고 기준일의 만 나이 확인"), RENT("월세 계약 내용 확인"), GOAL("워크숍에서 연습할 취업 목표 정리"), REVIEW("준비한 내용 다시 검토"),
        PERIOD("원문에서 접수 기간과 마감일 확인"),
        HOUSEHOLD("첨부 공고문에서 청년가구·원가구 소득 및 재산 기준 확인"),
        DOCUMENTS("첨부 공고문에서 내 상황에 필요한 제출 서류 확인"),
        CHANNEL("신청 경로 확인 · 복지로 또는 관할 동 행정복지센터"),
        INTERVIEW("면접일과 회사 정보 준비"), JOB_ID("고용24 구직인증번호 확인"),
        BUDGET("시청 게시판에서 예산과 신청 가능 일정 확인");
        final String label;
        Item(String label) { this.label = label; }
    }

    record Step(Item key, String label, boolean done) {}
    record View(int version, List<Step> steps) {}

    private final ConsultationSessionService sessions;
    private final EntityManager entities;
    private final JdbcTemplate jdbc;
    private final RentAnswerRepository rentNotice;

    SampleChecklist(ConsultationSessionService sessions, EntityManager entities, JdbcTemplate jdbc, RentAnswerRepository rentNotice) {
        this.rentNotice = rentNotice;
        this.sessions = sessions;
        this.entities = entities;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public View get(UUID id, String token) {
        return get(id, token, "rent");
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public View get(UUID id, String token, String program) {
        sessions.requireOwnedSession(id, token);
        return view(id, program);
    }

    private View view(UUID id, String program) {
        var items = switch (program) {
            case "ansan-interview-2026-v1" -> {
                rentNotice.requireAvailable(INTERVIEW_VERSION);
                yield List.of(Item.INTERVIEW, Item.JOB_ID, Item.BUDGET);
            }
            case "ansan-rent-2026-v2" -> {
                rentNotice.requireAvailable();
                yield List.of(Item.PERIOD, Item.HOUSEHOLD, Item.DOCUMENTS, Item.CHANNEL);
            }
            case "rent" -> List.of(Item.AGE, Item.RENT, Item.REVIEW);
            case "career-workshop" -> List.of(Item.AGE, Item.GOAL, Item.REVIEW);
            default -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        };
        int version = jdbc.queryForObject("select coalesce(max(version),1) from sample_checklist where session_id=? and program_key=?",
                Integer.class, id, program);
        var done = jdbc.queryForList("select item_key from sample_checklist_done where session_id=? and program_key=?", String.class, id, program);
        return new View(version, items.stream()
                .map(item -> new Step(item, item.label, done.contains(item.name()))).toList());
    }

    @Transactional
    public View set(UUID id, String token, Item item, boolean done, int expectedVersion) {
        return set(id, token, "rent", item, done, expectedVersion);
    }

    @Transactional
    public View set(UUID id, String token, String program, Item item, boolean done, int expectedVersion) {
        var session = sessions.requireOwnedSession(id, token);
        entities.lock(session, LockModeType.PESSIMISTIC_WRITE);
        var current = view(id, program);
        if (current.steps().stream().noneMatch(step -> step.key() == item)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if (current.version() != expectedVersion) throw new ResponseStatusException(HttpStatus.CONFLICT);
        boolean wasDone = current.steps().stream().anyMatch(step -> step.key() == item && step.done());
        if (wasDone == done) return current;
        jdbc.update("merge into sample_checklist(session_id,program_key,version) key(session_id,program_key) values(?,?,?)", id, program, expectedVersion + 1);
        if (done) {
            jdbc.update("insert into sample_checklist_done(session_id,program_key,item_key) values(?,?,?)", id, program, item.name());
        } else {
            jdbc.update("delete from sample_checklist_done where session_id=? and program_key=? and item_key=?", id, program, item.name());
        }
        return view(id, program);
    }
}
