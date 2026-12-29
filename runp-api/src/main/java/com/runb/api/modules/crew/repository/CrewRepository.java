package com.runb.api.modules.crew.repository;

import com.runb.api.modules.crew.entity.Crew;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface CrewRepository extends JpaRepository<Crew, Long> {

    // 동일 코스·동일 출발 시간에 모집 중인(삭제되지 않은) 모임 수
    long countByCourse_IdAndStartAtAndDeletedAtIsNull(Long courseId, OffsetDateTime startAt);

    // [모임 대기화면용] 삭제되지 않은 모임을 코스와 함께 가져온다 (코스를 따로 조회하지 않도록 fetch join)
    @Query("SELECT c FROM Crew c JOIN FETCH c.course WHERE c.id = :crewId AND c.deletedAt IS NULL")
    Optional<Crew> findActiveWithCourse(@Param("crewId") Long crewId);

    /**
     * [모임 참가·나가기용] 삭제되지 않은 모임 행에 쓰기 잠금(SELECT ... FOR UPDATE)을 걸고 조회
     * 참가·나가기가 한 모임에 동시에 몰려도 한 요청씩 "확인 -> 변경"을 해서 정원 초과·닉네임 중복·방장 없는 모임이 생기지 않는다
     * 앞 요청이 모임을 삭제하고 끝나면, 기다리던 요청은 deletedAt 조건을 다시 확인하므로 빈 결과(404)를 받는다
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Crew c WHERE c.id = :crewId AND c.deletedAt IS NULL")
    Optional<Crew> findActiveByIdForUpdate(@Param("crewId") Long crewId);

    /**
     * [회원 탈퇴용] 이 회원이 참가 중인 삭제되지 않은 모임을 모두 쓰기 잠금을 걸고 조회
     * 여러 모임을 한 번에 잠그므로, 동시에 탈퇴하는 회원끼리 교착이 생기지 않도록 모임 ID 순서로 잠근다
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT c FROM Crew c
            WHERE c.deletedAt IS NULL
              AND c.id IN (
                  SELECT p.crew.id FROM CrewParticipant p
                  WHERE p.member.id = :memberId AND p.canceledAt IS NULL)
            ORDER BY c.id ASC
            """)
    List<Crew> findJoinedCrewsForUpdate(@Param("memberId") Long memberId);

    /*
     * 모임 목록 조회(GET /api/crews/crewsList)의 공통 조각. 출발 일시순·거리순 쿼리와 개수 쿼리가 같이 쓴다
     *
     * [CREW_LIST_SELECT] 모임 카드에 필요한 칸
     * - 모임 이름: 코스 이름을 그대로 쓴다 (crew.name 대신 co.name. 예전에 다른 이름으로 저장된 모임도 코스 이름으로 보임)
     * - 현재 인원: 참가 취소하지 않은 참가자 수 (방장 포함)
     * - 차단 여부: 이 모임의 참가자 중 :memberId 가 차단한(해제하지 않은) 사람이 있는지
     * - 참가 확정 시간(confirmMinute): 모집 상태 CLOSED 계산용
     * - 참가 여부(joined): :memberId 가 참가 중인지 (비로그인이면 :memberId 가 null 이라 false)
     * 코스명·썸네일·자치구 이름·인원·차단 여부·참가 여부를 한 쿼리에서 가져와서 모임마다 따로 조회하지 않는다 (N+1 방지)
     *
     * [CREW_LIST_FROM_WHERE] 조건
     * - 삭제된 모임·삭제된 코스의 모임 제외, 출발 시각이 :startFrom 이상인 모임만 (이미 출발한 모임 제외)
     * - 참가 확정 시간이 지나도 출발 전까지는 보여준다 (모집 상태 CLOSED. 같은 시간 모임 3개 제한에 걸린 이유를 볼 수 있게)
     * - :startTo 가 있으면 그 시각 전에 출발하는 모임만 (date 필터: 그날 하루)
     * - :courseId 가 있으면 그 코스의 모임만
     * - 자치구 코드: 모임이 속한 코스의 대표 자치구(course.location) 기준, ''이면 조건을 건너뜀
     * - 검색어: 코스명 부분 일치 (모임 이름 = 코스 이름), ''이면 '%%' = 전부 통과
     * - :includeFull 이 false 면 참가할 수 없는 모임 제외: 정원이 찬 모임(FULL) + 참가 확정 시간이 지난 모임(CLOSED)
     *   (출발까지 남은 초 > 참가확정시간(초)로 비교. "startAt - n minute" 은 Hibernate 가 timestamp(시간대 없음)로 바꿔서 시간대가 어긋남)
     * - 내가 참가 중인 모임은 제외 (첫 페이지의 myCrews 로 따로 준다. findMyActiveCrews)
     * :courseId·:startTo 는 null 이면 조건을 건너뛴다. null 만 넘어오면 PostgreSQL 이 타입을 몰라서 오류가 나므로 CAST 로 타입을 알려준다
     *
     * [CREW_DISTANCE] 내 위치(:longitude, :latitude)에서 모임 출발지(crew.start_point)까지 거리(m)
     * - ST_MakePoint(경도, 위도) 로 내 위치를 점으로 만들고 ST_SetSRID(.., 4326) 로 GPS 좌표라고 표시
     * - ST_DistanceSphere: 지구를 공으로 보고 두 점 사이 거리를 미터로 계산 (서울 안 거리라 오차가 거의 없다)
     */
    String CREW_LIST_SELECT = """
            c.id, co.id, co.name, co.name, co.thumbnailUrl, l.name, c.startAt,
            c.mannerscoreLimit, c.maxParticipants,
            (SELECT COUNT(p) FROM CrewParticipant p WHERE p.crew = c AND p.canceledAt IS NULL),
            c.goalPaceSeconds,
            CASE WHEN EXISTS (
                SELECT 1 FROM CrewParticipant bp, MemberBlock b
                WHERE bp.crew = c AND bp.canceledAt IS NULL
                  AND b.blocker.id = :memberId AND b.blocked = bp.member AND b.deletedAt IS NULL
            ) THEN true ELSE false END,
            c.confirmMinute,
            CASE WHEN EXISTS (
                SELECT 1 FROM CrewParticipant jp
                WHERE jp.crew = c AND jp.canceledAt IS NULL AND jp.member.id = :memberId
            ) THEN true ELSE false END
            """;

    String CREW_LIST_FROM_WHERE = """
            FROM Crew c
            JOIN c.course co
            JOIN co.location l
            WHERE c.deletedAt IS NULL
              AND co.deletedAt IS NULL
              AND c.startAt >= :startFrom
              AND (CAST(:startTo AS OffsetDateTime) IS NULL OR c.startAt < :startTo)
              AND (CAST(:courseId AS Long) IS NULL OR co.id = :courseId)
              AND (:locationCode = '' OR l.code = :locationCode)
              AND co.name LIKE CONCAT('%', :keyword, '%')
              AND (:includeFull = true
                   OR ((SELECT COUNT(fp) FROM CrewParticipant fp WHERE fp.crew = c AND fp.canceledAt IS NULL) < c.maxParticipants
                       AND (c.startAt - :now) by second > c.confirmMinute * 60))
              AND NOT EXISTS (
                  SELECT 1 FROM CrewParticipant mp
                  WHERE mp.crew = c AND mp.canceledAt IS NULL AND mp.member.id = :memberId)
            """;

    String CREW_LIST_COUNT = "SELECT COUNT(c) " + CREW_LIST_FROM_WHERE;

    String CREW_DISTANCE = """
            CAST(function('ST_DistanceSphere', c.startPoint,
                function('ST_SetSRID', function('ST_MakePoint', :longitude, :latitude), 4326)) AS Double)
            """;

    /**
     * [모임 목록 조회 - 출발 일시순] 조건에 맞는 모임을 한 페이지만 카드 모양으로 가져옴
     * 정렬·페이지는 Pageable 로 받음 (CrewSort.toSort()). 거리는 계산하지 않는다 (distanceMeters = null)
     */
    @Query(value = "SELECT new com.runb.api.modules.crew.repository.CrewSummary(" + CREW_LIST_SELECT + ") "
            + CREW_LIST_FROM_WHERE,
            countQuery = CREW_LIST_COUNT)
    Page<CrewSummary> searchCrews(
            @Param("memberId") Long memberId,
            @Param("courseId") Long courseId,
            @Param("locationCode") String locationCode,
            @Param("keyword") String keyword,
            @Param("now") OffsetDateTime now,
            @Param("startFrom") OffsetDateTime startFrom,
            @Param("startTo") OffsetDateTime startTo,
            @Param("includeFull") boolean includeFull,
            Pageable pageable
    );

    /**
     * [모임 목록 조회 - 거리순] 내 위치에서 모임 출발지가 가까운 순으로 한 페이지만 가져옴
     * 조건은 출발 일시순과 같고, 거리가 같으면 출발이 빠른 순 → 먼저 개설된 순
     * 정렬을 쿼리에 직접 적었으므로 Pageable 에는 정렬 없이 page·size 만 넘긴다
     */
    @Query(value = "SELECT new com.runb.api.modules.crew.repository.CrewSummary(" + CREW_LIST_SELECT + ", "
            + CREW_DISTANCE + ") "
            + CREW_LIST_FROM_WHERE
            + " ORDER BY " + CREW_DISTANCE + " ASC, c.startAt ASC, c.id ASC",
            countQuery = CREW_LIST_COUNT)
    Page<CrewSummary> searchCrewsByDistance(
            @Param("memberId") Long memberId,
            @Param("courseId") Long courseId,
            @Param("locationCode") String locationCode,
            @Param("keyword") String keyword,
            @Param("now") OffsetDateTime now,
            @Param("startFrom") OffsetDateTime startFrom,
            @Param("startTo") OffsetDateTime startTo,
            @Param("includeFull") boolean includeFull,
            @Param("latitude") double latitude,
            @Param("longitude") double longitude,
            Pageable pageable
    );

    /**
     * [모임 목록 조회 - 참가 중인 모임] 내가 참가 중이고 출발 시각이 :visibleFrom 보다 늦은 모임 전체를 출발이 빠른 순으로
     * 검색어·자치구·날짜·마감 제외 조건과 상관없이 목록 맨 위 "참가 중인 모임" 칸에 보여준다 (일반 목록에서는 빠짐)
     * :visibleFrom 을 지금보다 이르게 주면 이미 출발한 모임도 들어온다 (출발 뒤에도 대기화면 -> 모임 러닝 시작으로 갈 수 있게)
     * 시각 계산은 호출하는 쪽에서 한다 ("startAt - n hour" 는 Hibernate 가 시간대 없는 timestamp 로 바꿔서 어긋남)
     * 모임은 한 번에 하나만 참가할 수 있어서 몇 개 안 되므로 페이지 없이 전부 가져온다
     */
    @Query("SELECT new com.runb.api.modules.crew.repository.CrewSummary(" + CREW_LIST_SELECT + ") "
            + """
            FROM Crew c
            JOIN c.course co
            JOIN co.location l
            WHERE c.deletedAt IS NULL
              AND c.startAt > :visibleFrom
              AND EXISTS (
                  SELECT 1 FROM CrewParticipant mp
                  WHERE mp.crew = c AND mp.canceledAt IS NULL AND mp.member.id = :memberId)
            ORDER BY c.startAt ASC, c.id ASC
            """)
    List<CrewSummary> findMyActiveCrews(@Param("memberId") Long memberId, @Param("visibleFrom") OffsetDateTime visibleFrom);
}
