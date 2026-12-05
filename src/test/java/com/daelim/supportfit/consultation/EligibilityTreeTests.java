package com.daelim.supportfit.consultation;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class EligibilityTreeTests {
    @Autowired JdbcTemplate jdbc;
    @Autowired EligibilityTree rules;
    final UUID version = RentAnswerRepository.NOTICE_VERSION;

    @Test void nestedAlternativesHandleUnconfirmedUnsupportedAndIncompleteConditions() {
        UUID root = group(null,"ALL");
        UUID any = group(root,"ANY");
        rule(any,"housingType","MONTHLY_RENT");
        rule(any,"unsupported","JEONSE");
        rule(root,"housingType","MONTHLY_RENT");
        assertThat(status("PROPOSED","MONTHLY_RENT")).isEqualTo("추가 확인 필요");
        assertThat(status("CONFIRMED","JEONSE")).isEqualTo("조건 불일치");
        assertThat(status("CONFIRMED","MONTHLY_RENT")).isEqualTo("추가 확인 필요");
        jdbc.update("update program_version set requirements_complete=true where id=?",version);
        assertThat(status("CONFIRMED","MONTHLY_RENT")).isEqualTo("조건 충족 가능");
    }

    String status(String state, String value) {
        var profile = new ChatAgeProfile.Summary(null,new ChatAgeProfile.Housing(state,value),List.of(),null, null);
        return rules.evaluate(version,profile).status();
    }

    @Test void reviewedAgeBoundsRequireConfirmedInternationalAgeOnTheExactReferenceDate() {
        UUID root = group(null, "ALL");
        var date = java.time.LocalDate.of(2026, 7, 1);
        jdbc.update("""
                insert into eligibility_node(id,program_version_id,parent_id,ordinal,node_type,field_key,operator,value_json,evidence_chunk_id)
                select ?,?,?,1,'RULE','internationalAge','BETWEEN',? format json,id from evidence_chunk where program_version_id=? and ordinal=1
                """, UUID.randomUUID(), version, root, "{\"min\":19,\"max\":34,\"asOf\":\"2026-07-01\"}", version);
        jdbc.update("update program_version set requirements_complete=true where id=?",version);
        assertThat(ageStatus(19, date, "CONFIRMED")).isEqualTo("조건 충족 가능");
        assertThat(ageStatus(34, date, "CONFIRMED")).isEqualTo("조건 충족 가능");
        assertThat(ageStatus(35, date, "CONFIRMED")).isEqualTo("조건 불일치");
        assertThat(ageStatus(18, date.minusDays(1), "CONFIRMED")).isEqualTo("추가 확인 필요");
        assertThat(ageStatus(35, date, "PROPOSED")).isEqualTo("추가 확인 필요");
    }

    private String ageStatus(int years, java.time.LocalDate date, String state) {
        var age = new ChatAgeProfile.View(1, years, state, ChatAgeProfile.Basis.INTERNATIONAL, date);
        return rules.evaluate(version, new ChatAgeProfile.Summary(age, null, List.of(), null, null)).status();
    }

    UUID group(UUID parent, String type) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into eligibility_node(id,program_version_id,parent_id,ordinal,node_type) values(?,?,?,1,?)",
                id,version,parent,type);
        return id;
    }

    void rule(UUID parent,String field,String value) {
        jdbc.update("""
                insert into eligibility_node(id,program_version_id,parent_id,ordinal,node_type,field_key,operator,value_json,evidence_chunk_id)
                select ?,?,?,1,'RULE',?,'EQ',? format json,id from evidence_chunk where program_version_id=? and ordinal=1
                """, UUID.randomUUID(),version,parent,field,"\"" + value + "\"",version);
    }
}
