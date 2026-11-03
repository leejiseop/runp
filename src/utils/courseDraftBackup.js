import useAuthStore from '@/stores/useAuthStore'

const BACKUP_KEY = 'runp-course-draft-backup-v1'
const MAX_AGE_MS = 24 * 60 * 60 * 1000 // 24시간이 지난 임시저장은 지워요

/**
 * 만들던 코스 임시저장 (GPS 기록·직접 그리기)
 * 화면을 벗어나거나 브라우저가 페이지를 닫아도 남도록 localStorage 에 저장하고, 코스 생성 탭에서 복구해요 (CourseCreatePage).
 * 매번 전체를 덮어써요 — 6시간 기록(지점 7,200개)도 약 425KB, JSON 변환 몇 ms 라서 3초마다 저장해도 괜찮아요.
 * 저장소를 못 쓰면(용량 초과, 사생활 보호 모드) 조용히 넘어가요. 임시저장 때문에 기록이 멈추면 안 되니까요.
 *
 * @param draft { method: 'gps' | 'draw', points, isLoop, elapsedSec?, anchors?, segments? }
 */
export const saveCourseDraftBackup = (draft) => {
  try {
    const memberId = useAuthStore.getState().user?.id ?? null
    localStorage.setItem(BACKUP_KEY, JSON.stringify({ ...draft, memberId, savedAt: Date.now() }))
  } catch {
    // 저장 실패는 무시
  }
}

export const clearCourseDraftBackup = () => {
  try {
    localStorage.removeItem(BACKUP_KEY)
  } catch {
    // 저장소를 못 쓰면 지울 것도 없어요
  }
}

/**
 * 지금 로그인한 회원의 임시저장을 읽어요
 * 다른 계정의 임시저장은 보여주지 않아요 (로그아웃해도 지우지 않아서, 토큰 만료로 로그아웃돼도 다시 로그인하면 이어갈 수 있어요)
 * @returns 임시저장 또는 null
 */
export const loadCourseDraftBackup = () => {
  try {
    const backup = JSON.parse(localStorage.getItem(BACKUP_KEY))
    if (!backup?.points?.length) return null
    if (Date.now() - backup.savedAt > MAX_AGE_MS) {
      clearCourseDraftBackup()
      return null
    }
    return backup.memberId === useAuthStore.getState().user?.id ? backup : null
  } catch {
    return null
  }
}
