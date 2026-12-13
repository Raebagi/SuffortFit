package com.daelim.supportfit.program;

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
    public record Result(String board, String title, LocalDate date, String url) {}
    public record Page(long total, int page, int size, List<Result> results) {}
    public record Coverage(Board board, String label, long count, LocalDate oldest, LocalDate latest, Instant collectedAt) {}

    private final JdbcTemplate jdbc;

    AnsanNoticeIndex(JdbcTemplate jdbc) { this.jdbc = jdbc; }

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

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Page search(String query, Board board, int page, int size) {
        var params = new ArrayList<Object>();
        var where = new StringBuilder(" from ansan_notice_index where 1=1");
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
        var rows = jdbc.query("select board,notice_number,title,published_on" + where
                + " order by published_on desc,notice_number desc,board limit ? offset ?", (row, index) -> {
            var source = Board.valueOf(row.getString(1));
            String url = "https://www.ansan.go.kr/www/common/bbs/selectBbsDetail.do?bbs_code="
                    + source.name() + "&bbs_seq=" + row.getString(2);
            return new Result(source.label, row.getString(3), row.getObject(4, LocalDate.class), url);
        }, params.toArray());
        return new Page(total, page, size, rows);
    }
}
