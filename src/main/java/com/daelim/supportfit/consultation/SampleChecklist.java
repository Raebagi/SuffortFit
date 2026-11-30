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
    enum Item {
        AGE("공고 기준일의 만 나이 확인"), RENT("월세 계약 내용 확인"), GOAL("워크숍에서 연습할 취업 목표 정리"), REVIEW("준비한 내용 다시 검토");
        final String label;
        Item(String label) { this.label = label; }
    }

    record Step(Item key, String label, boolean done) {}
    record View(int version, List<Step> steps) {}

    private final ConsultationSessionService sessions;
    private final EntityManager entities;
    private final JdbcTemplate jdbc;

    SampleChecklist(ConsultationSessionService sessions, EntityManager entities, JdbcTemplate jdbc) {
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
