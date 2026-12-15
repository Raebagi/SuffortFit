package com.daelim.supportfit.consultation;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties="supportfit.privacy-version=test-v1")
@Transactional
class SelfIntroductionTests {
    @Autowired ConsultationSessionService sessions;
    @Autowired ChatTurnService chat;
    @Autowired ChatAgeProfile profiles;
    @Autowired RegionProfile regions;

    @Test void suggestsBothFieldsAndHonorsLaterCorrections() {
        var session = sessions.create(true, "test-v1");
        var id = session.sessionId();
        var token = session.sessionToken();
        var reply = chat.send(id, token, "안산에 살고 2001년생인데 취업 준비 중이에요. 받을 수 있는 지원이 있나요?");
        assertThat(reply.reply().getContent()).contains("안산시", "2001년생", "확인");
        var profile = profiles.summary(id, token);
        assertThat(profile.age().birthYear()).isEqualTo(2001);
        assertThat(profile.age().state()).isEqualTo("PROPOSED");
        assertThat(profile.region().state()).isEqualTo("PROPOSED");
        assertThat(profile.interests()).isEmpty();
        regions.update(id, token, profile.age().profileVersion(), RegionProfile.Region.OTHER);
        profiles.review(id, token, new ChatAgeProfile.Review(profiles.get(id, token).profileVersion(), null, null, null, 2002));
        chat.send(id, token, "저는 안산시에서 사는 2000년생입니다.");
        var revised = profiles.summary(id, token);
        assertThat(revised.region().region()).isEqualTo(RegionProfile.Region.OTHER);
        assertThat(revised.age().birthYear()).isEqualTo(2002);
    }

    @Test void acceptsReorderedInformationAndDistricts() {
        for (String input : List.of("저는 2001년생이고 경기도 안산시 단원구에 살아요.",
                "안녕하세요! 지금 경기도 안산시 상록구에 거주 중인 2001 년생입니다.",
                "안산에 살면서 취업 준비 중인 2001년생이에요~")) {
            assertThat(SelfIntroduction.read(input)).isEqualTo(new SelfIntroduction(true, 2001, null));
        }
        assertThat(SelfIntroduction.read("안산시에 사는 25살이에요")).isEqualTo(new SelfIntroduction(true, null, 25));
    }

    @Test void rejectsOtherPeopleNegationsAndEligibilityRanges() {
        for (String input : List.of("친구는 안산에 살고 2001년생이에요", "저는 안산에 살지 않아요",
                "안산에 살았는데 지금은 수원에 살아요", "2001년생이 아니에요", "저는 2001년생 또는 2002년생",
                "19세 이상이면 가능한가요?", "2001년생도 신청할 수 있나요?", "[안산 거주 25세] 지원 조건",
                "아이가 3살이에요", "2001년생과 25살은 같나요?")) {
            assertThat(SelfIntroduction.read(input)).as(input).isEqualTo(new SelfIntroduction(false, null, null));
        }
    }
}
