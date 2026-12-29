package com.runb.api.modules.running.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.runb.api.modules.mannerscore.dto.MannerEvaluation;
import java.time.LocalDateTime;

/**
 * 같이 뛴 팀원 한 명 (GET /api/crews/{crewId}/running-records/teammates)
 * 회원 ID 는 내보내지 않는다. 평가할 때는 targetKey 로 가리킨다
 *
 * @param targetKey       이 모임 안에서만 쓰는 익명 키 (평가 요청 경로에 넣는다)
 * @param nickname        이 모임의 랜덤 닉네임
 * @param finished        이 모임 러닝을 끝냈는지 (참고용. 대상이 안 끝냈어도 평가할 수 있다 — 끝내야 하는 건 평가하는 사람)
 * @param myEvaluation    내가 2주 안에 이 사람에게 남긴 평가 (LIKE | DISLIKE). 없으면 null
 *                        같은 상대 재평가 금지(2주)는 모임과 상관없어서, 다른 모임에서 한 평가일 수도 있다
 * @param nextEvaluableAt 다시 평가할 수 있는 시각 (한국 시간). 평가한 적이 없으면 null
 * @param isBlocked       내가 이 사람을 차단 중인지 (해제한 차단은 false). 모임 대기화면 participants[].isBlocked 와 같은 이름
 */
public record TeammateResponse(
        String targetKey,
        String nickname,
        boolean finished,
        MannerEvaluation myEvaluation,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime nextEvaluableAt,
        boolean isBlocked
) {
}
