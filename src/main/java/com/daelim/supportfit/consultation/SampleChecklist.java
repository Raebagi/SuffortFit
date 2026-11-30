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
        AGE("공고 기준일의 만 나이 확인"), RENT("월세 계약 내용 확인"), REVIEW("준비한 내용 다시 검토");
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
        sessions.requireOwnedSession(id, token);
        return view(id);
    }

    private View view(UUID id) {
        int version = jdbc.queryForObject("select coalesce(max(version),1) from sample_checklist where session_id=?",
                Integer.class, id);
        var done = jdbc.queryForList("select item_key from sample_checklist_done where session_id=?", String.class, id);
        return new View(version, Arrays.stream(Item.values())
                .map(item -> new Step(item, item.label, done.contains(item.name()))).toList());
    }

    @Transactional
    public View set(UUID id, String token, Item item, boolean done, int expectedVersion) {
        var session = sessions.requireOwnedSession(id, token);
        entities.lock(session, LockModeType.PESSIMISTIC_WRITE);
        var current = view(id);
        if (current.version() != expectedVersion) throw new ResponseStatusException(HttpStatus.CONFLICT);
        boolean wasDone = current.steps().stream().anyMatch(step -> step.key() == item && step.done());
        if (wasDone == done) return current;
        jdbc.update("merge into sample_checklist(session_id,version) key(session_id) values(?,?)", id, expectedVersion + 1);
        if (done) {
            jdbc.update("insert into sample_checklist_done(session_id,item_key) values(?,?)", id, item.name());
        } else {
            jdbc.update("delete from sample_checklist_done where session_id=? and item_key=?", id, item.name());
        }
        return view(id);
    }
}
