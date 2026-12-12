package com.daelim.supportfit.consultation;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import java.time.LocalDate;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class ChatAgeProfile {
    private static final Pattern AGE = Pattern.compile("(?<![0-9])([0-9]{1,3})\\s*(?:살|세)");
    private static final Pattern SELF_BIRTH_YEAR = Pattern.compile(
            "^(?:(?:저는|나는|제가)\\s+)?(?:[^\\s,.!?]{1,12}에\\s+사는\\s+)?([0-9]{4})\\s*년생(?:이에요|입니다|이야|예요)?[.!?\\s]*$");
    private final JdbcTemplate jdbc;
    private final ConsultationSessionService sessions;
    private final EntityManager entities;

    private final InterestProfile interests;
    private final RegionProfile regions;

    ChatAgeProfile(JdbcTemplate jdbc, ConsultationSessionService sessions, EntityManager entities, InterestProfile interests, RegionProfile regions) {
        this.regions = regions;
        this.interests = interests;
        this.jdbc = jdbc;
        this.sessions = sessions;
        this.entities = entities;
    }

    void propose(ConsultationSession session, ConsultationMessage input) {
        regions.propose(session, input);
        var birth = SELF_BIRTH_YEAR.matcher(input.getContent().strip());
        if (birth.find()) {
            int year = Integer.parseInt(birth.group(1));
            int currentYear = LocalDate.now(java.time.ZoneId.of("Asia/Seoul")).getYear();
            if (year >= currentYear - 120 && year <= currentYear && insertAgeProposal(session, input, null)) {
                jdbc.update("""
                        insert into profile_fact(id,session_id,field_key,value_json,state,source_message_id)
                        values(?,?,'birthYear',? format json,'PROPOSED',?)
                        """, UUID.randomUUID(), session.getId(), Integer.toString(year), input.getId());
            }
            return;
        }
        var matches = AGE.matcher(input.getContent());
        if (!matches.find()) return;
        int years = Integer.parseInt(matches.group(1));
        if (years > 120 || matches.find()) return;
        insertAgeProposal(session, input, years);
    }

    private boolean insertAgeProposal(ConsultationSession session, ConsultationMessage input, Integer years) {
        int inserted = jdbc.update("""
                insert into profile_fact(id,session_id,field_key,value_json,state,source_message_id)
                select ?,?,'ageYears',? format json,'PROPOSED',?
                where not exists(select 1 from profile_fact where session_id=? and field_key='ageYears')
                """, UUID.randomUUID(), session.getId(), years == null ? null : years.toString(), input.getId(), session.getId());
        if (inserted == 1) session.advanceProfileVersion();
        return inserted == 1;
    }

    @Transactional(readOnly = true)
    public View get(UUID id, String token) {
        var session = sessions.requireOwnedSession(id, token);
        return view(session);
    }

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Summary summary(UUID id, String token) {
        var session = sessions.requireOwnedSession(id, token);
        var housing = jdbc.query("""
                select state, trim(both '"' from cast(value_json as varchar))
                from profile_fact where session_id=? and field_key='housingType'
                """, rs -> rs.next() ? new Housing(rs.getString(1), rs.getString(2)) : null, id);
        return new Summary(view(session), housing, interests.read(id), regions.read(id), session.getExpiresAt());
    }

    record Housing(String state, String value) {}
    record Summary(View age, Housing housing, java.util.List<InterestProfile.Field> interests, RegionProfile.View region,
                   java.time.Instant expiresAt) {
        public SampleRecommendation getSampleRecommendation() { return SampleRecommendation.evaluate(this); }

        public java.util.List<SampleRecommendation> getMatchingSamples() {
            return java.util.stream.Stream.of(getSampleRecommendation(), SampleRecommendation.employment(this))
                    .filter(sample -> interests.isEmpty() || interests.contains(sample.category()))
                    .toList();
        }
    }

    private View view(ConsultationSession session) {
        return jdbc.query("""
                select cast(y.value_json as varchar), y.state, b.state,
                       trim(both '"' from cast(d.value_json as varchar))
                 , trim(both '"' from cast(birth.value_json as varchar))
                from profile_fact y
                left join profile_fact birth on birth.session_id=y.session_id and birth.field_key='birthYear'
                left join profile_fact b on b.session_id=y.session_id and b.field_key='ageBasis'
                left join profile_fact d on d.session_id=y.session_id and d.field_key='ageAsOf'
                where y.session_id=? and y.field_key='ageYears'
                """, rs -> {
                    if (!rs.next()) return new View(session.getProfileVersion(), null, null, null, null);
                    String value = rs.getString(1);
                    String basisState = rs.getString(3);
                    Basis basis = basisState == null ? null :
                            ("CONFIRMED".equals(basisState) ? Basis.INTERNATIONAL : Basis.UNKNOWN);
                    String date = rs.getString(4);
                    return new View(session.getProfileVersion(), value == null ? null : Integer.valueOf(value),
                            rs.getString(2), basis, date == null ? null : LocalDate.parse(date), rs.getObject(5, Integer.class));
                }, session.getId());
    }

    @Transactional
    public View review(UUID id, String token, Review change) {
        var session = sessions.requireOwnedSession(id, token);
        entities.refresh(session, LockModeType.PESSIMISTIC_WRITE);
        if (session.getProfileVersion() != change.expectedProfileVersion()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "VERSION_CONFLICT");
        }
        if ((change.ageBasis() == Basis.INTERNATIONAL) != (change.ageAsOf() != null)
                || (change.years() == null && change.ageBasis() != null)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "나이 기준과 날짜를 확인해주세요.");
        }
        Integer birthYear = change.birthYear();
        int currentYear = LocalDate.now(java.time.ZoneId.of("Asia/Seoul")).getYear();
        if (birthYear != null && (change.years() != null || change.ageBasis() != null
                || birthYear > currentYear || birthYear < currentYear - 120)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "출생연도를 확인해주세요.");
        }
        String state = change.years() == null && birthYear == null ? "SKIPPED" : "CONFIRMED";
        int changed = jdbc.update("""
                update profile_fact set value_json=? format json,state=?,
                    confirmed_at=case when ?='CONFIRMED' then current_timestamp else null end,updated_at=current_timestamp
                where session_id=? and field_key='ageYears'
                """, change.years() == null ? null : change.years().toString(), state, state, id);
        if (changed == 0) {
            jdbc.update("""
                    insert into profile_fact(id,session_id,field_key,value_json,state,confirmed_at)
                    values(?,?,'ageYears',? format json,?,case when ?='CONFIRMED' then current_timestamp else null end)
                    """, UUID.randomUUID(), id, change.years() == null ? null : change.years().toString(), state, state);
        }
        jdbc.update("delete from profile_fact where session_id=? and field_key in ('ageBasis','ageAsOf','birthYear')", id);
        if (birthYear != null) saveDetail(id, "birthYear", birthYear.toString());
        if (change.ageBasis() == Basis.INTERNATIONAL) {
            saveDetail(id, "ageBasis", "INTERNATIONAL");
            saveDetail(id, "ageAsOf", change.ageAsOf().toString());
        } else if (change.ageBasis() == Basis.UNKNOWN) {
            saveDetail(id, "ageBasis", null);
        }
        session.advanceProfileVersion();
        return view(session);
    }

    private void saveDetail(UUID id, String field, String value) {
        jdbc.update("""
                insert into profile_fact(id,session_id,field_key,value_json,state,confirmed_at)
                values(?,?,?,? format json,?,case when ?='CONFIRMED' then current_timestamp else null end)
                """, UUID.randomUUID(), id, field, value == null ? null : "\"" + value + "\"",
                value == null ? "UNKNOWN" : "CONFIRMED", value == null ? "UNKNOWN" : "CONFIRMED");
    }

    enum Basis { INTERNATIONAL, UNKNOWN }
    record Review(int expectedProfileVersion, @Min(0) @Max(120) Integer years, Basis ageBasis, LocalDate ageAsOf, Integer birthYear) {
        Review(int version, Integer years, Basis basis, LocalDate asOf) {
            this(version, years, basis, asOf, null);
        }
    }
    record View(int profileVersion, Integer years, String state, Basis ageBasis, LocalDate ageAsOf, Integer birthYear) {
        View(int version, Integer years, String state, Basis basis, LocalDate asOf) {
            this(version, years, state, basis, asOf, null);
        }

        Boolean matchesBirthYearRange(LocalDate date, int min, int max) {
            if (birthYear == null || !"CONFIRMED".equals(state)) return null;
            int oldest = date.getYear() - birthYear;
            int youngest = date.getDayOfYear() == date.lengthOfYear() ? oldest : Math.max(0, oldest - 1);
            if (oldest < min || youngest > max) return false;
            if (youngest >= min && oldest <= max) return true;
            return null;
        }
    }
}
