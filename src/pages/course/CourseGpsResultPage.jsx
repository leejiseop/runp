import { useState } from 'react'
import { Navigate, useNavigate } from 'react-router-dom'
import { Button, Card } from '@/components/common'
import CourseMatchCard from '@/components/course/CourseMatchCard'
import KakaoRouteMap from '@/components/course/KakaoRouteMap'
import SubHeader from '@/components/layout/SubHeader'
import { courseConfirmPath, myRecordsPath, PATHS } from '@/constants/navigation'
import useCourseDraftStore from '@/stores/useCourseDraftStore'
import useCourseStore from '@/stores/useCourseStore'
import useRunRecordStore from '@/stores/useRunRecordStore'
import { findSimilarCourse } from '@/utils/courseMatch'
import { formatElapsed, formatPace } from '@/utils/format'
import { getTotalDistanceKm } from '@/utils/geo'
import { getTodayDotString } from '@/utils/review'
import styles from './CourseGpsResultPage.module.css'

/**
 * GPS 코스 생성 3단계: 러닝 기록
 * GPS로 코스를 만드는 것 = 그 코스의 첫 러닝 기록이라서, 기록을 보여주고 저장 방법을 골라요.
 * - 같은 코스로 완주 기록: 비슷한 기존 코스의 완주 기록으로 저장 → 내 러닝 기록으로
 * - 새 코스로 공개: 러닝 기록 저장 → 코스 확인 화면에서 이름·태그 입력 후 코스 생성
 */
export default function CourseGpsResultPage() {
  const navigate = useNavigate()
  const points = useCourseDraftStore((state) => state.points)
  const elapsedSec = useCourseDraftStore((state) => state.elapsedSec)
  const courses = useCourseStore((state) => state.courses)
  const addCompletion = useCourseStore((state) => state.addCompletion)
  const addRecord = useRunRecordStore((state) => state.addRecord)

  const matchedCourse = points.length >= 2 ? findSimilarCourse(points, courses) : undefined
  const [choice, setChoice] = useState(matchedCourse ? 'same' : 'new') // 'same' | 'new'

  // 기록이 없으면(새로고침 등) 처음으로
  if (points.length < 2) return <Navigate to={PATHS.COURSE_GPS_READY} replace />

  const distanceKm = getTotalDistanceKm(points)
  const today = getTodayDotString()
  const isSameCourse = choice === 'same' && matchedCourse

  const handleSave = () => {
    addRecord({ courseId: isSameCourse ? matchedCourse.id : null, points, distanceKm, elapsedSec, date: today })
    if (isSameCourse) {
      addCompletion(matchedCourse.id)
      navigate(myRecordsPath('runs'), { replace: true })
    } else {
      // 새 코스 정보 입력 (경로는 useCourseDraftStore에 그대로 있어요)
      navigate(courseConfirmPath('gps'), { replace: true })
    }
  }

  return (
    <>
      <SubHeader title="러닝 기록" />

      <div className={styles.map}>
        <KakaoRouteMap points={points} />
      </div>

      <div className={styles.row}>
        {/* 왼쪽: 기록 요약 */}
        <Card className={styles.summary}>
          <dl>
            <div>
              <dt>날짜</dt>
              <dd>{today}</dd>
            </div>
            <div>
              <dt>코스</dt>
              <dd>{isSameCourse ? matchedCourse.title : '새 코스'}</dd>
            </div>
            <div>
              <dt>거리</dt>
              <dd>{distanceKm.toFixed(2)}km</dd>
            </div>
            <div>
              <dt>페이스</dt>
              <dd>{formatPace(Math.round(elapsedSec / distanceKm))}/km</dd>
            </div>
            <div>
              <dt>이동 시간</dt>
              <dd>{formatElapsed(elapsedSec)}</dd>
            </div>
          </dl>
        </Card>

        {/* 오른쪽: 기존 코스와 비교 (TODO: 서버 판단, 빠질 수 있음) */}
        <CourseMatchCard matchedCourse={matchedCourse} choice={choice} onChoiceChange={setChoice} />
      </div>

      <div className={styles.buttons}>
        {/* TODO: 공유용 기록 이미지 만들기 */}
        <Button variant="outline" size="lg" fullWidth disabled>
          이미지 생성하기
        </Button>
        <Button size="lg" fullWidth onClick={handleSave}>
          저장하기
        </Button>
      </div>
      <p className={styles.hint}>이미지 생성은 준비 중이에요.</p>
    </>
  )
}
