package com.daelim.supportfit.consultation;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;
import com.daelim.supportfit.api.error.RateLimitExceeded;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
class ChatSendLimit {
    private record Window(Instant start, int sends) {}
    private final JdbcTemplate jdbc;
    private final int maximum;
    ChatSendLimit(JdbcTemplate jdbc, @Value("${supportfit.chat.max-sends-per-minute:20}") int maximum) {
        if (maximum < 1) throw new IllegalArgumentException("상담 전송 한도는 양수여야 합니다.");
        this.jdbc = jdbc;
        this.maximum = maximum;
    }

    // Called inside the send transaction while holding the owning session lock.
    void reserve(UUID session, Instant now) {
        var window = jdbc.query("select started_at,sends from chat_send_window where session_id=?",
                rs -> rs.next() ? new Window(rs.getObject(1,OffsetDateTime.class).toInstant(),rs.getInt(2)) : null, session);
        if (window == null || !now.isBefore(window.start().plusSeconds(60))) {
            jdbc.update("merge into chat_send_window(session_id,started_at,sends) key(session_id) values(?,?,1)",session,now);
            return;
        }
        if (window.sends() >= maximum) {
            long remaining = Duration.between(now,window.start().plusSeconds(60)).toMillis();
            throw new RateLimitExceeded(Math.max(1,(remaining + 999)/1000));
        }
        jdbc.update("update chat_send_window set sends=sends+1 where session_id=?",session);
    }
}
