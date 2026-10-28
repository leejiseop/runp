/**
 * 러닝 기록 화면
 * 주소: /courses/new/gps/result
 *
 * [이 화면에 오는 길]
 * 코스 기록 화면(CourseGpsRecordPage)에서 [기록 완료] 클릭
 * -> 기록한 좌표(points)와 걸린 시간(elapsedSec)이 useCourseDraftStore에 담긴 채로 이 화면으로 이동
 *
 * [이 화면이 하는 일]
 * 1. 화면이 열리면 서버에 같은 코스 있는지 확인 (유사 코스 조회)
 * 2. 뛴 기록(날짜/거리/페이스/시간)과 비교 결과를 보여줌
 * 3. 사용자가 저장 방법을 고르고 [저장하기]
 *    - 같은 코스로 완주 기록 -> 마이페이지 내 러닝 기록으로
 *    - 새 코스로 공개 -> 코스 확인 화면(CourseConfirmPage)으로 -> 거기서 코스 [코스 생성] = 트랙 등록 API
 *
 * [연결된 서버 API]
 *  - 지금 연결됨: POST /api/gps/courses/similar (유사 코스 조회) -> CourseSimilarResponse
 *  - TODO: POST /api/gps/courses/{courseId}/records (완주 기록) -> CourseRecordCreateResponse
 */

import { useEffect, useState } from 'react'
import { Navigate, useNavigate } from 'react-router-dom'
import { findSimilarCourse } from '@/api/gpsCourses'
import { Button, Card } from '@/components/common'
import CourseMatchCard from '@/components/course/CourseMatchCard'
import KakaoRouteMap from '@/components/course/KakaoRouteMap'
import SubHeader from '@/components/layout/SubHeader'
import { courseConfirmPath, myRecordsPath, PATHS } from '@/constants/navigation'
import useCourseDraftStore from '@/stores/useCourseDraftStore'
import useCourseStore from '@/stores/useCourseStore'
import useRunRecordStore from '@/stores/useRunRecordStore'
import { formatElapsed, formatPace } from '@/utils/format'
import { getTotalDistanceKm } from '@/utils/geo'
import { getTodayDotString } from '@/utils/review'
import styles from './CourseGpsResultPage.module.css'

// GPS는 3초마다 점이 찍혀서 번호 점은 숨기고 경로 선만 그려요 (매 렌더마다 새 배열을 만들지 않도록 상수로)
const NO_MARKERS = []

/**
 * GPS 코스 생성 3단계: 러닝 기록
 * GPS로 코스를 만드는 것 = 그 코스의 첫 러닝 기록이라서, 기록을 보여주고 저장 방법을 골라요.
 * - 같은 코스로 완주 기록: 비슷한 기존 코스의 완주 기록으로 저장 → 내 러닝 기록으로
 * - 새 코스로 공개: 러닝 기록 저장 → 코스 확인 화면에서 이름·태그 입력 후 코스 생성
 * 비슷한 코스는 화면이 열릴 때 서버(유사 코스 조회 API)에 물어봄
 */
export default function CourseGpsResultPage() {
  const navigate = useNavigate()  // 다른 화면으로 이동

  // 코스 기록 화면에서 넘어온 값
  const points = useCourseDraftStore((state) => state.points)
  const elapsedSec = useCourseDraftStore((state) => state.elapsedSec)

  // 저장할 때 쓰는 가짜 저장소 함수 (나중에 서버 API로 교체)
  const addCompletion = useCourseStore((state) => state.addCompletion)
  const addRecord = useRunRecordStore((state) => state.addRecord)

  // 이 화면이 기억하는 값
  const [matchedCourse, setMatchedCourse] = useState(null)  // 서버가 찾은 같은 코스, 없으면 null
  const [matchStatus, setMatchStatus] = useState('loading')
  // 비교 상태, loading|done|error -> CourseMatchCard 문구, [저장하기] 버튼 잠금에 사용
  const [choice, setChoice] = useState('new')
  // 사용자가 고른 저장 방법, same(같은 코스로 완주 기록)|new(새 코스로 공개)
  // CourseMatchCard 버튼을 누르면 setChoice로 바뀜 -> handleSave가 이 값으로 갈 길을 정함

  // 화면이 열리면 서버에 유사코스를 물어봄
  // [부름] api/gpsCourses.js의 findSimilarCourse -> 서버 POST /api/gps/courses/similar
  // [받음] .then 안으로 서버 응답(CourseSimilarResponse의 data)이 들어옴
  // [사용] matchedCourse에 저장 -> 비교 카드와 "코스" 칸에 표시, 저장할 때 courseId 사용
  useEffect(() => {
    if (points.length < 2) return // 기록이 없으면 서버에 묻지 않음

    // ignore: 화면이 닫히거나 개발 모드(StrictMode)에서 두 번 실행될 때 먼저 보낸 요청의 응답은 버리기 표시
    let ignore = false

    findSimilarCourse(points)
      .then(({ similarCourse }) => {
        // 서버 응답이 여기로 들어옴 (같은 코스가 없으면 similarCourse = null, 에러 아님)
        if (ignore) return
        setMatchedCourse(similarCourse)
        setChoice(similarCourse ? 'same' : 'new')
        setMatchStatus('done')  // 비교 끝, [저장하기] 버튼 열림
      })
      // 서버 오류/연결 실패 -> client.js가 던진 ApiError가 여기로 옴 -> 새 코스로 공개만 가능
      .catch(() => !ignore && setMatchStatus('error'))

    // 정리 함수: 화면이 닫히거나 다시 실행되기 직전에 불림 -> 늦게 도착한 응답은 무시
    return () => {
      ignore = true
    }
  }, [points])  // points가 바뀔 때만 다시 실행 (보통은 화면이 열릴 때 한 번)


  // 기록이 없으면(새로고침 등) 처음으로
  if (points.length < 2) return <Navigate to={PATHS.COURSE_GPS_READY} replace />

  // 화면에 보여줄 값 계산
  const distanceKm = getTotalDistanceKm(points) // 기록한 좌표로 계산한 거리 (프론트 계산, 서버는 저장할 때 다시 계산함)
  const today = getTodayDotString() // 오늘 날짜
  const isSameCourse = choice === 'same' && matchedCourse
  // '같은 코스'를 골랐고, 서버가 찾은 코스도 있을 때만 true

  /**
   * ======== [저장하기] 버튼 클릭 ========
   * - 같은 코스: 지금은 가짜 저장소에 저장 -> 마이페이지 내 러닝 기록으로 이동
   *    TODO: 완주 기록 API(POST /api/gps/courses/{courseId}/records)로 교체
   *    -> 서버 GpsCourseService.createCourseRecord가 완주 재판정/기록저장/완주수+1
   *    -> 응답 CourseRecordCreateResponse(recordId, completionStatus, completionCount)를 여기서 받게 됨
   * - 새 코스: 코스 확인 화면(CourseConfirmPage)로 이동
   *    -> 거기서 [코스 생성]이 트랙 등록 API(POST /api/gps/courses)를 부르고 CourseCreateResponse를 받음
   */
  const handleSave = () => {
    // 가짜 러닝 기록 저장 (같은 코스면 그 코스 번호, 새 코스면 아직 번호가 없어서 null)
    addRecord({ courseId: isSameCourse ? matchedCourse.courseId : null, points, distanceKm, elapsedSec, date: today })
    if (isSameCourse) {
      addCompletion(matchedCourse.courseId) // 가짜 코스 완주 수 +1 (서버 연결 후 삭제)
      navigate(myRecordsPath('runs'), { replace: true })  // 마이페이지 내 러닝 기록으로
    } else {
      // 새 코스 정보 입력 (경로는 useCourseDraftStore에 그대로 남아있어서 거기서 다시 읽음)
      navigate(courseConfirmPath('gps'), { replace: true })
    }
    // replace: true -> 뒤로 가기를 눌러도 이 화면으로 돌아오지 않게 (중복 저장 방지)
  }

  return (
    <>
      <SubHeader title="러닝 기록" />

      {/* 뛴 경로 지도 (points를 카카오 지도에 선으로 그림) */}
      <div className={styles.map}>
        <KakaoRouteMap points={points} markers={NO_MARKERS} />
      </div>

      <div className={styles.row}>
        {/* 왼쪽: 기록 요약 카드 */}
        <Card className={styles.summary}>
          <dl>
            <div>
              <dt>날짜</dt>
              <dd>{today}</dd>
            </div>
            <div>
              <dt>코스</dt>
              {/* 같은 코스를 골랐으면 서버 응답의 코스 이름, 아니면 "새 코스" */}
              <dd>{isSameCourse ? matchedCourse.courseName : '새 코스'}</dd>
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

        {/* 오른쪽: 기존 코스와 비교 카드 (src/components/course/CourseMatchCard.jsx)
        - matchedCourse, status: useEffect에서 받은 서버 응답과 상태를 넘겨서 표시
        - choice, onChoiceChange: 카드 버튼을 누르면 이 화면의 choice가 바뀜 -> handleSave가 사용 */}
        <CourseMatchCard matchedCourse={matchedCourse} status={matchStatus} choice={choice} onChoiceChange={setChoice} />
      </div>

      <div className={styles.buttons}>
        {/* TODO: 공유용 기록 이미지 만들기 */}
        <Button variant="outline" size="lg" fullWidth disabled>
          이미지 생성하기
        </Button>
        <Button size="lg" fullWidth onClick={handleSave} disabled={matchStatus === 'loading'}>
          저장하기
        </Button>
      </div>
      <p className={styles.hint}>이미지 생성은 준비 중이에요.</p>
    </>
  )
}
