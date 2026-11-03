package com.runb.api.modules.running.dto;

import com.runb.api.global.dto.CoordinateResponse;
import java.time.OffsetDateTime;

/**
 * 모임 러닝 준비 정보 (GET /api/crews/{crewId}/running-records/ready)
 * 시각·반경은 서버가 시작·종료를 판정할 때 쓰는 값과 같다. 프론트는 serverTime 기준으로 남은 시간을 계산한다.
 *
 * @param startAt             약속 시간
 * @param startOpensAt        이 시각부터 러닝을 시작할 수 있다 (약속 5분 전)
 * @param finishDeadlineAt    마감 시각 (약속 + 4시간). 이 시각까지 시작·종료할 수 있다
 * @param startPoint          모임 출발지 — 이 반경 안에서 시작해야 한다
 * @param endPoint            모임 도착지 — 이 반경 안에서 끝내야 완주로 인정한다
 * @param allowedRadiusMeters 출발 반경 (m) — 이 안에서 시작해야 한다
 * @param finishRadiusMeters  도착 반경 (m) — 이 안에서 끝내야 완주로 인정한다 (출발보다 넓다)
 * @param serverTime          서버 현재 시각
 * @param myNickname          이 모임에서 내 랜덤 닉네임 (대기화면 참가자 닉네임과 같은 값). 출발 인사 화면용
 */
public record RunningReadyResponse(
        Long crewId,
        Long courseId,
        OffsetDateTime startAt,
        OffsetDateTime startOpensAt,
        OffsetDateTime finishDeadlineAt,
        CoordinateResponse startPoint,
        CoordinateResponse endPoint,
        double allowedRadiusMeters,
        double finishRadiusMeters,
        OffsetDateTime serverTime,
        String myNickname
) {
}
