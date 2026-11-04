// 모임 러닝 규칙 — 서버(runp-api RunningRecordService)와 같은 값. 화면은 버튼을 켜고 끄는 데만 쓰고, 최종 판단은 서버가 해요.

// 출발지에서 이 거리 안이어야 시작 (m). 일시정지한 곳에서 다시 달릴 수 있는 반경도 같아요. 준비 정보의 allowedRadiusMeters 가 없을 때만 써요
export const RUN_ALLOWED_RADIUS_M = 30

// 도착지에서 이 거리 안이어야 완주 인정 (m). 준비 정보의 finishRadiusMeters 가 없을 때만 써요
export const RUN_FINISH_RADIUS_M = 30

// 약속 시간 이만큼 전부터 시작 가능 (분)
export const RUN_START_OPEN_BEFORE_MIN = 5

// 마감 = 약속 시간 + 이 시간. 마감 전까지 시작할 수 있고, 종료 마감도 모두 이 시각이에요 (시간)
export const RUN_TIME_LIMIT_HOURS = 4

// 코스 길이의 이 비율(%)보다 짧게 달리고 끝내면 기록이 저장되지 않아요 (마감 자동 종료 포함)
// 서버 RunningRecordService.MIN_SAVE_DISTANCE_PERCENT 와 같은 값. 준비 정보의 minSaveDistanceMeters 가 없을 때만 써요
export const RUN_MIN_SAVE_PERCENT = 80

// 종료 요청에 담는 경로(path): 이 간격(m)으로 줄여서 보내요. 서버는 2~2000개만 받아요
export const RUN_PATH_STEP_M = 20
export const RUN_PATH_MIN_POINTS = 2
export const RUN_PATH_MAX_POINTS = 2000

// 시작 요청이 성공한 뒤 보여주는 출발 카운트다운 (3 → 2 → 1, 초). 화면 타이머는 카운트다운이 끝난 뒤부터 세요 (화면용, 서버 규칙 아님)
export const RUN_COUNTDOWN_SEC = 3

// 진행 상태 저장 (localStorage, 화면용) — GPS 코스 기록 임시저장처럼 몇 초마다 + 중요한 순간(시작·일시정지·종료)에는 바로
export const RUN_SAVE_INTERVAL_MS = 3000 // 위치가 바뀌어도 이 간격으로 마지막 값만 저장해요
export const RUN_ALIVE_INTERVAL_MS = 5000 // 화면이 보이는 동안 "살아 있음" 시각을 이 간격으로 남겨요
export const RUN_AWAY_PAUSE_MS = 30 * 1000 // 살아 있음 표시가 이보다 오래됐으면(탭을 닫음·화면 꺼짐) 그 시각에 자동 일시정지
// 서버는 마감 + 이 시간이 지나면 끝나지 않은 기록을 정리해요 (runp-api RunningRecordService.UNFINISHED_GRACE) → 그 뒤의 저장은 복구하지 않아요
export const RUN_CLEANUP_GRACE_MIN = 10
