package com.runb.api.modules.course.service;

import com.runb.api.exception.NotFoundException;
import com.runb.api.global.dto.CoordinateRequest;
import com.runb.api.global.util.GeometryUtils;
import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.course.repository.CourseOverlap;
import com.runb.api.modules.course.repository.CourseRepository;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 내가 뛴 경로를 코스와 비교해서 판정
 * - 완주 판정: 이 코스를 완주했나? (기존 코스 완주 기록 GpsCourseService.createCourseRecord, 모임 러닝 종료 RunningRecordService.finish)
 * - 유사 코스 판정: 이미 있는 코스 중 같은 코스가 있나? (GPS 기록 화면·코스 그리기 완료 시 "비슷한 코스" 확인, GpsCourseService.findSimilarCourse)
 *
 * 숫자 계산은 CourseRepository의 쿼리가 하고, 여기서는 기준(80%)으로 맞다/아니다 만 결정
 * 기준값은 아래 상수에 모아 두어서, 나중에 조절할 때 이 파일만 고치면 됨
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true) // 판정은 조회만 하므로 읽기 전용
public class CourseMatchService {

    // 경로 양옆으로 각각 넓히는 거리(m). 띠 전체 폭은 이 값의 2배(30m)
    private static final double BUFFER_M = 15;

    // 완주 기준: 코스 중 이만큼 이상 지나가야 완주 (md 1.4, 노션: 80%)
    private static final double COMPLETION_COVERAGE = 0.8;

    // 유사 코스 기준: 두 방향 비율이 모두 이만큼 이상이어야 같은 코스 (md 1.4: 80%)
    private static final double SIMILAR_COVERAGE = 0.8;

    // 내가 뛴 거리 ÷  코스 길이의 허용 범위
    // - 완주: 최소 80% (왕복 코스를 편도만 뛴 경우를 걸러냄)
    // - 유사: 80~120% (직선 코스를 왕복으로 뛰었거나 두 바퀴 뛴 경로를 같은 코스로 보지 않게)
    private static final double MIN_LENGTH_RATIO = 0.8;
    private static final double MAX_LENGTH_RATIO = 1.20;

    // 유사 코스 후보: 내 출발점에서 이 거리(m) 안을 지나가는 코스만 비교
    private static final double CANDIDATE_RADIUS_M = 100;

    // 유사 코스 후보를 최대 몇 개까지 비교할지
    // [확인 필요] 유사 코스 후보의 개수는 임의로 결정했으므로 논의 필요
    private static final int CANDIDATE_LIMIT = 5;

    private final CourseRepository courseRepository;

    /**
     * 완주 판정: 내가 뛴 경로가 이 코스를 완주한 것인가
     *
     * @param courseId 비교할 코스
     * @param runPath 내가 뛴 경로 (프론트가 정제해서 보낸 좌표 목록, 2개 이상)
     * @return 완주면 true
     */
    public boolean isCompleted(Long courseId, List<CoordinateRequest> runPath) {
        // 코스가 없거나 삭제됐으면 판정할 수 없으므로 404 (모임 러닝 종료도 이 판정을 씀)
        Course course = courseRepository.findByIdAndDeletedAtIsNull(courseId)
                .orElseThrow(() -> new NotFoundException("COURSE_NOT_FOUND"));

        // 좌표 목록 -> 글자(WKT), 쿼리에 넘기려면 글자여야 함
        String runPathWkt = GeometryUtils.toLineString(runPath).toText();

        // 조건 1: 코스 중 내가 뛴 비율이 80% 이상인가
        double courseCoverage = courseRepository.calculateCourseCoverage(courseId, runPathWkt, BUFFER_M);
        if (courseCoverage < COMPLETION_COVERAGE) {
            return false;
        }

        // 조건 2: 내가 뛴 거리가 코스 길이의 80% 이상인가 (왕복 코스를 편도만 뛴 경우 걸러내기)
        double runLength = courseRepository.calculateLengthMeters(runPathWkt);
        return runLength >= course.getDistanceMeters() * MIN_LENGTH_RATIO;
    }

    /**
     * 유사 코스 판정: 이미 있는 코스 중 내 경로와 같은 길이 있나
     *
     * @param runPath 내가 뛴 경로
     * @return 가장 비슷한 코스 1개 (없으면 빈 Optional)
     */
    public Optional<CourseOverlap> findSimilarCourse(List<CoordinateRequest> runPath) {
        String runPathWkt = GeometryUtils.toLineString(runPath).toText();
        double runLength = courseRepository.calculateLengthMeters(runPathWkt);

        // 1단계 쿼리: 내 출발점 근처를 지나는 코스들의 비율을 가장 비슷한 순으로 받아 옴
        List<CourseOverlap> candidates = courseRepository.findSimilarCandidates(
                runPathWkt, BUFFER_M, CANDIDATE_RADIUS_M, CANDIDATE_LIMIT);

        // 기준을 모두 통과하는 첫 번째 코스 = 가장 비슷한 코스
        return candidates.stream()
                .filter(candidate -> isSimilar(candidate, runLength))
                .findFirst();
    }

    /**
     * 후보 하나가 같은 코스 기준을 모두 통과하는지
     * - 코스 중 내가 뛴 비율 >= 80% (코스를 거의 다 지나감)
     * - 내가 뛴 길 중 코스 비율 >= 80% (코스 밖으로 많이 벗어나지 않음)
     * - 내 거리 ÷ 코스 길이가 80 ~ 120% (길이도 비슷함)
     */
    private boolean isSimilar(CourseOverlap candidate, double runLength) {
        double lengthRatio = runLength / candidate.getCourseLengthM();
        return candidate.getCourseCoverage() >= SIMILAR_COVERAGE
                && candidate.getRunCoverage() >= SIMILAR_COVERAGE
                && lengthRatio >= MIN_LENGTH_RATIO
                && lengthRatio <= MAX_LENGTH_RATIO;
    }
}
