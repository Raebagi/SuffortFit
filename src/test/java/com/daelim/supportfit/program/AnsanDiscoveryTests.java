package com.daelim.supportfit.program;

import java.time.Instant;
import java.util.UUID;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class AnsanDiscoveryTests {
    @Autowired DiscoveryRepository repository;
    @Autowired JdbcTemplate jdbc;

    @Autowired CandidateReviewRepository reviews;
    @Autowired ReviewedPublication publication;
    @Autowired OfficialNoticeController notices;

    @Test void publishesSelectedRevisionOnceWithOriginalSourceAndEvidence() {
        repository.save(UUID.randomUUID(), java.util.List.of(new AnsanDiscovery.Candidate("7654000","지원 공고")), Instant.now());
        var item = reviews.list(CandidateReviewRepository.State.PENDING).get(0);
        reviews.update(item.source(), item.externalId(), item.revision(), CandidateReviewRepository.State.SELECTED);
        var today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Seoul"));
        var review = new ReviewedPublication.Review(item.source(), item.externalId(), item.revision()+1,
                "검토 기관", ReviewedPublication.Category.HOUSING,true,"대상 확인","방문 신청",today,today, java.util.List.of(" 신청서 ", "해당자만 · 증빙서류", "신청서"), "https://agency.example/apply", java.util.List.of(ReviewedPublication.Housing.JEONSE), java.util.List.of("신청서 작성", "담당 창구 방문"), new ReviewedAgeRange(19, 34, today));
        var reversed = new ReviewedPublication.Review(review.source(),review.externalId(),review.revision(),
                review.agency(),review.category(),review.ansanOnly(),review.eligibility(),review.instructions(),today,today.minusDays(1),null,null,null,null,null);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> publication.publish(reversed))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        var version = publication.publish(review);
        var listed = notices.notices().stream().filter(itemView -> version.equals(itemView.versionId())).findFirst().orElseThrow();
        assertThat(notices.detail(version).documents()).containsExactly("신청서","해당자만 · 증빙서류");
        assertThat(notices.detail(version).steps()).extracting(OfficialNoticeController.Step::title).containsExactly("신청서 작성", "담당 창구 방문");
        assertThat(notices.detail(version).applicationUrl()).isEqualTo(review.applicationUrl());
        assertThat(listed.start()).isEqualTo(today);
        assertThat(listed.end()).isEqualTo(today);
        assertThat(listed.status()).isEqualTo("공고상 접수 기간 내");
        assertThat(notices.detail(version).officialUrl()).isEqualTo(item.officialUrl());
        assertThat(notices.detail(version).evidence()).containsExactly("지원 조건 · 대상 확인","신청 방법 · 방문 신청");
        assertThat(notices.notices()).extracting(OfficialNoticeCatalog.Notice::versionId).contains(version);
        assertThat(reviews.list(CandidateReviewRepository.State.SELECTED)).isEmpty();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> publication.publish(review))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }

    @Test void optionalApplicationLinkRequiresAnAbsoluteHttpsAddress() {
        assertThat(ReviewedPublication.validatedLink(" ")).isNull();
        for (String invalid : java.util.List.of("/apply","http://agency.example","javascript:void(0)","https://user@agency.example")) {
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> ReviewedPublication.validatedLink(invalid))
                    .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        }
    }

    @Test void republishesChangedContentOnlyAfterReviewAndPreservesEarlierVersion() {
        var initial = new AnsanDiscovery.Candidate("9876000", "초기 공고");
        repository.save(UUID.randomUUID(), java.util.List.of(initial), Instant.now());
        UUID first = publishCandidate(reviews.list(CandidateReviewRepository.State.PENDING).get(0), "방문 신청");
        repository.save(UUID.randomUUID(), java.util.List.of(initial), Instant.now());
        var published = reviews.list(CandidateReviewRepository.State.PUBLISHED).get(0);
        assertThat(publishCandidate(published, "방문 신청")).isEqualTo(first);
        repository.save(UUID.randomUUID(), java.util.List.of(new AnsanDiscovery.Candidate(initial.number(),"변경 공고")), Instant.now());
        assertThat(notices.notices()).extracting(OfficialNoticeCatalog.Notice::versionId).contains(first);
        var changed = reviews.list(CandidateReviewRepository.State.PENDING).get(0);
        UUID second = publishCandidate(changed, "온라인 신청");
        assertThat(second).isNotEqualTo(first);
        assertThat(notices.notices()).extracting(OfficialNoticeCatalog.Notice::versionId).contains(second).doesNotContain(first);
        assertThat(notices.detail(first).title()).isEqualTo("초기 공고");
        assertThat(notices.detail(second).title()).isEqualTo("변경 공고");
        assertThat(jdbc.queryForObject("select version_number from program_version where id=?", Integer.class, second)).isEqualTo(2);
    }

    private UUID publishCandidate(CandidateReviewRepository.Candidate candidate, String instructions) {
        reviews.update(candidate.source(),candidate.externalId(),candidate.revision(),CandidateReviewRepository.State.SELECTED);
        return publication.publish(new ReviewedPublication.Review(candidate.source(),candidate.externalId(),candidate.revision()+1,
                "검토 기관", ReviewedPublication.Category.HOUSING,true,"검수한 조건",instructions,null,null,null,null,null,null,null));
    }

    @Test void preservesDecisionsAcrossCollectionAndReopensChangedTitles() {
        var rows = java.util.List.of(new AnsanDiscovery.Candidate("7654321","지원 공고"));
        repository.save(UUID.randomUUID(), rows, Instant.now());
        var item = reviews.list(CandidateReviewRepository.State.PENDING).get(0);
        var controller = new CandidateReviewController(reviews, publication, "test-key");
        var change = new CandidateReviewController.Change(item.source(), item.externalId(), item.revision(),
                CandidateReviewRepository.State.SELECTED);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> controller.change(change, "wrong"))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        controller.change(change, "test-key");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> controller.change(change, "test-key"))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        repository.save(UUID.randomUUID(), rows, Instant.now());
        assertThat(reviews.list(CandidateReviewRepository.State.SELECTED)).hasSize(1);
        repository.save(UUID.randomUUID(), java.util.List.of(new AnsanDiscovery.Candidate("7654321","변경된 지원 공고")), Instant.now());
        assertThat(reviews.list(CandidateReviewRepository.State.PENDING)).extracting(CandidateReviewRepository.Candidate::title)
                .containsOnlyOnce("변경된 지원 공고");
        assertThat(jdbc.queryForObject("select count(*) from program where external_id='WWW13/7654321'", Integer.class)).isZero();
    }

    @Test void repeatedDiscoveryUpdatesOneCandidateAndLeavesReviewedCatalogUntouched() {
        var page = Jsoup.parse("""
                <table><tr><td><a onclick='fnGoDetail( 7654333 ); return false;'>청년 지원</a>
                <a onclick='fnGoDetail(7654333); return false;'>중복</a>
                <a onclick='fnGoDetail(1667910); return false;'>이미 등록한 월세 지원</a>
                <a onclick='other(123)'>외부 링크</a></td></tr></table>
                """);
        var rows = AnsanDiscovery.parse(page);
        assertThat(rows).hasSize(2);
        repository.save(UUID.randomUUID(), rows, Instant.now());
        repository.save(UUID.randomUUID(), rows, Instant.now());
        repository.record(UUID.randomUUID(), Instant.now(), "FAILED", 0, "UNAVAILABLE");
        assertThat(jdbc.queryForList("select title from notice_discovery_candidate where external_id in ('WWW13/7654333','WWW13/1667910')", String.class))
                .containsExactly("청년 지원");
        assertThat(jdbc.queryForObject("select count(*) from program where external_id='WWW13/7654333'", Integer.class)).isZero();
    }
}
