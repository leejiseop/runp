package com.runb.api.modules.mannerscore.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.runb.api.modules.mannerscore.entity.Mannerscore;
import com.runb.api.modules.mannerscore.repository.MannerscoreRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * MannerscoreBatchService(반영 시각이 지난 평가를 매너 점수에 반영)가 실제 DB에서 잘 동작하는지 확인
 *
 * 평가는 created_at, applies_at 을 원하는 시각으로 지정해야 해서 SQL 로 직접 넣는다.
 * 배치 기준 시각(now)은 테스트마다 고정해서 넘긴다.
 * @Transactional 덕분에 테스트가 끝나면 전부 롤백된다.
 */
@SpringBootTest
@ActiveProfiles("test") // 일회용 PostGIS 컨테이너 사용 (src/test/resources/application-test.yml)
@Transactional
class MannerscoreBatchServiceTest {

    @Autowired
    private MannerscoreBatchService mannerscoreBatchService;  // 테스트 대상
    @Autowired
    private MannerscoreRepository mannerscoreRepository;
    @Autowired
    private MemberRepository memberRepository;
    @Autowired
    private EntityManager entityManager;

    private Member target;  // 평가받는 회원
    private Member voter;   // 평가하는 회원
    private OffsetDateTime now;

    @BeforeEach
    void setUp() {
        target = saveMember("batch-target");
        voter = saveMember("batch-voter");
        now = OffsetDateTime.now();
    }

    @Test
    void 반영_시각이_지난_평가로_매너점수를_만든다() {
        insertVotes(true, 3, Duration.ofHours(2));
        insertVotes(false, 1, Duration.ofHours(2));

        int updated = mannerscoreBatchService.applyVotes(now);

        assertThat(updated).isEqualTo(1);
        Mannerscore mannerscore = findMannerscore();
        assertThat(mannerscore.getLikeCount()).isEqualTo(23);
        assertThat(mannerscore.getDislikeCount()).isEqualTo(21);
        // 좋아요 20+3, 싫어요 20+1 저장 → 100 + 100 × 2/44 = 104.5 → 105
        assertThat(mannerscore.getScore()).isEqualTo(105);
    }

    @Test
    void 반영_시각이_아직_안_된_평가는_세지_않는다() {
        insertVotes(true, 3, Duration.ofHours(2));
        insertVotes(false, 5, Duration.ofHours(-5));   // 5시간 뒤에 반영될 싫어요

        mannerscoreBatchService.applyVotes(now);

        Mannerscore mannerscore = findMannerscore();
        assertThat(mannerscore.getLikeCount()).isEqualTo(23);
        assertThat(mannerscore.getDislikeCount()).isEqualTo(20);
        // 100 + 100 × 3/43 = 106.97 → 107
        assertThat(mannerscore.getScore()).isEqualTo(107);
    }

    @Test
    void 반영_시각이_된_평가가_없으면_점수를_만들지_않는다() {
        insertVotes(false, 5, Duration.ofHours(-5));

        assertThat(mannerscoreBatchService.applyVotes(now)).isZero();
        assertThat(mannerscoreRepository.findByMemberId(target.getId())).isEmpty();
    }

    @Test
    void 이미_매너점수가_있으면_다시_세서_덮어쓰고_여러_번_돌려도_같다() {
        mannerscoreRepository.save(Mannerscore.builder()
                .member(target).likeCount(70).dislikeCount(20).score(Mannerscore.calculateScore(70, 20))
                .build());
        insertVotes(true, 3, Duration.ofHours(2));
        insertVotes(false, 1, Duration.ofHours(2));

        mannerscoreBatchService.applyVotes(now);
        mannerscoreBatchService.applyVotes(now);

        Mannerscore mannerscore = findMannerscore();
        assertThat(mannerscore.getLikeCount()).isEqualTo(23);
        assertThat(mannerscore.getDislikeCount()).isEqualTo(21);
        assertThat(mannerscore.getScore()).isEqualTo(105);
        assertThat(mannerscoreRepository.count()).isEqualTo(1);
    }

    @Test
    void 최근_1000개의_평가만_센다() {
        insertVotes(false, 5, Duration.ofHours(5));     // 더 오래된 싫어요 → 1000개에서 밀려나 빠진다
        insertVotes(true, 1000, Duration.ofHours(2));

        mannerscoreBatchService.applyVotes(now);

        Mannerscore mannerscore = findMannerscore();
        assertThat(mannerscore.getLikeCount()).isEqualTo(1020);
        assertThat(mannerscore.getDislikeCount()).isEqualTo(20);
        // 좋아요 20+1000, 싫어요 20 저장 → 100 + 100 × 1000/1040 = 196.2 → 196
        assertThat(mannerscore.getScore()).isEqualTo(196);
    }

    @Test
    void 최근_7일_동안_반영_시각이_된_평가가_없는_회원은_다시_계산하지_않는다() {
        insertVotes(true, 3, Duration.ofDays(8));

        assertThat(mannerscoreBatchService.applyVotes(now)).isZero();
    }

    private Mannerscore findMannerscore() {
        entityManager.flush();
        entityManager.clear();
        return mannerscoreRepository.findByMemberId(target.getId()).orElseThrow();
    }

    private Member saveMember(String loginId) {
        return memberRepository.save(Member.builder()
                .loginId(loginId)
                .password("test")
                .email(loginId + "@test.com")
                .phone("01000000000")
                .build());
    }

    /**
     * voter → target 평가를 count 개 넣는다
     * 반영 시각은 now 보다 appliedAgo 만큼 전(음수면 그만큼 뒤), 평가 시각은 반영 시각보다 2일 전
     */
    private void insertVotes(boolean isLike, int count, Duration appliedAgo) {
        OffsetDateTime appliesAt = now.minus(appliedAgo);
        entityManager.createNativeQuery("""
                        INSERT INTO mannerscore_vote (voter_id, target_id, is_like, created_at, updated_at, applies_at)
                        SELECT :voterId, :targetId, :isLike, :createdAt, :createdAt, :appliesAt
                        FROM generate_series(1, :count)
                        """)
                .setParameter("voterId", voter.getId())
                .setParameter("targetId", target.getId())
                .setParameter("isLike", isLike)
                .setParameter("createdAt", appliesAt.minusDays(2))
                .setParameter("appliesAt", appliesAt)
                .setParameter("count", count)
                .executeUpdate();
    }
}
