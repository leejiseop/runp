package com.runb.api.modules.running.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.runb.api.exception.ForbiddenException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.course.service.CourseMatchService;
import com.runb.api.modules.crew.repository.CrewParticipantRepository;
import com.runb.api.modules.running.dto.RunningCourseAreaResponse;
import com.runb.api.modules.running.repository.CrewSchedule;
import com.runb.api.modules.running.repository.RunningCrewScheduleRepository;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RunningCourseAreaServiceTest {

    private static final Long CREW_ID = 102L;
    private static final Long MEMBER_ID = 101L;
    // 바깥 사각형 + 안쪽 구멍 하나 (순환 코스 띠 모양)
    private static final String RING_WKT = "POLYGON((127.0 37.0, 127.1 37.0, 127.1 37.1, 127.0 37.1, 127.0 37.0),"
            + "(127.04 37.04, 127.06 37.04, 127.06 37.06, 127.04 37.06, 127.04 37.04))";

    @Mock
    private RunningCrewScheduleRepository runningCrewScheduleRepository;
    @Mock
    private CrewParticipantRepository crewParticipantRepository;
    @InjectMocks
    private RunningCourseAreaService service;

    @Test
    @DisplayName("띠 폭은 완주 판정(CourseMatchService.BUFFER_M)과 같은 값이다")
    void bufferMatchesCourseMatchService() throws Exception {
        Field field = CourseMatchService.class.getDeclaredField("BUFFER_M");
        field.setAccessible(true);

        assertThat(RunningCourseAreaService.BUFFER_METERS).isEqualTo(field.getDouble(null));
    }

    @Test
    @DisplayName("참가자면 띠 다각형을 위도·경도로 바꿔 준다 (구멍 포함, 판정과 같은 폭으로 조회)")
    void success() {
        givenSchedule(null);
        given(crewParticipantRepository.existsById_CrewIdAndId_MemberIdAndCanceledAtIsNull(CREW_ID, MEMBER_ID))
                .willReturn(true);
        given(runningCrewScheduleRepository.findCourseAreaWkt(CREW_ID, RunningCourseAreaService.BUFFER_METERS,
                RunningCourseAreaService.SIMPLIFY_TOLERANCE_DEGREES)).willReturn(Optional.of(RING_WKT));

        RunningCourseAreaResponse response = service.getCourseArea(CREW_ID, MEMBER_ID);

        assertThat(response.bufferMeters()).isEqualTo(15);
        assertThat(response.areas()).hasSize(1);
        RunningCourseAreaResponse.Area area = response.areas().getFirst();
        assertThat(area.outer()).hasSize(5);
        assertThat(area.outer().getFirst().latitude()).isEqualTo(37.0);
        assertThat(area.outer().getFirst().longitude()).isEqualTo(127.0);
        assertThat(area.holes()).hasSize(1);
        assertThat(area.holes().getFirst().get(1).longitude()).isEqualTo(127.06);
    }

    @Test
    @DisplayName("삭제된 모임이면 404, 범위는 조회하지 않는다")
    void deletedCrew_notFound() {
        givenSchedule(Instant.parse("2026-11-01T02:00:00Z"));

        assertThatThrownBy(() -> service.getCourseArea(CREW_ID, MEMBER_ID))
                .isInstanceOf(NotFoundException.class);
        verify(runningCrewScheduleRepository, never()).findCourseAreaWkt(anyLong(), anyDouble(), anyDouble());
    }

    @Test
    @DisplayName("참가자가 아니면 403, 범위는 조회하지 않는다")
    void notParticipant_forbidden() {
        givenSchedule(null);
        given(crewParticipantRepository.existsById_CrewIdAndId_MemberIdAndCanceledAtIsNull(CREW_ID, MEMBER_ID))
                .willReturn(false);

        assertThatThrownBy(() -> service.getCourseArea(CREW_ID, MEMBER_ID))
                .isInstanceOf(ForbiddenException.class);
        verify(runningCrewScheduleRepository, never()).findCourseAreaWkt(anyLong(), anyDouble(), anyDouble());
    }

    @Test
    @DisplayName("코스가 삭제됐으면 404 COURSE_NOT_FOUND")
    void deletedCourse_notFound() {
        givenSchedule(null);
        given(crewParticipantRepository.existsById_CrewIdAndId_MemberIdAndCanceledAtIsNull(CREW_ID, MEMBER_ID))
                .willReturn(true);
        given(runningCrewScheduleRepository.findCourseAreaWkt(anyLong(), anyDouble(), anyDouble()))
                .willReturn(Optional.empty());

        assertThatThrownBy(() -> service.getCourseArea(CREW_ID, MEMBER_ID))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("COURSE_NOT_FOUND");
    }

    private void givenSchedule(Instant deletedAt) {
        CrewSchedule schedule = new CrewSchedule() {
            public Long getCourseId() { return 7L; }
            public Instant getStartAt() { return Instant.parse("2026-11-01T22:00:00Z"); }
            public Double getStartLatitude() { return 37.0; }
            public Double getStartLongitude() { return 127.0; }
            public Double getEndLatitude() { return 37.1; }
            public Double getEndLongitude() { return 127.1; }
            public Instant getDeletedAt() { return deletedAt; }
        };
        given(runningCrewScheduleRepository.findSchedule(CREW_ID)).willReturn(Optional.of(schedule));
    }
}
