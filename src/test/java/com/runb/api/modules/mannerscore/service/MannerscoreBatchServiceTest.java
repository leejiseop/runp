package com.runb.api.modules.mannerscore.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.runb.api.modules.mannerscore.entity.Mannerscore;
import com.runb.api.modules.mannerscore.repository.MannerscoreRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * MannerscoreBatchService(받은 평가를 매너 점수에 반영)가 실제 DB에서 잘 동작하는지 확인
 *
 * 평가는 created_at 을 과거로 지정해야 해서 SQL 로 직접 넣는다.
 * 반영 기준 시각은 "지금부터 하루 전"으로 고정해서 넘긴다.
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
    private OffsetDateTime appliedBefore;

    @BeforeEach
    void setUp() {
        target = saveMember("batch-target");
        voter = saveMember("batch-voter");
        appliedBefore = OffsetDateTime.now().minusDays(1);
    }

    @Test
    void 반영_시점이_지난_평가로_매너점수를_만든다() {
        insertVotes(true, 3, 3);
        insertVotes(false, 1, 3);

        int updated = mannerscoreBatchService.applyVotes(appliedBefore);

        assertThat(updated).isEqualTo(1);
        Mannerscore mannerscore = findMannerscore();
        assertThat(mannerscore.getLikeCount()).isEqualTo(23);
        assertThat(mannerscore.getDislikeCount()).isEqualTo(21);
        // 좋아요 20+3, 싫어요 20+1 저장 → 100 + 100 × 2/44 = 104.5 → 105
        assertThat(mannerscore.getScore()).isEqualTo(105);
    }

    @Test
    void 반영_시점_이후에_받은_평가는_다음_배치로_미룬다() {
        insertVotes(false, 5, 0);

        assertThat(mannerscoreBatchService.applyVotes(appliedBefore)).isZero();
        assertThat(mannerscoreRepository.findByMemberId(target.getId())).isEmpty();
    }

    @Test
    void 이미_매너점수가_있으면_다시_세서_덮어쓰고_여러_번_돌려도_같다() {
        mannerscoreRepository.save(Mannerscore.builder()
                .member(target).likeCount(70).dislikeCount(20).score(Mannerscore.calculateScore(70, 20))
                .build());
        insertVotes(true, 3, 3);
        insertVotes(false, 1, 3);

        mannerscoreBatchService.applyVotes(appliedBefore);
        mannerscoreBatchService.applyVotes(appliedBefore);

        Mannerscore mannerscore = findMannerscore();
        assertThat(mannerscore.getLikeCount()).isEqualTo(23);
        assertThat(mannerscore.getDislikeCount()).isEqualTo(21);
        assertThat(mannerscore.getScore()).isEqualTo(105);
        assertThat(mannerscoreRepository.count()).isEqualTo(1);
    }

    @Test
    void 최근_1000개의_평가만_센다() {
        insertVotes(false, 5, 5);       // 더 오래된 싫어요 → 1000개에서 밀려나 빠진다
        insertVotes(true, 1000, 3);

        mannerscoreBatchService.applyVotes(appliedBefore);

        Mannerscore mannerscore = findMannerscore();
        assertThat(mannerscore.getLikeCount()).isEqualTo(1020);
        assertThat(mannerscore.getDislikeCount()).isEqualTo(20);
        // 좋아요 20+1000, 싫어요 20 저장 → 100 + 100 × 1000/1040 = 196.2 → 196
        assertThat(mannerscore.getScore()).isEqualTo(196);
    }

    @Test
    void 최근_7일_동안_평가받지_않은_회원은_다시_계산하지_않는다() {
        insertVotes(true, 3, 10);

        assertThat(mannerscoreBatchService.applyVotes(appliedBefore)).isZero();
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

    // voter → target 평가를 count 개, daysAgo 일 전에 받은 것으로 넣는다
    private void insertVotes(boolean isLike, int count, int daysAgo) {
        entityManager.createNativeQuery("""
                        INSERT INTO mannerscore_vote (voter_id, target_id, is_like, created_at, updated_at)
                        SELECT :voterId, :targetId, :isLike, now() - make_interval(days => :daysAgo), now()
                        FROM generate_series(1, :count)
                        """)
                .setParameter("voterId", voter.getId())
                .setParameter("targetId", target.getId())
                .setParameter("isLike", isLike)
                .setParameter("daysAgo", daysAgo)
                .setParameter("count", count)
                .executeUpdate();
    }
}
