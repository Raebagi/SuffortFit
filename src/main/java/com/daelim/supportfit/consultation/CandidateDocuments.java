package com.daelim.supportfit.consultation;

import com.daelim.supportfit.program.AnsanNoticeIndex.Board;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Service
class CandidateDocuments {
    record Checklist(Board board, String number, String title, Instant revision, List<String> items, List<Integer> done) {}
    private final ConsultationSessionService sessions;
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    CandidateDocuments(ConsultationSessionService sessions, JdbcTemplate jdbc, ObjectMapper json) {
        this.sessions = sessions;
        this.jdbc = jdbc;
        this.json = json;
    }

    @Transactional(readOnly = true)
    public List<Checklist> list(UUID session, String token) {
        sessions.requireOwnedSession(session, token);
        return jdbc.query("""
                select source_board, source_number, source_title, checked_at, document_items,
                       array_agg(position_no order by position_no)
                from candidate_document_check c
                join ansan_body b on c.board=b.source_board and c.notice_number=b.source_number and c.revision=b.checked_at
                join ansan_notice_index n on n.board=c.board and n.notice_number=c.notice_number and n.title=b.source_title
                where c.session_id=? and b.candidate=true
                group by source_board, source_number, source_title, checked_at, document_items
                order by checked_at desc, source_number desc
                """, (row, i) -> new Checklist(Board.valueOf(row.getString(1)), row.getString(2), row.getString(3),
                row.getTimestamp(4).toInstant(), List.of(json.readValue(row.getString(5), String[].class)),
                java.util.Arrays.stream((Object[]) row.getArray(6).getArray()).map(Integer.class::cast).toList()), session);
    }

    @Transactional(readOnly = true)
    public Checklist current(UUID session, String token, Board board, String number) {
        sessions.requireOwnedSession(session, token);
        return jdbc.query("""
                select source_title, checked_at, document_items,
                    array(select c.position_no from candidate_document_check c
                          where c.session_id=? and c.board=b.source_board and c.notice_number=b.source_number
                          and c.revision=b.checked_at order by c.position_no)
                from ansan_body b join ansan_notice_index n
                on b.source_board=n.board and b.source_number=n.notice_number and b.source_title=n.title
                where b.candidate=true and b.source_board=? and b.source_number=?
                """, (row, i) -> new Checklist(board, number, row.getString(1), row.getTimestamp(2).toInstant(),
                List.of(json.readValue(row.getString(3), String[].class)),
                java.util.Arrays.stream((Object[]) row.getArray(4).getArray()).map(Integer.class::cast).toList()),
                session, board.name(), number).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "공고를 다시 확인해주세요."));
    }

    @Transactional
    public void mark(UUID session, String token, Board board, String number, Instant revision, int position, boolean done) {
        sessions.requireOwnedSession(session, token);
        var items = jdbc.query("""
                select document_items from ansan_body b join ansan_notice_index n
                on n.board=b.source_board and n.notice_number=b.source_number and n.title=b.source_title
                where source_board=? and source_number=? and checked_at=? and candidate=true for update
                """, r -> r.next() ? json.readValue(r.getString(1), String[].class) : null,
                board.name(), number, java.sql.Timestamp.from(revision));
        if (items == null || position < 0 || position >= items.length) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "공고의 최신 준비 서류를 확인해주세요.");
        }
        String sql = done ? """
                merge into candidate_document_check(session_id,board,notice_number,revision,position_no)
                key(session_id,board,notice_number,revision,position_no) values(?,?,?,?,?)
                """ : """
                delete from candidate_document_check
                where session_id=? and board=? and notice_number=? and revision=? and position_no=?
                """;
        jdbc.update(sql, session, board.name(), number, java.sql.Timestamp.from(revision), position);
    }
}
