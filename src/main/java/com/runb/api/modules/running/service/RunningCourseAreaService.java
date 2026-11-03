package com.runb.api.modules.running.service;

import com.runb.api.exception.ForbiddenException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.global.dto.CoordinateResponse;
import com.runb.api.modules.crew.repository.CrewParticipantRepository;
import com.runb.api.modules.running.dto.RunningCourseAreaResponse;
import com.runb.api.modules.running.repository.RunningCrewScheduleRepository;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKTReader;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 모임 러닝 완주 판정 범위: 코스 선 주변 띠를 지도에 그릴 수 있게 좌표로 준다
 * 판정은 CourseMatchService 가 하고, 여기는 같은 폭의 띠를 보여주기만 한다
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RunningCourseAreaService {

    // 코스 선에서 한쪽으로 넓히는 거리(m). CourseMatchService.BUFFER_M 과 같은 값이어야 한다
    // (그쪽 상수가 private 이라 가져올 수 없어서, 값이 같은지는 RunningCourseAreaServiceTest 가 확인한다)
    static final double BUFFER_METERS = 15;
    // 이보다 작은 굴곡은 펴서 좌표 수를 줄인다 (도 단위, 약 1m). 띠 폭 15m 에 비해 화면에서 티가 나지 않는다
    static final double SIMPLIFY_TOLERANCE_DEGREES = 0.00001;

    private final RunningCrewScheduleRepository runningCrewScheduleRepository;
    private final CrewParticipantRepository crewParticipantRepository;

    /**
     * 실패: 404(모임 없음·삭제, 코스 삭제 COURSE_NOT_FOUND) · 403(참가자 아님) — 준비 정보와 같은 기준
     */
    public RunningCourseAreaResponse getCourseArea(Long crewId, Long memberId) {
        runningCrewScheduleRepository.findSchedule(crewId)
                .filter(schedule -> schedule.getDeletedAt() == null)
                .orElseThrow(() -> new NotFoundException("모임을 찾을 수 없습니다."));
        if (!crewParticipantRepository.existsById_CrewIdAndId_MemberIdAndCanceledAtIsNull(crewId, memberId)) {
            throw new ForbiddenException("모임 참가자만 이용할 수 있습니다.");
        }

        String wkt = runningCrewScheduleRepository.findCourseAreaWkt(crewId, BUFFER_METERS, SIMPLIFY_TOLERANCE_DEGREES)
                .orElseThrow(() -> new NotFoundException("COURSE_NOT_FOUND"));
        return new RunningCourseAreaResponse(BUFFER_METERS, toAreas(wkt));
    }

    // 띠는 보통 Polygon 하나지만, MultiPolygon 이 와도 다각형마다 나눠 담는다
    static List<RunningCourseAreaResponse.Area> toAreas(String wkt) {
        Geometry geometry;
        try {
            geometry = new WKTReader().read(wkt);
        } catch (ParseException e) {
            throw new IllegalStateException("완주 판정 범위 도형을 읽을 수 없습니다.", e);
        }

        List<RunningCourseAreaResponse.Area> areas = new ArrayList<>();
        for (int i = 0; i < geometry.getNumGeometries(); i++) {
            if (!(geometry.getGeometryN(i) instanceof Polygon polygon) || polygon.isEmpty()) {
                continue;
            }
            List<List<CoordinateResponse>> holes = new ArrayList<>();
            for (int h = 0; h < polygon.getNumInteriorRing(); h++) {
                holes.add(toCoordinates(polygon.getInteriorRingN(h)));
            }
            areas.add(new RunningCourseAreaResponse.Area(toCoordinates(polygon.getExteriorRing()), holes));
        }
        return areas;
    }

    // 도형 좌표는 (x, y) = (경도, 위도)
    private static List<CoordinateResponse> toCoordinates(LineString ring) {
        return Arrays.stream(ring.getCoordinates())
                .map(coordinate -> new CoordinateResponse(coordinate.getY(), coordinate.getX()))
                .toList();
    }
}
