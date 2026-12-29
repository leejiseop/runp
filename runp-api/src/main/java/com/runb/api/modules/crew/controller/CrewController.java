package com.runb.api.modules.crew.controller;

import com.runb.api.modules.crew.dto.CrewConfirmMinutesRequest;
import com.runb.api.modules.crew.dto.CrewCreateRequest;
import com.runb.api.modules.crew.dto.CrewCreateResponse;
import com.runb.api.modules.crew.dto.CrewListResponse;
import com.runb.api.modules.crew.dto.CrewSort;
import com.runb.api.modules.crew.dto.CrewWaitingRoomResponse;
import com.runb.api.modules.crew.service.CrewService;
import com.runb.api.response.DataResponse;
import com.runb.api.response.StatusCode;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 모임 API
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/crews")
public class CrewController {

    private final CrewService crewService;

    /**
     * 모임 개설: 코스 상세의 "함께 뛸 사람 모집" 버튼에서 호출
     * 요청: POST /api/crews (본문: CrewCreateRequest 모양의 JSON, 코스 ID 는 본문의 courseId)
     * 응답: HTTP 201 + { "code": 201, "message": "Created", "data": CrewCreateResponse }
     * 로그인 필요 (Authorization: Bearer {access token}). 토큰이 없으면 SecurityConfig 에서 401
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DataResponse<CrewCreateResponse> createCrew(
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody CrewCreateRequest request
    ) {
        CrewCreateResponse response = crewService.createCrew(memberId, request);
        return DataResponse.of(StatusCode.CREATED, response);
    }

    /**
     * 모임 목록 조회 (모임 이름 crewName 은 코스 이름과 같다)
     * 요청: GET /api/crews/crewsList?courseId=12&locationCode=11680&keyword=여의도&date=2026-10-25
     *          &startAfter=2026-10-25T18:00:00&sort=START_ASC&includeFull=false&page=0&size=10
     *          &latitude=37.5260&longitude=126.9340 (모두 선택, 단 sort=DISTANCE 면 latitude·longitude 필수)
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": CrewListResponse }
     * - 이미 출발했거나 삭제된 모임은 빠지고, 정원이 찬 모임은 recruitmentStatus=FULL,
     *   참가 확정 시간이 지난 모임은 CLOSED 로 포함 (includeFull=false 면 둘 다 제외)
     * - 각 모임의 joined: 내가 참가 중인지. 내가 참가 중인 모임은 crews 에서 빠지고 첫 페이지의 myCrews 로 온다
     * - sort: START_ASC(출발 빠른 순) | START_DESC(출발 늦은 순) | DISTANCE(내 위치에서 출발지가 가까운 순, distanceMeters 포함)
     * - sort 에 정의되지 않은 값, date/startAfter 형식 오류, page/size 에 숫자가 아닌 값,
     *   거리순인데 latitude·longitude 가 없거나 범위를 벗어나면 400
     * - courseId 의 코스가 없으면 404
     * 로그인 필요 (차단한 참가자 여부 hasBlockedParticipant 계산)
     */
    @GetMapping("/crewsList")
    public DataResponse<CrewListResponse> getCrews(
            @AuthenticationPrincipal Long memberId,
            @RequestParam(required = false) Long courseId,
            @RequestParam(required = false) String locationCode,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startAfter,
            @RequestParam(defaultValue = "START_ASC") CrewSort sort,
            @RequestParam(defaultValue = "true") boolean includeFull,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size, // 최대 20
            @RequestParam(required = false) Double latitude,
            @RequestParam(required = false) Double longitude
    ) {
        return DataResponse.of(crewService.getCrews(
                memberId, courseId, locationCode, keyword, date, startAfter, sort, includeFull, page, size,
                latitude, longitude));
    }

    /**
     * 모임 대기화면 조회: 참가자가 출발 전 대기화면에 들어왔을 때 호출 (새 참가자 반영은 폴링)
     * 요청: GET /api/crews/{crewId}/waiting-room
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": CrewWaitingRoomResponse }
     * - 모임이 없거나 삭제됐으면 404 (CREW_NOT_FOUND)
     * - 참가자가 아니면(나간 경우 포함) 403 (NOT_CREW_PARTICIPANT)
     * 로그인 필요 (본인·차단 여부 계산)
     */
    @GetMapping("/{crewId}/waiting-room")
    public DataResponse<CrewWaitingRoomResponse> getWaitingRoom(
            @AuthenticationPrincipal Long memberId,
            @PathVariable Long crewId
    ) {
        return DataResponse.of(crewService.getWaitingRoom(crewId, memberId));
    }

    /**
     * 참가확정시간 변경 (방장만): 모임 대기화면의 [변경] 버튼에서 호출
     * 요청: PATCH /api/crews/{crewId}/confirm-minutes (본문: { "confirmMinutes": 20 }, 5분 단위·5~30분)
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": CrewWaitingRoomResponse } (대기화면 조회와 같은 모양)
     * - 모임이 없거나 삭제됐으면 404 (CREW_NOT_FOUND)
     * - 참가자가 아니면 403 (NOT_CREW_PARTICIPANT), 방장이 아니면 403 (NOT_CREW_HOST)
     * - 이미 출발했으면 409 (CREW_ALREADY_STARTED), 출발 5분 전부터는 409 (CONFIRM_CHANGE_CLOSED)
     * - 값이 5분 단위·5~30분이 아니면 400
     * 로그인 필요
     */
    @PatchMapping("/{crewId}/confirm-minutes")
    public DataResponse<CrewWaitingRoomResponse> changeConfirmMinutes(
            @AuthenticationPrincipal Long memberId,
            @PathVariable Long crewId,
            @Valid @RequestBody CrewConfirmMinutesRequest request
    ) {
        return DataResponse.of(crewService.changeConfirmMinutes(crewId, memberId, request.confirmMinutes()));
    }
}
