package com.daelim.supportfit.consultation;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties = "supportfit.privacy-version=test")
class SampleChecklistTests {
    @Autowired SampleChecklist checklist;
    @Autowired ConsultationSessionService sessions;

    @Test
    void officialPreparationIsRestoredIndependentlyOfPractice() {
        var owner = sessions.create(true, "test");
        var id = owner.sessionId();
        var token = owner.sessionToken();
        String program = "ansan-rent-2026-v2";
        var saved = checklist.set(id, token, program, SampleChecklist.Item.DOCUMENTS, true, 1);
        assertThat(saved.steps()).hasSize(4);
        assertThat(checklist.get(id, token, program)).isEqualTo(saved);
        assertThat(saved.steps()).filteredOn(SampleChecklist.Step::done)
                .extracting(SampleChecklist.Step::key).containsExactly(SampleChecklist.Item.DOCUMENTS);
        assertThat(checklist.get(id, token).steps()).noneMatch(SampleChecklist.Step::done);
        sessions.delete(id, token);
    }

    @Test
    void restoresProgressAndRejectsStaleOrForeignChanges() {
        var owner = sessions.create(true, "test");
        var other = sessions.create(true, "test");
        var id = owner.sessionId();
        var token = owner.sessionToken();
        var item = SampleChecklist.Item.AGE;
        assertThat(checklist.get(id, token).steps()).noneMatch(SampleChecklist.Step::done);
        var saved = checklist.set(id, token, item, true, 1);
        assertThat(saved.version()).isEqualTo(2);
        assertThat(checklist.get(id, token)).isEqualTo(saved);
        assertThatThrownBy(() -> checklist.set(id, token, item, false, 1)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> checklist.set(id, other.sessionToken(), item, false, 2))
                .isInstanceOf(ConsultationSessionService.SessionNotFoundException.class);
        assertThat(checklist.set(id, token, item, false, 2).steps()).noneMatch(SampleChecklist.Step::done);
        sessions.delete(id, token);
    }
}
