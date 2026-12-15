package com.daelim.supportfit.program;

import tools.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.jsoup.parser.Parser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class AnsanNoticeIndex {
    public enum Board {
        WWW13("고시·공고"), B0214("새소식"), B0517("채용정보"), B0231("타기관소식");

        private final String label;
        Board(String label) { this.label = label; }
    }

    record Entry(String number, LocalDate date, String title) {}
    record Snapshot(Board board, Instant collectedAt, int total, List<Entry> entries) {}
    public record Result(String board, String title, LocalDate date, String url, Instant checkedAt, boolean candidate, String evidence,
                         List<AnsanEligibility.Condition> conditions, List<String> documents) {}
    public record Page(long total, int page, int size, List<Result> results) {}
    public record Coverage(Board board, String label, long count, LocalDate oldest, LocalDate latest, Instant collectedAt) {}

    private final JdbcTemplate jdbc;

    private final ObjectMapper json;

    AnsanNoticeIndex(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Transactional
    public void replace(Snapshot snapshot) {
        if (snapshot.entries().isEmpty() || snapshot.entries().size() != snapshot.total()) {
            throw new IllegalArgumentException("Incomplete notice snapshot");
        }
        String board = snapshot.board().name();
        jdbc.update("delete from ansan_notice_index where board=?", board);
        jdbc.batchUpdate("""
                insert into ansan_notice_index(board,notice_number,published_on,title,search_title,collected_at)
                values(?,?,?,?,?,?)
                """, snapshot.entries(), 500, (statement, item) -> {
            String title = Parser.unescapeEntities(item.title(), false).strip();
            if (!item.number().matches("[0-9]{1,12}") || title.isBlank()) {
                throw new IllegalArgumentException("Invalid notice entry");
            }
            statement.setString(1, board);
            statement.setString(2, item.number());
            statement.setObject(3, item.date());
            statement.setString(4, title);
            statement.setString(5, normalize(title));
            statement.setTimestamp(6, java.sql.Timestamp.from(snapshot.collectedAt()));
        });
    }

    private static String normalize(String title) {
        return title.toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
    }

    public List<Coverage> coverage() {
        return jdbc.query("""
                select board,count(*),min(published_on),max(published_on),max(collected_at)
                from ansan_notice_index group by board order by board
                """, (row, index) -> {
            Board board = Board.valueOf(row.getString(1));
            return new Coverage(board, board.label, row.getLong(2), row.getObject(3, LocalDate.class),
                    row.getObject(4, LocalDate.class), row.getTimestamp(5).toInstant());
        });
    }

    public void saveBody(AnsanBody source) {
        var analysis = source.analyze();
        jdbc.update("""
                merge into ansan_body(source_board,source_number,source_title,checked_at,candidate,evidence,conditions_json,document_items)
                key(source_board,source_number) values(?,?,?,?,?,?,?,?)
                """, source.board().name(), source.number(), analysis.title(),
                java.sql.Timestamp.from(source.checkedAt()), analysis.candidate(), analysis.evidence(),
                json.writeValueAsString(analysis.conditions()), json.writeValueAsString(analysis.documents()));
    }

    @Transactional(readOnly = true)
    public java.util.Optional<Result> candidateByTitle(String title) {
        return jdbc.query("""
                select board,notice_number,title,published_on,checked_at,candidate,evidence,conditions_json,document_items
                from ansan_notice_index join ansan_body
                on board=source_board and notice_number=source_number and title=source_title
                where candidate=true and title=?
                order by published_on desc,notice_number desc,board desc fetch first 1 row only
                """, this::result, title).stream().findFirst();
    }

    public Page search(String query, Board board, int page, int size) {
        return search(query, board, page, size, false);
    }

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Page search(String query, Board board, int page, int size, boolean candidatesOnly) {
        return search(query, board, page, size, candidatesOnly, null);
    }

    public enum Topic {
        HOUSING("주거|임대|전세|월세|주택|아파트"),
        EMPLOYMENT("채용|구직|취업|일자리|고용|근로|인턴|면접"),
        LIVING("생활|복지|의료|돌봄|생계|교통|양육|보육|급여"),
        STARTUP("창업|사업자|소상공인|기업"),
        EDUCATION("교육|장학|학비|학자금|훈련|강좌|수강");
        final String pattern;
        Topic(String pattern) { this.pattern = pattern; }
    }

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Page search(String query, Board board, int page, int size, boolean candidatesOnly, Topic topic) {
        var params = new ArrayList<Object>();
        var where = new StringBuilder("""
                 from ansan_notice_index left join ansan_body
                 on board=source_board and notice_number=source_number and title=source_title
                 where 1=1
                """);
        if (topic != null) {
            where.append(" and regexp_like(search_title, ?)");
            params.add(topic.pattern);
        }
        if (candidatesOnly) {
            where.append(" and candidate=true");
            // Keep the latest listing for an identical title across city boards.
            if (board == null) where.append("""
                     and not exists (
                       select 1 from ansan_body b join ansan_notice_index n
                       on n.board=b.source_board and n.notice_number=b.source_number and n.title=b.source_title
                       where b.candidate=true and b.source_title=ansan_body.source_title
                         and (n.published_on,n.notice_number,n.board) >
                             (ansan_notice_index.published_on,ansan_notice_index.notice_number,ansan_notice_index.board))
                    """);
        }
        if (board != null) {
            where.append(" and board=?");
            params.add(board.name());
        }
        for (String word : query.strip().split("\\s+")) {
            if (word.isBlank()) continue;
            where.append(" and locate(?,search_title)>0");
            params.add(normalize(word));
        }
        long total = jdbc.queryForObject("select count(*)" + where, Long.class, params.toArray());
        params.add(size);
        params.add((long) (page - 1) * size);
        var rows = jdbc.query("select board,notice_number,title,published_on,checked_at,candidate,evidence,conditions_json,document_items " + where
                + " order by published_on desc,notice_number desc,board limit ? offset ?", this::result, params.toArray());
        return new Page(total, page, size, rows);
    }

    private Result result(java.sql.ResultSet row, int index) throws java.sql.SQLException {
        var source = Board.valueOf(row.getString(1));
        String url = "https://www.ansan.go.kr/www/common/bbs/selectBbsDetail.do?bbs_code="
                + source.name() + "&bbs_seq=" + row.getString(2);
        return new Result(source.label, row.getString(3), row.getObject(4, LocalDate.class), url,
                row.getTimestamp(5) == null ? null : row.getTimestamp(5).toInstant(), row.getBoolean(6), row.getString(7),
                row.getString(8) == null ? List.of() : List.of(json.readValue(row.getString(8), AnsanEligibility.Condition[].class)),
                row.getString(9) == null ? List.of() : List.of(json.readValue(row.getString(9), String[].class)));
    }
}
