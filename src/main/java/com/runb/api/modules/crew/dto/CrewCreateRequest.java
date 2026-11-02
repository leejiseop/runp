package com.runb.api.modules.crew.dto;

import com.runb.api.global.dto.CoordinateRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;

/**
 * 모임 개설 요청
 * 5분 단위·현재 이후 시간, 인원 상한, 매너점수 제한(본인 점수 이하), 참가확정시간 5분 단위는 Service 에서 검증한다
 * 출발지·도착지는 프론트에서 코스 위의 위치로 골라 보내고, 서버는 위도·경도 범위만 검사한다
 *
 * @param courseId        모임을 개설할 러닝 코스 ID
 * @param crewDate        모임 출발 일시 (서울 시간 기준, 예: 2026-10-25T07:30:00)
 * @param mannerLimit     참여 가능한 최소 매너점수. null 이면 제한 없음
 * @param maxParticipants 최대 인원(방장 포함, 1~4명). null 이면 기본 4명. 1명이면 방장 혼자 뛰는 모임
 * @param goalPace        목표 페이스 (km 당 mm:ss, 예: "05:30"). null 이면 미설정
 * @param confirmMinutes  참가확정시간(분, 5분 단위·5~30분). null 이면 기본 30분
 * @param startPoint      모임 출발지
 * @param endPoint        모임 도착지 (순환 코스는 출발지와 같은 위치)
 */

/*DTO 형식검사*/
public record CrewCreateRequest(
        @NotNull(message = "코스 ID를 입력해 주세요.")
        Long courseId,

        @NotBlank(message = "모임명을 입력해 주세요.")
        @Size(max = 30, message = "모임명은 30자 이하로 입력해 주세요.")
        String crewName,

        @NotNull(message = "모임 출발 일시를 입력해 주세요.")
        LocalDateTime crewDate,

        @Min(value = 0, message = "매너점수 제한은 0 이상이어야 합니다.")
        @Max(value = 200, message = "매너점수 제한은 200 이하여야 합니다.")
        Integer mannerLimit,

        @Min(value = 1, message = "모집 인원은 1명 이상으로 설정해야 합니다.")
        Integer maxParticipants,

        @Pattern(regexp = "^\\d{2}:[0-5]\\d$", message = "목표 페이스는 mm:ss 형식으로 입력해 주세요.")
        String goalPace,

        @Min(value = 5, message = "참가확정시간은 최소 5분입니다.")
        @Max(value = 30, message = "참가확정시간은 최대 30분입니다.")
        Integer confirmMinutes,

        @NotNull(message = "출발지를 입력해 주세요.")
        @Valid
        CoordinateRequest startPoint,

        @NotNull(message = "도착지를 입력해 주세요.")
        @Valid
        CoordinateRequest endPoint
) {
}
