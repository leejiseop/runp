package com.runb.api.modules.crew.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.ConflictException;
import com.runb.api.exception.ForbiddenException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.global.util.GeometryUtils;
import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.course.repository.CourseRepository;
import com.runb.api.modules.crew.dto.CrewCreateRequest;
import com.runb.api.modules.crew.dto.CrewCreateResponse;
import com.runb.api.modules.crew.dto.CrewListResponse;
import com.runb.api.modules.crew.dto.CrewSort;
import com.runb.api.modules.crew.dto.CrewSummaryResponse;
import com.runb.api.modules.crew.dto.CrewWaitingRoomResponse;
import com.runb.api.modules.crew.entity.Crew;
import com.runb.api.modules.crew.entity.CrewParticipant;
import com.runb.api.modules.crew.repository.CrewParticipantRepository;
import com.runb.api.modules.crew.repository.CrewRepository;
import com.runb.api.modules.crew.repository.CrewSummary;
import com.runb.api.modules.crew.repository.CrewWaitingParticipant;
import com.runb.api.modules.mannerscore.entity.Mannerscore;
import com.runb.api.modules.mannerscore.repository.MannerscoreRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 모임 개설, 모임 목록 조회, 모임 대기화면 조회, 참가확정시간 변경
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CrewService {

    // 모임 출발 시간은 서울 시간 기준으로 받는다
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final int START_TIME_UNIT_MINUTES = 5;
    // 자체 인원 상한. 인원 상한 = max(기본 4명, 규칙 상한) 인데 규칙 상한 데이터가 생기기 전까지는 4명
    private static final int DEFAULT_MAX_PARTICIPANTS = 4;
    // 동일 코스·동일 출발 시간에 개설할 수 있는 최대 모임 수
    private static final int MAX_CREWS_PER_COURSE_AND_TIME = 3;
    private static final int DEFAULT_CONFIRM_MINUTES = 30;
    private static final int CONFIRM_MINUTES_UNIT = 5;
    // 출발 이 시간(분) 전부터는 참가확정시간을 바꿀 수 없다
    private static final int CONFIRM_CHANGE_CLOSE_MINUTES = 5;
    // 모임 목록 검색어 길이 (노션: 2~30자)
    private static final int MIN_KEYWORD_LENGTH = 2;
    private static final int MAX_KEYWORD_LENGTH = 30;
    // 모임 목록 한 페이지 최대 개수
    private static final int MAX_PAGE_SIZE = 20;
    // 참가 중인 모임(myCrews)은 출발 뒤에도 이 시간 동안 보여준다 (모임 러닝 시작 마감 = 출발 + 4시간, RunningRecordService 와 같은 기준)
    private static final Duration MY_CREW_VISIBLE_AFTER_START = Duration.ofHours(4);

    private final CrewRepository crewRepository;
    private final CrewParticipantRepository crewParticipantRepository;
    private final CourseRepository courseRepository;
    private final MemberRepository memberRepository;
    private final MannerscoreRepository mannerscoreRepository;
    private final CrewNicknameGenerator crewNicknameGenerator;
    private final OngoingCrewChecker ongoingCrewChecker;
    private final Clock clock;

    /**
     * 모임 목록 조회
     * 1. 파라미터 검사 (검색어 2~30자, page, size)
     * 2. courseId 가 있으면 코스가 있는지 확인 (없으면 404)
     * 3. 조회 시작 시각 = max(현재 시각, startAfter, date 의 0시) -> 이미 출발한 모임은 빠진다
     *    date 가 있으면 다음 날 0시 전까지만
     *    참가확정시간(출발 confirmMinute 분 전)이 지난 모임도 출발 전까지는 보여준다 (모집 상태 CLOSED)
     * 4. DB에서 조건에 맞는 모임을 정렬 기준대로 한 페이지만 가져와서 응답 모양으로 바꿈 (내가 참가 중인 모임은 빠짐)
     *    거리순(DISTANCE)이면 내 위치(latitude·longitude)에서 모임 출발지까지 거리로 정렬하고 거리도 함께 돌려줌
     * 5. 첫 페이지(page=0)이고 로그인했으면 참가 중인 모임(myCrews)을 필터와 상관없이 함께 돌려줌
     *    이미 출발한 모임도 출발 + 4시간까지는 넣는다 (대기화면으로 돌아가 모임 러닝을 시작할 수 있게, 모집 상태는 CLOSED)
     *
     * @param memberId    로그인한 회원 (차단 여부·참가 여부·참가 중인 모임 계산용, 비로그인이면 null)
     * @param includeFull false 면 참가할 수 없는 모임(정원 참 FULL, 참가 확정 시간 지남 CLOSED) 제외
     * @param latitude    내 위치 위도 (거리순일 때 필수)
     * @param longitude   내 위치 경도 (거리순일 때 필수)
     */
    public CrewListResponse getCrews(Long memberId, Long courseId, String locationCode, String keyword,
                                     LocalDate date, LocalDateTime startAfter, CrewSort sort,
                                     boolean includeFull, int page, int size, Double latitude, Double longitude) {
        String trimmedKeyword = keyword == null ? "" : keyword.strip();
        if (!trimmedKeyword.isEmpty()
                && (trimmedKeyword.length() < MIN_KEYWORD_LENGTH || trimmedKeyword.length() > MAX_KEYWORD_LENGTH)) {
            throw new BadRequestException("검색어는 " + MIN_KEYWORD_LENGTH + "~" + MAX_KEYWORD_LENGTH + "자로 입력해야 합니다.");
        }
        if (page < 0) {
            throw new BadRequestException("페이지 번호는 0 이상이어야 합니다.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException("페이지 크기는 1~" + MAX_PAGE_SIZE + " 사이여야 합니다.");
        }
        if (sort == CrewSort.DISTANCE) {
            validatePosition(latitude, longitude);
        }
        if (courseId != null && !courseRepository.existsByIdAndDeletedAtIsNull(courseId)) {
            throw new NotFoundException("코스를 찾을 수 없습니다.");
        }

        OffsetDateTime now = OffsetDateTime.now(clock).atZoneSameInstant(SEOUL).toOffsetDateTime();
        OffsetDateTime startFrom = now;
        if (startAfter != null) {
            startFrom = latest(startFrom, startAfter.atZone(SEOUL).toOffsetDateTime());
        }
        OffsetDateTime startTo = null;
        if (date != null) {
            startFrom = latest(startFrom, date.atStartOfDay(SEOUL).toOffsetDateTime());
            startTo = date.plusDays(1).atStartOfDay(SEOUL).toOffsetDateTime();
        }

        String code = locationCode == null ? "" : locationCode.strip();
        Pageable pageable = PageRequest.of(page, size, sort.toSort());

        Page<CrewSummary> summaries = sort == CrewSort.DISTANCE
                ? crewRepository.searchCrewsByDistance(memberId, courseId, code, trimmedKeyword, now, startFrom, startTo,
                        includeFull, latitude, longitude, pageable)
                : crewRepository.searchCrews(memberId, courseId, code, trimmedKeyword, now, startFrom, startTo,
                        includeFull, pageable);

        // 참가 중인 모임은 일반 목록에서 빠지고, 첫 페이지에만 필터와 상관없이 따로 준다 (비로그인이면 없음)
        List<CrewSummaryResponse> myCrews = (page == 0 && memberId != null)
                ? crewRepository.findMyActiveCrews(memberId, now.minus(MY_CREW_VISIBLE_AFTER_START)).stream()
                        .map(crew -> CrewSummaryResponse.from(crew, now))
                        .toList()
                : List.of();
        return CrewListResponse.from(summaries.map(crew -> CrewSummaryResponse.from(crew, now)), myCrews);
    }

    // 거리순은 내 위치가 있어야 계산할 수 있다. 위도 -90~90, 경도 -180~180
    private void validatePosition(Double latitude, Double longitude) {
        if (latitude == null || longitude == null) {
            throw new BadRequestException("거리순 정렬에는 내 위치(latitude, longitude)가 필요합니다.");
        }
        if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
            throw new BadRequestException("위치 좌표가 올바르지 않습니다.");
        }
    }

    /**
     * 모임 대기화면 조회
     * 1. 삭제되지 않은 모임을 코스와 함께 가져옴 (없으면 404)
     * 2. 참가 취소하지 않은 참가자를 참여한 순서대로, 내가 차단했는지·매너점수와 함께 가져옴
     * 3. 그 안에 내가 없으면 참가자가 아니므로 403
     * 회원 정보는 내보내지 않고 모임 랜덤 닉네임과 방장·본인·차단 여부·매너점수만 응답한다
     */
    public CrewWaitingRoomResponse getWaitingRoom(Long crewId, Long memberId) {
        Crew crew = crewRepository.findActiveWithCourse(crewId)
                .orElseThrow(() -> new NotFoundException("CREW_NOT_FOUND"));

        List<CrewWaitingParticipant> participants = crewParticipantRepository.findWaitingParticipants(crewId, memberId);
        boolean joined = participants.stream().anyMatch(p -> p.memberId().equals(memberId));
        if (!joined) {
            throw new ForbiddenException("NOT_CREW_PARTICIPANT");
        }

        return CrewWaitingRoomResponse.of(OffsetDateTime.now(clock), crew, participants, memberId);
    }

    /**
     * 참가확정시간 변경 (방장만)
     * 404 CREW_NOT_FOUND -> 403 NOT_CREW_PARTICIPANT -> 403 NOT_CREW_HOST -> 409 CREW_ALREADY_STARTED
     * -> 409 CONFIRM_CHANGE_CLOSED -> 400 (5분 단위가 아님)
     * - 출발 5분 전부터는 바꿀 수 없다. 참가확정시간이 이미 지났어도 그 전이면 바꿀 수 있다
     *   (참가가 어려워진 사람이 나갈 수 있게 줄여서 매너점수 패널티를 구제)
     * - 모임 행을 잠가 참가·나가기 요청과 동시에 와도 한쪽이 끝난 뒤의 마감 시각으로 처리된다
     * 응답은 대기화면 조회와 같은 모양 (바뀐 confirmDeadline 반영)
     */
    @Transactional
    public CrewWaitingRoomResponse changeConfirmMinutes(Long crewId, Long memberId, Integer confirmMinutes) {
        Crew crew = crewRepository.findActiveByIdForUpdate(crewId)
                .orElseThrow(() -> new NotFoundException("CREW_NOT_FOUND"));

        List<CrewWaitingParticipant> participants = crewParticipantRepository.findWaitingParticipants(crewId, memberId);
        CrewWaitingParticipant me = participants.stream()
                .filter(p -> p.memberId().equals(memberId))
                .findFirst()
                .orElseThrow(() -> new ForbiddenException("NOT_CREW_PARTICIPANT"));
        if (!Boolean.TRUE.equals(me.isHost())) {
            throw new ForbiddenException("NOT_CREW_HOST");
        }

        OffsetDateTime now = OffsetDateTime.now(clock);
        if (!now.isBefore(crew.getStartAt())) {
            throw new ConflictException("CREW_ALREADY_STARTED");
        }
        if (!now.isBefore(crew.getStartAt().minusMinutes(CONFIRM_CHANGE_CLOSE_MINUTES))) {
            throw new ConflictException("CONFIRM_CHANGE_CLOSED");
        }

        crew.changeConfirmMinute(resolveConfirmMinutes(confirmMinutes));
        return CrewWaitingRoomResponse.of(now, crew, participants, memberId);
    }

    private static OffsetDateTime latest(OffsetDateTime a, OffsetDateTime b) {
        return a.isAfter(b) ? a : b;
    }

    /**
     * 모임을 저장하고 요청자를 방장이자 첫 참가자로 등록한다
     * 코스 행에 잠금을 건 상태에서 "모임 수 확인 -> 저장"을 해서 동시 요청에도 3개를 넘지 않는다
     * 방장도 참가자라서 모임 참가와 같은 "모임은 한 번에 하나만" 규칙을 지켜야 한다 (회원 행을 잠가 참가 요청과 동시에 와도 지킴)
     */
    @Transactional
    public CrewCreateResponse createCrew(Long memberId, CrewCreateRequest request) {

        /* 값 검사와 변환 */
        OffsetDateTime startAt = toStartAt(request.crewDate());
        int maxParticipants = resolveMaxParticipants(request.maxParticipants());
        Integer goalPaceSeconds = toPaceSeconds(request.goalPace());
        int confirmMinutes = resolveConfirmMinutes(request.confirmMinutes());

        /* 코스잠금, 회원잠금, 매너점수 검사 (잠금 순서는 모임 참가와 같이 코스·모임 -> 회원) */
        Course course = courseRepository.findByIdForUpdate(request.courseId())
                .orElseThrow(() -> new NotFoundException("코스를 찾을 수 없습니다."));
        Member member = memberRepository.findByIdForUpdate(memberId)
                .orElseThrow(() -> new NotFoundException("회원을 찾을 수 없습니다."));
        validateMannerLimit(memberId, request.mannerLimit());

        /* 같은 시간 모임 3개 제한 */
        if (crewRepository.countByCourse_IdAndStartAtAndDeletedAtIsNull(course.getId(), startAt) >= MAX_CREWS_PER_COURSE_AND_TIME) {
            throw new ConflictException("같은 코스·같은 출발 시간에는 모임을 " + MAX_CREWS_PER_COURSE_AND_TIME + "개까지 개설할 수 있습니다.");
        }

        /* 모임은 한 번에 하나만: 참가 중인 모임을 완주했거나 그 모임의 약속 + 4시간이 지나야 개설할 수 있다 */
        if (ongoingCrewChecker.hasOngoingCrew(memberId)) {
            throw new ConflictException("참가 중인 모임을 완주하거나 그 모임의 약속 시간에서 4시간이 지나야 모임을 개설할 수 있습니다.");
        }

        List<String> nicknameList = crewNicknameGenerator.generate(maxParticipants);

        /*저장하고 응답 만들기*/
        Crew crew = crewRepository.save(Crew.builder()
                .course(course)
                // 모임 이름은 사용자가 정하지 않고 코스 이름을 그대로 쓴다 (요청의 crewName 은 쓰지 않음)
                .name(course.getName())
                .startAt(startAt)
                .mannerscoreLimit(request.mannerLimit())
                .goalPaceSeconds(goalPaceSeconds)
                .maxParticipants(maxParticipants)
                .nicknameList(nicknameList)
                .confirmMinute(confirmMinutes)
                // 출발지·도착지는 프론트에서 코스 위의 위치로 골라 보낸 값을 그대로 저장한다
                .startPoint(GeometryUtils.toPoint(request.startPoint()))
                .endPoint(GeometryUtils.toPoint(request.endPoint()))
                .build());

        crewParticipantRepository.save(CrewParticipant.builder()
                .crew(crew)
                .member(member)
                .isHost(true)
                .randomNickname(nicknameList.getFirst())
                .joinedAt(OffsetDateTime.now(SEOUL))
                .build());

        return new CrewCreateResponse(
                crew.getId(),
                course.getId(),
                crew.getName(),
                crew.getStartAt().atZoneSameInstant(SEOUL).toLocalDateTime(),
                crew.getMannerscoreLimit(),
                crew.getMaxParticipants(),
                1,
                request.goalPace(),
                nicknameList
        );
    }

    // 5분 단위(초 없음)이고 현재 시각 이후인지 확인한 뒤 서울 시간으로 바꾼다
    private OffsetDateTime toStartAt(LocalDateTime crewDate) {
        if (crewDate.getMinute() % START_TIME_UNIT_MINUTES != 0 || crewDate.getSecond() != 0 || crewDate.getNano() != 0) {
            throw new BadRequestException("모임 출발 시간은 " + START_TIME_UNIT_MINUTES + "분 단위로 설정할 수 있습니다.");
        }
        OffsetDateTime startAt = crewDate.atZone(SEOUL).toOffsetDateTime();
        if (!startAt.isAfter(OffsetDateTime.now(SEOUL))) {
            throw new BadRequestException("모임 출발 시간은 현재 시각 이후여야 합니다.");
        }
        return startAt;
    }

    private int resolveMaxParticipants(Integer maxParticipants) {
        if (maxParticipants == null) {
            return DEFAULT_MAX_PARTICIPANTS;
        }
        if (maxParticipants > DEFAULT_MAX_PARTICIPANTS) {
            throw new BadRequestException("최대 인원은 " + DEFAULT_MAX_PARTICIPANTS + "명까지 설정할 수 있습니다.");
        }
        return maxParticipants;
    }

    // "05:30" -> 330(초). 형식은 요청 DTO 에서 이미 검사했다
    private Integer toPaceSeconds(String goalPace) {
        if (goalPace == null) {
            return null;
        }
        String[] parts = goalPace.split(":");
        int seconds = Integer.parseInt(parts[0]) * 60 + Integer.parseInt(parts[1]);
        if (seconds == 0) {
            throw new BadRequestException("목표 페이스는 0보다 커야 합니다.");
        }
        return seconds;
    }

    // 최소 5분·최대 30분은 요청 DTO 에서 이미 검사했다 (개설·변경 공통)
    private int resolveConfirmMinutes(Integer confirmMinutes) {
        if (confirmMinutes == null) {
            return DEFAULT_CONFIRM_MINUTES;
        }
        if (confirmMinutes % CONFIRM_MINUTES_UNIT != 0) {
            throw new BadRequestException("참가확정시간은 " + CONFIRM_MINUTES_UNIT + "분 단위로 설정할 수 있습니다.");
        }
        return confirmMinutes;
    }

    // 매너점수 제한은 개설자 본인의 매너점수보다 높게 설정할 수 없다
    // 매너점수는 회원가입 때 기본 100점으로 만들어지므로, 없으면 기본 점수로 본다
    private void validateMannerLimit(Long memberId, Integer mannerLimit) {
        if (mannerLimit == null) {
            return;
        }
        int myScore = mannerscoreRepository.findByMemberId(memberId)
                .map(Mannerscore::getScore)
                .orElse(Mannerscore.BASE_SCORE);
        if (mannerLimit > myScore) {
            throw new BadRequestException("매너점수 제한은 본인 매너점수(" + myScore + ")보다 높게 설정할 수 없습니다.");
        }
    }
}
