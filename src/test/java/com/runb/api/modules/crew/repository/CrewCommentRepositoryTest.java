package com.runb.api.modules.crew.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.runb.api.global.dto.CoordinateRequest;
import com.runb.api.global.util.GeometryUtils;
import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.course.entity.CourseType;
import com.runb.api.modules.course.entity.SourceType;
import com.runb.api.modules.course.repository.CourseRepository;
import com.runb.api.modules.crew.entity.Crew;
import com.runb.api.modules.crew.entity.CrewComment;
import com.runb.api.modules.location.entity.Location;
import com.runb.api.modules.location.repository.LocationRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKTReader;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * 댓글 soft delete 후 조회 쿼리가 삭제된 댓글을 실제 DB에서 빼는지 확인
 */
@SpringBootTest(properties = "aws.cloudfront.domain=cdn.test")
@ActiveProfiles("test") // 일회용 PostGIS 컨테이너 사용 (src/test/resources/application-test.yml)
@Transactional
class CrewCommentRepositoryTest {

    private static final String BOUNDARY =
            "MULTIPOLYGON(((125.00 34.00, 125.06 34.00, 125.06 34.02, 125.00 34.02, 125.00 34.00)))";

    @Autowired
    private CrewCommentRepository crewCommentRepository;
    @Autowired
    private CrewRepository crewRepository;
    @Autowired
    private CourseRepository courseRepository;
    @Autowired
    private LocationRepository locationRepository;
    @Autowired
    private MemberRepository memberRepository;
    @Autowired
    private EntityManager entityManager;

    private Member member;
    private Crew crew;

    @BeforeEach
    void setUp() throws ParseException {
        member = memberRepository.save(Member.builder()
                .loginId("comment-test").password("test").email("comment-test@test.com").phone("01000000000")
                .build());

        Location location = locationRepository.save(Location.builder()
                .name("댓글테스트구").code("99006")
                .boundary((MultiPolygon) new WKTReader().read(BOUNDARY)).build());

        List<CoordinateRequest> path = List.of(
                new CoordinateRequest(34.010, 125.035),
                new CoordinateRequest(34.010, 125.045)
        );
        Course course = courseRepository.save(Course.builder()
                .member(member)
                .location(location)
                .name("댓글 테스트 코스")
                .sourceType(SourceType.GPS)
                .courseType(CourseType.ONE_WAY)
                .distanceMeters(920)
                .path(GeometryUtils.toLineString(path))
                .startPoint(GeometryUtils.toPoint(path.getFirst()))
                .endPoint(GeometryUtils.toPoint(path.getLast()))
                .thumbnailUrl("https://cdn.test/course/thumb/test.png")
                .build());

        crew = crewRepository.save(Crew.builder().course(course).name("댓글 테스트 모임")
                .startAt(OffsetDateTime.parse("2026-11-30T07:00:00+09:00"))
                .startPoint(course.getStartPoint()).endPoint(course.getEndPoint()).build());
    }

    @Test
    @DisplayName("삭제한 댓글은 목록에서 빠지고, 행은 남아 deleted_at 이 채워진다")
    void list_excludesDeleted() {
        CrewComment first = save("첫 댓글");
        CrewComment deleted = save("지울 댓글");
        CrewComment last = save("마지막 댓글");
        deleted.delete();
        flushAndClear();

        List<CrewComment> comments = crewCommentRepository.findByCrew_IdAndIdGreaterThanAndDeletedAtIsNullOrderByIdAsc(
                crew.getId(), 0L, PageRequest.of(0, 10));

        assertThat(comments).extracting(CrewComment::getId).containsExactly(first.getId(), last.getId());
        // hard delete 가 아니라 행은 그대로 남는다
        assertThat(crewCommentRepository.findById(deleted.getId()))
                .hasValueSatisfying(comment -> assertThat(comment.getDeletedAt()).isNotNull());
    }

    @Test
    @DisplayName("커서 페이징은 삭제한 댓글을 건너뛰고, 한 건 더 조회해 다음 페이지 여부를 맞게 판단한다")
    void cursorPaging_skipsDeleted() {
        CrewComment c1 = save("1");
        CrewComment c2 = save("2");
        CrewComment c3 = save("3");
        CrewComment c4 = save("4");
        CrewComment c5 = save("5");
        c2.delete();
        c4.delete();
        flushAndClear();
        int pageSize = 2;

        // 서비스처럼 pageSize + 1 개를 조회한다
        List<CrewComment> firstPage = crewCommentRepository.findByCrew_IdAndIdGreaterThanAndDeletedAtIsNullOrderByIdAsc(
                crew.getId(), 0L, PageRequest.of(0, pageSize + 1));

        assertThat(firstPage).extracting(CrewComment::getId).containsExactly(c1.getId(), c3.getId(), c5.getId());
        assertThat(firstPage.size() > pageSize).isTrue(); // hasNext

        // 다음 페이지의 커서는 첫 페이지에서 보여준 마지막 댓글(c3)
        List<CrewComment> secondPage = crewCommentRepository.findByCrew_IdAndIdGreaterThanAndDeletedAtIsNullOrderByIdAsc(
                crew.getId(), c3.getId(), PageRequest.of(0, pageSize + 1));

        assertThat(secondPage).extracting(CrewComment::getId).containsExactly(c5.getId());
        assertThat(secondPage.size() > pageSize).isFalse(); // 마지막 페이지
    }

    @Test
    @DisplayName("수정·삭제 대상 조회는 삭제한 댓글을 찾지 않는다")
    void findTarget_excludesDeleted() {
        CrewComment alive = save("남은 댓글");
        CrewComment deleted = save("지운 댓글");
        deleted.delete();
        flushAndClear();

        assertThat(crewCommentRepository.findByIdAndCrew_IdAndDeletedAtIsNull(alive.getId(), crew.getId())).isPresent();
        assertThat(crewCommentRepository.findByIdAndCrew_IdAndDeletedAtIsNull(deleted.getId(), crew.getId())).isEmpty();
    }

    private CrewComment save(String content) {
        return crewCommentRepository.save(CrewComment.builder().crew(crew).member(member).content(content).build());
    }

    // 1차 캐시를 비워 다음 조회가 실제 DB 를 읽게 한다
    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
