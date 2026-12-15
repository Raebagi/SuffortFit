package com.daelim.supportfit.program;

import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.UUID;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Service
class ReviewedPublication {
    enum Housing { MONTHLY_RENT, JEONSE, OWNED, OTHER }
    enum Category { HOUSING, EMPLOYMENT, EDUCATION, LIVING, STARTUP }
    record Review(@NotNull UUID source, @NotBlank @Size(max=64) String externalId, @Min(1) int revision,
                  @NotBlank @Size(max=120) String agency, @NotNull Category category, @NotNull Boolean ansanOnly,
                  @NotBlank @Size(max=2000) String eligibility, @NotBlank @Size(max=2000) String instructions,
                  LocalDate startDate, LocalDate endDate, @Size(max=30) List<@NotBlank @Size(max=200) String> documents,
                  @Size(max=2048) String applicationUrl, @Size(max=4) List<@NotNull Housing> allowedHousing,
                  @Size(max=30) List<@NotBlank @Size(max=200) String> steps, ReviewedAgeRange ageRange) {}
    private record SourceNotice(String title, String url) {}
    private record Published(UUID program, UUID version, int number, String hash) {}
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    ReviewedPublication(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Transactional
    public UUID publish(Review review) {
        String applicationUrl = validatedLink(review.applicationUrl());
        boolean fixed = review.startDate() != null;
        if (fixed != (review.endDate() != null) || (fixed && review.endDate().isBefore(review.startDate()))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "접수 시작일과 종료일을 확인하세요.");
        }
        var notice = jdbc.query("""
                select c.title,c.official_url from notice_discovery_candidate c
                join data_source s on s.id=c.source_id where c.source_id=? and c.external_id=?
                and c.revision=? and c.review_state='SELECTED' and s.enabled for update
                """, (r,n) -> new SourceNotice(r.getString(1),r.getString(2)),
                review.source(),review.externalId(),review.revision()).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT));
        var previous = jdbc.query("""
                select p.id,v.id,v.version_number,v.content_hash from program p
                join program_version v on v.id=p.current_version_id where p.source_id=? and p.external_id=?
                """, (r,n) -> new Published(r.getObject(1,UUID.class),r.getObject(2,UUID.class),r.getInt(3),r.getString(4)),
                review.source(),review.externalId()).stream().findFirst();
        String eligibility = "지원 조건 · " + review.eligibility().strip();
        String instructions = "신청 방법 · " + review.instructions().strip();
        String text = eligibility + "\n" + instructions;
        if (review.ageRange() != null) text += "\n만 나이 기준 · " + json.writeValueAsString(review.ageRange());
        if (applicationUrl != null) text += "\n공식 신청 링크 · " + applicationUrl;
        if (fixed) text += "\n접수 기간 · " + review.startDate() + " ~ " + review.endDate();
        List<String> documents = review.documents() == null ? List.of()
                : review.documents().stream().map(String::strip).distinct().toList();
        if (!documents.isEmpty()) text += "\n준비 서류 · " + String.join("\n", documents);
        var steps = review.steps() == null ? List.<String>of() : review.steps().stream().map(String::strip).toList();
        if (!steps.isEmpty()) text += "\n신청 단계 · " + String.join("\n", steps);
        var allowed = review.allowedHousing() == null ? List.<Housing>of()
                : review.allowedHousing().stream().distinct().sorted().toList();
        String canonical = json.writeValueAsString(List.of(notice.title(), notice.url(), review.agency().strip(),
                review.category(), review.ansanOnly(), allowed, text, documents, steps));
        String hash = jdbc.queryForObject("select rawtohex(hash('SHA-256',stringtoutf8(?)))", String.class, canonical);
        if (previous.isPresent() && previous.get().hash().equals(hash)) {
            jdbc.update("update program_version set last_verified_at=current_timestamp where id=?",previous.get().version());
            markPublished(review);
            return previous.get().version();
        }
        UUID program = previous.map(Published::program).orElseGet(UUID::randomUUID);
        UUID version = UUID.randomUUID();
        if (previous.isEmpty()) jdbc.update("insert into program(id,source_id,external_id) values(?,?,?)",
                program, review.source(), review.externalId());
        int number = previous.map(p -> p.number() + 1).orElse(1);
        jdbc.update("""
                insert into program_version(id,program_id,version_number,content_hash,title,agency,category,raw_text,
                    official_url,application_url,period_type,start_date,end_date,timezone,verification_status,requirements_complete,last_verified_at)
                values(?,?,?,?,?,?,?,?,?,?,?,?,?,'Asia/Seoul','REVIEWED',false,current_timestamp)
                """, version,program,number,hash,notice.title(),review.agency().strip(),review.category().name(),text,notice.url(),applicationUrl,
                fixed ? "FIXED" : "UNKNOWN",review.startDate(),review.endDate());
        UUID eligibilityEvidence = UUID.randomUUID();
        jdbc.update("insert into evidence_chunk(id,program_version_id,ordinal,text) values(?,?,1,?),(?,?,2,?)",
                eligibilityEvidence,version,eligibility,UUID.randomUUID(),version,instructions);
        saveRules(version, eligibilityEvidence, review.allowedHousing(), review.ageRange());
        for (int index = 0; index < documents.size(); index++) {
            UUID evidence = UUID.randomUUID();
            String name = documents.get(index);
            jdbc.update("insert into evidence_chunk(id,program_version_id,ordinal,text) values(?,?,?,?)",
                    evidence, version, index + 3, "준비 서류 · " + name);
            jdbc.update("insert into program_document(id,program_version_id,name,evidence_chunk_id) values(?,?,?,?)",
                    UUID.randomUUID(), version, name, evidence);
        }
        for (int index = 0; index < steps.size(); index++) {
            UUID evidence = UUID.randomUUID();
            String step = steps.get(index);
            jdbc.update("insert into evidence_chunk(id,program_version_id,ordinal,text) values(?,?,?,?)",
                    evidence, version, documents.size() + index + 3, "신청 단계 · " + step);
            jdbc.update("insert into program_step(id,program_version_id,ordinal,title,evidence_chunk_id) values(?,?,?,?,?)",
                    UUID.randomUUID(), version, index + 1, step, evidence);
        }
        if (review.ansanOnly()) jdbc.update("insert into program_region(program_version_id,region_code) values(?,'ANSAN')",version);
        jdbc.update("update program set current_version_id=? where id=?",version,program);
        markPublished(review);
        return version;
    }

    private void markPublished(Review review) {
        jdbc.update("update notice_discovery_candidate set review_state='PUBLISHED',revision=revision+1 where source_id=? and external_id=?",
                review.source(),review.externalId());
    }

    private void saveRules(UUID version, UUID evidence, List<Housing> allowed, ReviewedAgeRange age) {
        if (age == null && (allowed == null || allowed.isEmpty())) return;
        UUID root = UUID.randomUUID();
        jdbc.update("insert into eligibility_node(id,program_version_id,ordinal,node_type) values(?,?,1,'ALL')", root,version);
        if (age != null) {
            jdbc.update("""
                    insert into eligibility_node(id,program_version_id,parent_id,ordinal,node_type,field_key,operator,value_json,evidence_chunk_id)
                    values(?,?,?,1,'RULE','internationalAge','BETWEEN',? format json,?)
                    """, UUID.randomUUID(), version, root, json.writeValueAsString(age), evidence);
        }
        if (allowed == null || allowed.isEmpty()) return;
        UUID group = UUID.randomUUID();
        jdbc.update("insert into eligibility_node(id,program_version_id,parent_id,ordinal,node_type) values(?,?,?,2,'ANY')", group,version,root);
        int ordinal = 0;
        for (Housing housing : allowed.stream().distinct().toList()) {
            jdbc.update("""
                    insert into eligibility_node(id,program_version_id,parent_id,ordinal,node_type,field_key,operator,value_json,evidence_chunk_id)
                    values(?,?,?,?,'RULE','housingType','EQ',? format json,?)
                    """, UUID.randomUUID(),version,group,++ordinal,"\"" + housing.name() + "\"",evidence);
        }
    }

    static String validatedLink(String input) {
        if (input == null || input.isBlank()) return null;
        try {
            var uri = new java.net.URI(input.strip());
            if ("https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getRawUserInfo() == null) {
                return uri.toASCIIString();
            }
        } catch (java.net.URISyntaxException ignored) {
            // Report the same validation error for malformed and unsupported URLs.
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "공식 신청처의 HTTPS 주소를 입력하세요.");
    }
}
