import { useState } from 'react'
import { Navigate, useNavigate, useSearchParams } from 'react-router-dom'
import { Button, Input, MapThumbnail, Tabs, TextArea } from '@/components/common'
import SubHeader from '@/components/layout/SubHeader'
import LiveRouteMap from '@/components/meeting/LiveRouteMap'
import { PATHS } from '@/constants/navigation'
import useCourseDraftStore from '@/stores/useCourseDraftStore'
import { getTotalDistanceKm } from '@/utils/geo'
import styles from './CourseFormPage.module.css'

const LEVELS = [
  { value: 'EASY', label: '쉬움' },
  { value: 'NORMAL', label: '보통' },
  { value: 'HARD', label: '어려움' },
]

/**
 * 코스 정보 입력 (/courses/new/form?method=draw | gps)
 * - draw: 코스 그리기 화면에서 [그리기 완료]를 누르면 들어와요. 그린 경로는 useCourseDraftStore에 있어요.
 * - gps : TODO — GPS로 경로 기록하는 화면은 아직 없어요
 */
export default function CourseFormPage() {
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const method = searchParams.get('method') === 'gps' ? 'gps' : 'draw'
  const points = useCourseDraftStore((state) => state.points)
  const resetDraft = useCourseDraftStore((state) => state.reset)
  const [form, setForm] = useState({ title: '', level: 'NORMAL', description: '' })
  const update = (key) => (value) => setForm((prev) => ({ ...prev, [key]: value }))

  // 그린 경로가 없으면(새로고침 등) 그리기 화면으로
  if (method === 'draw' && points.length < 2) return <Navigate to={PATHS.COURSE_DRAW} replace />

  const distanceKm = getTotalDistanceKm(points)

  const handleSubmit = (e) => {
    e.preventDefault()
    // TODO: POST /api/courses { ...form, points, distanceKm }
    resetDraft()
    navigate(PATHS.COURSE_LIST)
  }

  return (
    <>
      <SubHeader title="코스 정보 입력" />
      <form className={styles.form} onSubmit={handleSubmit}>
        {method === 'draw' ? (
          <div className={styles.group}>
            <div className={styles.labelRow}>
              <span className={styles.label}>그린 경로</span>
              <span className={styles.distance}>
                지점 {points.length}개 · {distanceKm.toFixed(2)}km
              </span>
            </div>
            <LiveRouteMap positions={points} height={200} />
            {/* replace: 다시 그리고 완료하면 폼이 하나만 남도록 */}
            <Button variant="outline" size="sm" leftIcon="edit" to={PATHS.COURSE_DRAW} replace>
              경로 다시 그리기
            </Button>
          </div>
        ) : (
          <div className={styles.map}>
            <MapThumbnail seed={1} height={200}>
              <div className={styles.mapOverlay}>
                <Button variant="white" size="sm" leftIcon="play">
                  GPS 기록 시작
                </Button>
              </div>
            </MapThumbnail>
          </div>
        )}
        <Input
          label="코스 이름"
          placeholder="예) 여의도 한강공원 5km"
          maxLength={30}
          value={form.title}
          onChange={(e) => update('title')(e.target.value)}
        />
        <div className={styles.group}>
          <span className={styles.label}>난이도</span>
          <Tabs items={LEVELS} value={form.level} onChange={update('level')} ariaLabel="난이도" />
        </div>
        <TextArea
          label="코스 소개"
          placeholder="코스의 특징, 주의할 점 등을 적어주세요."
          maxLength={300}
          value={form.description}
          onChange={(e) => update('description')(e.target.value)}
        />
        <Button type="submit" size="lg" fullWidth disabled={!form.title.trim()}>
          코스 등록하기
        </Button>
      </form>
    </>
  )
}
