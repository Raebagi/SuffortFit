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
