package com.runb.api.modules.course.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.global.util.GeometryUtils;
import com.runb.api.modules.course.dto.CourseCreateRequest;
import com.runb.api.modules.course.dto.CourseCreateResponse;
import com.runb.api.modules.course.dto.CourseFormRequest;
import com.runb.api.modules.course.dto.DrawCourseCreateRequest;
import com.runb.api.modules.course.dto.DrawCourseCreateResponse;
import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.course.entity.CourseTag;
import com.runb.api.modules.course.entity.SourceType;
import com.runb.api.modules.course.repository.CourseRepository;
import com.runb.api.modules.course.repository.CourseTagRepository;
import com.runb.api.modules.image.service.ImageKeyValidator;
import com.runb.api.modules.image.service.ImageUrlResolver;
import com.runb.api.modules.image.type.ImagePurpose;
import com.runb.api.modules.location.entity.Location;
import com.runb.api.modules.location.repository.LocationRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import com.runb.api.modules.tag.entity.Tag;
import com.runb.api.modules.tag.entity.TagCategory;
import com.runb.api.modules.tag.repository.TagRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.locationtech.jts.geom.LineString;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.runb.api.modules.running.entity.CompletionStatus;
import com.runb.api.modules.running.entity.RunningRecord;
import com.runb.api.modules.running.repository.RunningRecordRepository;
import com.runb.api.modules.course.dto.CourseSimilarRequest;
import com.runb.api.modules.course.dto.CourseSimilarResponse;
import com.runb.api.modules.course.repository.CourseOverlap;
import java.util.Optional;
import com.runb.api.modules.course.dto.CourseRecordCreateRequest;
import com.runb.api.modules.course.dto.CourseRecordCreateResponse;
import java.time.OffsetDateTime;

/**
 * GPS로 뛴 경로와 그리기 경로를 코스로 다루는 기능
 * - 트랙 등록 (POST /api/gps/courses)
 * - 그리기 등록 (POST /api/courses/draw)
 * - 유사 코스 조회 (POST /api/gps/courses/similar)
 * - 기존 코스 완주 기록 (POST /api/gps/courses/{courseId}/records)
 * 코스 조회(CourseService)와 파일이 겹치지 않게 따로 둠
 */
@Service
@RequiredArgsConstructor    // final 필드(Repository들)를 자동으로 넣어주는 생성자를 따로 만들어 줌
@Transactional(readOnly = true) // 기본은 읽기만 모드, 저장하는 메서드에만 따로 @Transactional을 붙임
public class GpsCourseService {

    // 서버가 잰 길이가 프론트 거리의 몇 % 이상이어야 통과인지 (노션: 90%이상)
    private static final double MIN_DISTANCE_RATIO = 0.9;

    // 서버가 잰 길이가 프론트 거리의 몇 % 이하여야 통과인지
    // PostGIS는 지구 모양을 더 정확히 반영해서 프론트(하버사인 공식)보다 0.1~0.3% 길게 나오므로 1%를 허용
    private static final double MAX_DISTANCE_RATIO = 1.01;

    // 완주 기록으로 인정하는 최소 거리(m). 코스 최소 거리(1km)와 같은 기준
    private static final int MIN_RUN_DISTANCE_M = 1000;

    private final CourseRepository courseRepository;
    private final CourseTagRepository courseTagRepository;
    private final LocationRepository locationRepository;
    private final MemberRepository memberRepository;
    private final TagRepository tagRepository;
    private final RunningRecordRepository runningRecordRepository;
    private final CourseMatchService courseMatchService;    // 유사 코스 판정 담당
    private final ImageKeyValidator imageKeyValidator;

    private final ImageUrlResolver imageUrlResolver;  // S3 키 -> 화면에서 쓸 CDN 주소

    /**
     * 코스 등록. 중간에 하나라도 실패하면 @Transactional에 의해 저장한 것까지 전부 취소
     *
     * @param memberId 코스를 만드는 회원 (로그인한 회원, 컨트롤러에서 @AuthenticationPrincipal 로 받는다)
     * @param request 프론트가 보낸 요청 양식 (이미 @Valid로 기본 검사를 통과한 상태)
     */
    @Transactional
    public CourseCreateResponse createGpsCourse(Long memberId, CourseCreateRequest request) {

        // 1. 코스 저장. GPS로 만든 코스 = 만든 사람이 직접 뛰었으므로 첫 완주자 1명으로 시작
        Course course = saveCourse(memberId, request, SourceType.GPS, 1);

        // 2. 첫 러닝 기록 저장 (코스가 저장돼서 ID가 생긴 뒤에 진행)
        RunningRecord record = saveFirstRecord(course.getMember(), course, request);

        // 3. 태그 연결
        saveTags(course, request);

        // 응답에 코스 정보 + 함께 저장된 러닝 기록 ID를 담음
        return CourseCreateResponse.from(course, record.getId());
    }

    /**
     * 그리기 코스 등록. 중간에 하나라도 실패하면 @Transactional에 의해 저장한 것까지 전부 취소
     * 실제로 뛴 것이 아니므로 완주 수는 0이고 러닝 기록을 만들지 않음
     *
     * @param memberId 코스를 만드는 회원 (로그인한 회원, 컨트롤러에서 @AuthenticationPrincipal 로 받는다)
     * @param request 프론트가 보낸 요청 양식 (이미 @Valid로 기본 검사를 통과한 상태)
     */
    @Transactional
    public DrawCourseCreateResponse createDrawCourse(Long memberId, DrawCourseCreateRequest request) {
        Course course = saveCourse(memberId, request, SourceType.DRAW, 0);
        saveTags(course, request);
        return DrawCourseCreateResponse.from(course);
    }

    /**
     * 트랙 등록과 그리기 등록이 같이 쓰는 코스 저장
     * 호출하는 쪽의 트랜잭션 안에서 실행됨
     *
     * @param sourceType 코스를 만든 방식
     * @param completionCount 처음 저장할 완주 수
     */
    private Course saveCourse(Long memberId, CourseFormRequest request, SourceType sourceType, int completionCount) {

        // 1. 사진/썸네일 키가 정해진 폴더로 시작하는지
        validateImageKeys(request);

        // 2. 좌표 목록 -> 선(LineString)
        LineString path = GeometryUtils.toLineString(request.path());

        // 3. 프론트가 보낸 거리와 실제 경로 길이가 맞는지
        validateDistance(path, request.distanceM());

        // 4. 경로가 지나는 자치구 (최대 2개, 첫 번째가 대표)
        List<Location> locations = findLocations(path);

        // 5. 코스를 만든 회원
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new NotFoundException("MEMBER_NOT_FOUND"));

        // 6. 코스 저장
        Course course = Course.builder()
                .member(member)
                .location(locations.get(0)) // 대표 자치구
                .location2(locations.size() > 1 ? locations.get(1) : null)  // 두 번째 구, 없으면 비움
                .name(request.courseName())
                .description(request.description())
                .photoUrl(imageUrlResolver.toUrl(request.photoKey())) // 키 -> 화면에서 쓸 주소 (없으면 null)
                .thumbnailUrl(imageUrlResolver.toUrl(request.thumbnailKey()))
                .sourceType(sourceType)
                .courseType(request.courseType())
                .distanceMeters(request.distanceM())   // 노션: 통과하면 프론트 거리를 그대로 저장
                .path(path)
                .startPoint(GeometryUtils.toPoint(request.path().getFirst()))   // 첫 좌표 = 출발점
                .endPoint(GeometryUtils.toPoint(request.path().getLast()))
                .completionCount(completionCount)
                .build();
        return courseRepository.save(course);
    }

    /**
     * 유사 코스 조회: 새 코스를 등록하기 전에 같은 코스가 이미 있는지 확인
     * 있으면 프론트가 이 코스와 같은 코스인가요? 하고 사용자에게 물어봄
     * - 같은 코스 선택 → 완주 기록 API로 기록만 저장
     * - 새 코스 선택 → 비슷해도 트랙 등록 허용
     *
     * 조회만 하므로 클래스의 읽기 전용(readOnly) 설정을 그대로 사용
     *
     * @param request 내가 뛴 경로 (이미 @Valid로 좌표 개수/범위 검사 통과)
     * @return 가장 비슷한 코스 1개, 없으면 similarCourse가 null인 응답
     */
    public CourseSimilarResponse findSimilarCourse(CourseSimilarRequest request){
        // 1. 판정은 CourseMatchService에게 맡김 -> 같은 코스가 있으면 번호(courseId)와 비율 2개를 받음
        Optional<CourseOverlap> similar = courseMatchService.findSimilarCourse(request.path());

        // 2. 같은 코스가 없으면 없다는 응답을 바로 돌려줌
        if (similar.isEmpty()) {
            return CourseSimilarResponse.empty();
        }

        // 3. 번호로 코스를 찾음 (이름·자치구·거리가 판정 결과에는 없기 때문)
        //    판정 쿼리가 삭제된 코스는 이미 걸러서, 여기서 못 찾는 경우는 거의 없지만 안전하게 404 처리
        CourseOverlap overlap = similar.get();
        Course course = courseRepository.findByIdAndDeletedAtIsNull(overlap.getCourseId())
                .orElseThrow(() -> new NotFoundException("COURSE_NOT_FOUND"));

        // 4. 코스 정보 + 비율을 합쳐서 찾았다는 응답으로 돌려줌
        return CourseSimilarResponse.of(course, overlap);
    }

    /**
     * 기존 코스 완주 기록: 유사 코스 조회 후 사용자가 "같은 코스" 옵션을 선택했을 때
     * 새 코스를 만들지 않고, 그 코스에 완주 기록 1개를 저장하고 완주 수를 +1
     * 중간에 하나라도 실패하면 @Transactional에 의해 저장한 것까지 전부 취소
     *
     * @param memberId 뛴 회원 (로그인한 회원, 컨트롤러에서 @AuthenticationPrincipal 로 받는다)
     * @param courseId 완주했다고 고른 코스 (주소의 {courseId})
     * @param request 뛴 경로/시각/운동 시간 (이미 @Valid 검사 통과)
     */
    @Transactional
    public CourseRecordCreateResponse createCourseRecord(Long memberId, Long courseId, CourseRecordCreateRequest request) {

        // 1. 코스가 있는지 (없거나 삭제된 코스면 404) -> 삭제된 코스에 완주 기록이 쌓이지 않게
        Course course = courseRepository.findByIdAndDeletedAtIsNull(courseId)
                .orElseThrow(() -> new NotFoundException("COURSE_NOT_FOUND"));

        // 2. 종료 시각이 시작 시각보다 뒤인지 (트랙 등록과 같은 검사)
        validateRunTime(request.startedAt(), request.endedAt());

        // 3. 거리는 프론트 값을 받지 않고 서버가 경로로 직접 잼
        LineString path = GeometryUtils.toLineString(request.path());
        double serverLength = courseRepository.calculateLengthMeters(path.toText());
        if (serverLength < MIN_RUN_DISTANCE_M) {
            throw new BadRequestException("RUN_TOO_SHORT");
        }

        // 4. 서버가 완주를 다시 판정 (코스 80% 이상 지남 + 거리 80% 이상)
        // 프론트가 같은 코스라고 보내도 그대로 믿지 않음 -> 조작된 요청으로 아무 코스에나 기록을 넣는 것을 막음
        if (!courseMatchService.isCompleted(courseId, request.path())) {
            throw new BadRequestException("NOT_SAME_COURSE");
        }

        // 5. 뛴 회원
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new NotFoundException("MEMBER_NOT_FOUND"));

        // 6. 완주 기록 저장 (판정을 통과했으므로 COMPLETED)
        int distanceM = (int) Math.round(serverLength); // 소수점 거리 -> 정수 m
        RunningRecord record = runningRecordRepository.save(RunningRecord.builder()
                .member(member)
                .course(course)
                .startedAt(request.startedAt())
                .endedAt(request.endedAt())
                .elapsedSeconds(request.elapsedSec())
                .distanceMeters(distanceM)
                .averagePaceSeconds(calculatePaceSeconds(request.elapsedSec(), distanceM))
                .completionStatus(CompletionStatus.COMPLETED)
                .build());

        // 7. 완주 수 +1 (DB가 한 번에 더해서 동시에 완주해도 안전) -> +1 된 최신 값을 다시 읽음
        courseRepository.increaseCompletionCount(courseId);
        int completionCount = courseRepository.findCompletionCount(courseId);

        // 8. 저장된 기록 + 최신 완주 수를 응답으로
        return CourseRecordCreateResponse.of(record, completionCount);
    }

    /**
     * 썸네일 키는 필수라 항상 검사하고, 사진 키는 보냈을 때만 검사
     * ImageKeyValidator가 확인하는 것: 용도 폴더 형식인지({폴더}/{uuid}.{확장자}), S3에 실제로 올라갔는지, 크기/형식이 맞는지
     */
    private void validateImageKeys(CourseFormRequest request) {
        // 썸네일: course/thumb/{uuid}.png 형식이어야 함
        imageKeyValidator.validate(ImagePurpose.COURSE_THUMBNAIL, request.thumbnailKey());
        // 사진: 골랐을 때만 course/{uuid}.jpg 형식인지 확인
        if (request.photoKey() != null) {
            imageKeyValidator.validate(ImagePurpose.COURSE, request.photoKey());
        }
    }

    /**
     * 노션 규칙: 서버가 잰 길이가 distanceM의 90% 이상이고 101% 이하이면 통과
     * - 90%: 프론트가 점을 줄이면 경로가 살짝 곧게 펴져서 서버 값이 조금 짧게 나오는 것을 허용
     * - 101%: 서버(PostGIS) 계산이 프론트(하버사인)보다 0.1~0.3% 길게 나오는 오차를 허용
     * (처음 노션 규칙은 100% 이하였으나, 정상 요청이 거절돼서 101%로 완화)
     */
    private void validateDistance(LineString path, int distanceM) {
        // path.toText() = "LINESTRING (126.99 37.51, ...)" 처럼 글자로 바꿔서 DB에 넘김
        double serverLength = courseRepository.calculateLengthMeters(path.toText());
        if (serverLength < distanceM * MIN_DISTANCE_RATIO || serverLength > distanceM * MAX_DISTANCE_RATIO) {
            throw new BadRequestException("COURSE_DISTANCE_MISMATCH");
        }
    }

    /**
     * 경로가 서울 어느 구도 지나지 않으면 저장할 수 없음
     * Course의 대표 자치구(location)가 필수(NOT NULL)이기 때문
     */
    private List<Location> findLocations(LineString path) {
        List<Location> locations =
                locationRepository.findTop2ByPathOrderByOverlapDesc(path.toText());
        if (locations.isEmpty()) {
            throw new BadRequestException("COURSE_LOCATION_NOT_FOUND");
        }
        return locations;
    }

    /**
     * 태그 3종(ID로 받음) + 기타 태그(글자로 받음)를 코스에 연결
     * 선택 항목이라 보낸 것만 연결
     */
    private void saveTags(Course course, CourseFormRequest request) {
        linkTagById(course, request.terrainTagId(), TagCategory.TERRAIN);
        linkTagById(course, request.surfaceTagId(), TagCategory.SURFACE);
        linkTagById(course, request.restroomTagId(), TagCategory.RESTROOM);
        linkEtcTag(course, request.etcTag());
    }

    /**
     * 코스를 만들면서 뛴 기록을 "완주"로 저장
     * 코스 경로 = 뛴 경로라서 완주 판정 없이 바로 COMPLETED로 둠
     * 거리는 검증을 통과한 프론트 거리(distanceM)를 그대로 사용 (코스 거리와 같은 값)
     */
    private RunningRecord saveFirstRecord(Member member, Course course, CourseCreateRequest request) {
        // 종료 시각이 시작 시각보다 앞이면 잘못된 요청
        validateRunTime(request.startedAt(), request.endedAt());

        RunningRecord record = RunningRecord.builder()
                .member(member)
                .course(course)
                .startedAt(request.startedAt())
                .endedAt(request.endedAt())
                .elapsedSeconds(request.elapsedSec())
                .distanceMeters(request.distanceM())
                .averagePaceSeconds(calculatePaceSeconds(request.elapsedSec(), request.distanceM()))
                .completionStatus(CompletionStatus.COMPLETED)
                .build();
        return runningRecordRepository.save(record);
    }

    /**
     * 종료 시각이 시작 시각보다 앞이면 잘못된 요청
     * 트랙 등록(첫 기록)과 기존 코스 완주 기록이 같이 사용
     */
    private void validateRunTime(OffsetDateTime startedAt, OffsetDateTime endedAt) {
        if (endedAt.isBefore(startedAt)) {
            throw new BadRequestException("INVALID_RUN_TIME");
        }
    }

    /**
     * 평균 페이스 (초/km) = 운동 시간 (초) / 거리(km)
     * distanceM은 이미 1000 이상으로 검증돼서 0으로 나눌 일은 없음
     */
    private int calculatePaceSeconds(int elapsedSec, int distanceM) {
        return (int) Math.round(elapsedSec * 1000.0 / distanceM);
    }

    /**
     * 태그 ID로 찾아서 연결
     * 지형 칸에 노면 태그 ID를 보내는 실수도 막음
     */
    private void linkTagById(Course course, Long tagId, TagCategory expectedCategory) {
        if (tagId == null) {
            return;
        }
        Tag tag = tagRepository.findById(tagId)
                .orElseThrow(() -> new NotFoundException("TAG_NOT_FOUND"));
        if (tag.getCategory() != expectedCategory) {
            throw new BadRequestException("INVALID_TAG_CATEGORY");
        }
        courseTagRepository.save(CourseTag.builder().course(course).tag(tag).build());
    }

    /**
     * 기타 태그는 사용자가 직접 쓴 글자이기 때문에
     * 같은 글자의 기타 태그가 이미 있으면 재사용하고 없으면 새로 만듦
     */
    private void linkEtcTag(Course course, String etcTag) {
        if (etcTag == null || etcTag.isBlank()) {
            return;
        }
        String name = etcTag.strip();
        Tag tag = tagRepository.findByNameAndCategory(name, TagCategory.ETC)
                .orElseGet(() -> tagRepository.save(
                        Tag.builder().name(name).category(TagCategory.ETC).build()
                ));
        courseTagRepository.save(CourseTag.builder().course(course).tag(tag).build());
    }
}
