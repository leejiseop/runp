import { Navigate, Outlet } from 'react-router-dom'
import { PATHS } from '@/constants/navigation'
import useCourseDraftStore from '@/stores/useCourseDraftStore'
import { loadCourseDraftBackup } from '@/utils/courseDraftBackup'

/**
 * 코스 생성 하위 화면을 감싸요 (App.jsx 에서 Route 로 감싸서 사용)
 * 새로고침 등으로 만들던 코스가 메모리에서 사라졌는데 임시저장이 있으면, 코스 생성 탭으로 보내서 바로 이어할지 물어봐요.
 * 그냥 들어가면 새 기록이 임시저장을 덮어써요.
 */
export default function RequireNoCourseDraftBackup() {
  const hasDraft = useCourseDraftStore.getState().points.length > 0
  if (!hasDraft && loadCourseDraftBackup()) return <Navigate to={PATHS.COURSE_CREATE} replace state={{ askDraftResume: true }} />
  return <Outlet />
}
