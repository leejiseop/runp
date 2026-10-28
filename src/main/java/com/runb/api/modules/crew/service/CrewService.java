package com.runb.api.modules.crew.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.ConflictException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.global.util.GeometryUtils;
import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.course.repository.CourseRepository;
import com.runb.api.modules.crew.dto.CrewCreateRequest;
import com.runb.api.modules.crew.dto.CrewCreateResponse;
import com.runb.api.modules.crew.entity.Crew;
import com.runb.api.modules.crew.entity.CrewParticipant;
import com.runb.api.modules.crew.repository.CrewParticipantRepository;
import com.runb.api.modules.crew.repository.CrewRepository;
import com.runb.api.modules.mannerscore.entity.Mannerscore;
import com.runb.api.modules.mannerscore.repository.MannerscoreRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 모임 개설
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

    private final CrewRepository crewRepository;
    private final CrewParticipantRepository crewParticipantRepository;
    private final CourseRepository courseRepository;
    private final MemberRepository memberRepository;
    private final MannerscoreRepository mannerscoreRepository;
    private final CrewNicknameGenerator crewNicknameGenerator;

    /**
     * 모임을 저장하고 요청자를 방장이자 첫 참가자로 등록한다
     * 코스 행에 잠금을 건 상태에서 "모임 수 확인 -> 저장"을 해서 동시 요청에도 3개를 넘지 않는다
     */
    @Transactional
    public CrewCreateResponse createCrew(Long memberId, CrewCreateRequest request) {

        /* 값 검사와 변환 */
        OffsetDateTime startAt = toStartAt(request.crewDate());
        int maxParticipants = resolveMaxParticipants(request.maxParticipants());
        Integer goalPaceSeconds = toPaceSeconds(request.goalPace());
        int confirmMinutes = resolveConfirmMinutes(request.confirmMinutes());

        /* 코스잠금, 회원, 매너점수 검사 */
        Course course = courseRepository.findByIdForUpdate(request.courseId())
                .orElseThrow(() -> new NotFoundException("코스를 찾을 수 없습니다."));
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new NotFoundException("회원을 찾을 수 없습니다."));
        validateMannerLimit(memberId, request.mannerLimit());

        /* 같은 시간 모임 3개 제한 */
        if (crewRepository.countByCourse_IdAndStartAtAndDeletedAtIsNull(course.getId(), startAt) >= MAX_CREWS_PER_COURSE_AND_TIME) {
            throw new ConflictException("같은 코스·같은 출발 시간에는 모임을 " + MAX_CREWS_PER_COURSE_AND_TIME + "개까지 개설할 수 있습니다.");
        }

        List<String> nicknameList = crewNicknameGenerator.generate(maxParticipants);

        /*저장하고 응답 만들기*/
        Crew crew = crewRepository.save(Crew.builder()
                .course(course)
                .name(request.crewName())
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

    // 최소 5분은 요청 DTO 에서 이미 검사했다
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
