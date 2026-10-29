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
 *  - POST /api/gps/courses/similar (유사 코스 조회) -> CourseSimilarResponse
 *  - POST /api/gps/courses/{courseId}/records (완주 기록, "같은 코스" + [저장하기]) -> CourseRecordCreateResponse
 */

import { useEffect, useState } from 'react'
import { Navigate, useNavigate } from 'react-router-dom'
import { getErrorMessage } from "@/api/client"
import { createCourseRecord, findSimilarCourse } from "@/api/gpsCourses"  // 완주 기록 API
import { Button, Card, Modal, Notice } from '@/components/common'
import CourseMatchCard from '@/components/course/CourseMatchCard'
import KakaoRouteMap from '@/components/course/KakaoRouteMap'
import ReviewModal from "@/components/course/ReviewModal" // 후기 목록/작성 모달 (서버 리뷰 API 사용)
import SubHeader from '@/components/layout/SubHeader'
import { GPS_COURSE_ERROR_MESSAGES } from "@/constants/gpsCourse"
import { courseConfirmPath, myRecordsPath, PATHS } from '@/constants/navigation'
import useCourseDraftStore from '@/stores/useCourseDraftStore'
import useRunRecordStore from '@/stores/useRunRecordStore'
import { formatElapsed, formatPace } from '@/utils/format'
import { getTotalDistanceKm } from '@/utils/geo'
import { getTodayDotString } from '@/utils/review'
import { refineRunPath } from "@/utils/gpsCourse" // 좌표 정제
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

  // 가짜 러닝 기록 저장소 (마이페이지 목업이 읽음) — TODO: 내 기록 API 연결 후 삭제
  const addRecord = useRunRecordStore((state) => state.addRecord)

  // 이 화면이 기억하는 값
  const [matchedCourse, setMatchedCourse] = useState(null)  // 서버가 찾은 같은 코스, 없으면 null
  const [matchStatus, setMatchStatus] = useState('loading')
  // 비교 상태, loading|done|error -> CourseMatchCard 문구, [저장하기] 버튼 잠금에 사용
  const [choice, setChoice] = useState('new')
  // 사용자가 고른 저장 방법, same(같은 코스로 완주 기록)|new(새 코스로 공개)
  // CourseMatchCard 버튼을 누르면 setChoice로 바뀜 -> handleSave가 이 값으로 갈 길을 정함

  // ==== 완주 기록 저장 상태 ====
  const [saving, setSaving] = useState(false) // 서버에 저장하는 중 -> [저장하기] 잠금 (두 번 저장 방지)
  const [errorMessage, setErrorMessage] = useState(null)  // 저장 실패 문구 -> 버튼 위 Notice에 표시
  const [record, setRecord] = useState(null)
  // 서버 응답 CourseRecordCreateResponse { recordId, courseId, distanceM, elapsedSec, avgPaceSec, completionStatus, completionCount }
  // <- submitCourseRecord에서 채움 -> 아래 "완주했어요" 결과 창에 표시
  const [reviewOpen, setReviewOpen] = useState(false) // 후기 모달 열림 여부 <- 결과 창의 [후기 쓰기]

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
   * ==== 같은 코스 완주 기록을 서버에 저장 ====
   * [부름] api/gpsCourses.js의 createCourseRecord -> 서버 POST /api/gps/courses/{courseId}/records
   *    서버 GpsCourseService.createCourseRecord가 완주 재판정 -> 기록 저장 -> 코스 완주 수 +1
   * [받음] 서버 응답(CourseRecordCreateResponse)이 result 변수로 들어옴
   * [사용] setRecord(result) -> "완주했어요" 결과 창 (몇 번째 완주, 거리/시간/페이스, 후기 쓰기)
   */
  const submitCourseRecord = async () => {
    // 서버에 저장하고 답을 기다려야 해서 async 사용, async 함수는 자동으로 Promise를 돌려줌
    setSaving(true)
    setErrorMessage(null)
    try {
      // 시작/종료 시각: 지금을 종료로 보고 운동 시간만큼 앞을 시작으로 계산
      // TODO: 기록 화면에서 startedAt, endedAt을 넘겨주면 그 값으로 교체 (코스 확인 화면과 같음)
      const endedAt = new Date()
      const startedAt = new Date(endedAt.getTime() - elapsedSec * 1000)

      const result = await createCourseRecord(matchedCourse.courseId, {
        // [가는 곳] 서버 CourseRecordCreateRequest.path -> 서버가 이 경로로 완주 재판정 + 거리 다시 계산
        path: refineRunPath(points),
        startedAt: startedAt.toISOString(),
        endedAt: endedAt.toISOString(),
        elapsedSec,
      })

      // 가짜 러닝 기록에도 넣어 둠 (마이페이지가 아직 목업) - TODO: 내 기록 API 연결 후 삭제
      addRecord({courseId: matchedCourse.courseId, points, distanceKm, elapsedSec, date: today})

      setRecord(result) // 서버 응답을 화면에 보여주는 용도 -> 결과 창이 열림
    } catch (error) {
      // 서버 에러 message(예: NOT_SAME_COURSE) -> 화면 문구, 표에 없으면 기본 문구
      setErrorMessage(getErrorMessage(error, GPS_COURSE_ERROR_MESSAGES, '완주 기록을 저장하지 못했어요. 잠시 후 다시 시도해 주세요.'))
    } finally {
      setSaving(false)  // 성공이든 실패든 잠금 풀기
    }
  }

  /**
   * ==== [저장하기] 버튼 ====
   * - 같은 코스: 서버에 완주 기록 저장 (submitCourseRecord)
   * - 새 코스: 코스 확인 화면(CourseConfirmPage)으로 -> 거기서 [코스 생성] = 트랙 등록 API
   */
  const handleSave = () => {
    // 같은 코스가 있다면 submitCourseRecord 실행
    if (isSameCourse) {
      submitCourseRecord()
      return
    }

    // 가짜 러닝 코스 기록 (코스 확인 화면에서 코스를 만든 뒤 linkLatestRecord로 연결) - TODO: 내 기록 API 연결 후 삭제
    addRecord({courseId: null, points, distanceKm, elapsedSec, date: today})
    // 경로는 useCourseDraftStore에 그대로 남아 있어서 코스 확인 화면이 다시 읽음
    navigate(courseConfirmPath('gps'), {replace: true}) // replace: 뒤로 가기로 이 화면에 돌아오지 않게
  }

  // 결과 창 닫기 / [내 러닝 기록 보기] -> 마이페이지 내 러닝 기록
  const goToMyRecords = () => navigate(myRecordsPath('runs'), {replace: true})

  /**
   * ==== [이미지 생성하기] 버튼 ====
   * 공유 이미지 화면(RunSharePage)으로 이 기록을 넘겨요 (뒤로 가기로 이 화면에 돌아올 수 있게 push)
   * 새 코스는 아직 이름이 없어서 courseName 없이 날짜만 들어가요
   */
  const goToShareImage = () => {
    navigate(PATHS.RUN_SHARE, {
      state: {
        run: {
          courseName: isSameCourse ? matchedCourse.courseName : null,
          endedAt: new Date().toISOString(), // TODO: 기록 화면에서 endedAt을 넘겨주면 그 값으로 교체 (저장할 때와 같음)
          distanceKm,
          elapsedSec,
          points,
        },
      },
    })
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

      {/* 저장 실패 문구 (submitCourseRecord의 catch에서 채움) */}
      {errorMessage && <Notice title="완주 기록을 저장하지 못했어요">{errorMessage}</Notice>}
      <div className={styles.buttons}>
        <Button variant="outline" size="lg" fullWidth onClick={goToShareImage}>
          이미지 생성하기
        </Button>
        {/* 비교 중이거나 저장 중이면 잠금 */}
        <Button size="lg" fullWidth onClick={handleSave} disabled={matchStatus === 'loading' || saving}>
          {saving ? '저장하는 중...' : '저장하기'}
        </Button>
      </div>

    {/* 결과 창: 서버 응답 CourseRecordCreateResponse를 보여주는 곳 (record가 있으면 열림)
    후기 모달이 열려 있는 동안은 잠깐 숨김 -> 후기를 닫으면 다시 보임 */}
      <Modal
        open={Boolean(record) && !reviewOpen}
        onClose={goToMyRecords}
        title="완주했어요"
        footer={
          <div className={styles.modalButtons}>
          {/* 완주(COMPLETED)일 때만 후기 쓰기 -> 서버는 완주 기록이 있어야 후기를 받음 */}
            {record?.completionStatus === 'COMPLETED' && (
              <Button size="lg" fullWidth onClick={() => setReviewOpen(true)}>후기 쓰기</Button>
              )}
            <Button variant="outline" size="lg" fullWidth onClick={goToMyRecords}>내 러닝 기록 보기</Button>
          </div>
        }
      >
        {record && (
          <p>
          {/* 아래 값은 전부 서버 응답에서 꺼낸 것 (서버가 다시 잰 거리/페이스) */}
            <strong>{matchedCourse.courseName}</strong>의 <strong>{record.completionCount}번째</strong> 완주예요
            <br />
            거리: {(record.distanceM / 1000).toFixed(2)}km
            <br />
            시간: {formatElapsed(record.elapsedSec)}
            <br />
            페이스: {formatPace(record.avgPaceSec)}/km
          </p>
        )}
      </Modal>

    {/* 후기 모달 (ReviewModal): 이 코스의 후기 목록 -> [리뷰 작성하기] -> 서버 리뷰 API */}
      {record && <ReviewModal open={reviewOpen} onClose={() => setReviewOpen(false)} courseId={record.courseId} />}
    </>
  )
}
