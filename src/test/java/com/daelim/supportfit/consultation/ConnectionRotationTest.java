package com.daelim.supportfit.consultation;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ConnectionRotationTest {
    @Test
    void sameConsultationAcceptsWritesAfterSchemaConnectionCloses() throws Exception {
        String url = "jdbc:h2:mem:" + UUID.randomUUID();
        try (var active = DriverManager.getConnection(url); var sql = active.createStatement()) {
            try (var setup = DriverManager.getConnection(url); var init = setup.createStatement()) {
                init.execute("RUNSCRIPT FROM 'classpath:schema.sql'");
                init.execute("insert into consultation_session values(random_uuid(),'test',1,'test',current_timestamp,dateadd('DAY',1,current_timestamp),current_timestamp)");
            }
            String insert = "insert into profile_fact(id,session_id,field_key,state) select random_uuid(),id,'region',";
            assertEquals(1, sql.executeUpdate(insert + "'CONFIRMED' from consultation_session"));
            assertEquals(1, sql.executeUpdate("update profile_fact set state='SKIPPED'"));
            SQLException invalid = assertThrows(SQLException.class, () -> sql.executeUpdate("update profile_fact set state='INVALID'"));
            assertEquals("23513", invalid.getSQLState());
        }
    }
}
