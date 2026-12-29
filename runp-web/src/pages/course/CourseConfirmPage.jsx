/**
 * ========= 코스 확인 화면 ========
 * 주소: /courses/new/confirm?method=draw | gps
 *
 * [이 화면에 오는 길]
 *   - GPS: 러닝 기록 화면(CourseGpsResultPage)에서 "새 코스로 공개" + [저장하기]
 *   - 그리기: 코스 직접 그리기 화면(CourseDrawPage)에서 [그리기 완료]
 *  -> 경로(points)와 운동 시간(elapsedSec)은 useCourseDraftStore에 담긴 채로 옴
 *
 *  [이 화면이 하는 일]
 *  경로를 확인하고 이름/설명/사진/태그를 입력해 [코스 생성]
 *   - GPS: 트랙 등록 API로 서버에 저장 -> 응답(CourseCreateResponse)을 결과 창에 표시
 *   - 그리기: 그리기 등록 API로 서버에 저장 -> 응답을 결과 창에 표시
 *
 *  [연결된 서버 API]
 *    - POST /api/images/presigned-url + S3 업로드 (썸네일, 사진) - api/images.js
 *    - POST /api/gps/courses (트랙 등록) - api/gpsCourses.js -> CourseCreateResponse
 *    - POST /api/courses/draw (그리기 코스 등록) - api/courses.js
 */
import { useEffect, useMemo, useState} from 'react'
import {Navigate, useNavigate, useSearchParams} from 'react-router-dom'
import {getErrorMessage} from "@/api/client"  // 서버 에러 -> 화면 문구로 바꾸는 도우미
import {createDrawCourse} from "@/api/courses"  // 그리기 코스 등록 API -> 서버 POST /api/courses/draw
import {createGpsCourse} from "@/api/gpsCourses"  // 트랙 등록 API -> 서버 POST /api/gps/courses
import {uploadImage} from "@/api/images" // 이미지 업로드 -> imageKey를 돌려줌
import {Button, ImagePicker, Input, Modal, Notice, TextArea} from '@/components/common'
import CourseTagPicker from '@/components/course/CourseTagPicker'
import SubHeader from '@/components/layout/SubHeader'
import KakaoRouteMap from '@/components/course/KakaoRouteMap'
import {DRAW_COURSE_ERROR_MESSAGES, MIN_DRAW_COURSE_KM} from "@/constants/courseDraw"
import {GPS_COURSE_ERROR_MESSAGES, MAX_COURSE_DESCRIPTION, MAX_COURSE_NAME, MIN_COURSE_DISTANCE_M, SERVER_MIN_DISTANCE_RATIO} from "@/constants/gpsCourse"
import { EMPTY_TAG_SELECTION } from '@/constants/courseTags' // 고른 태그의 빈 모양 { tags: {}, etcTag: '' }
import { toTagRequest } from '@/utils/tag'
// toTagRequest: 고른 태그 → 서버 요청 칸 { terrainTagId, surfaceTagId, restroomTagId, etcTag } (tpgh02 님)
import {IMAGE_ACCEPT, IMAGE_PURPOSE} from "@/constants/image" // 업로드 용도(course, course-thumbnail)와 허용 형식
import {PATHS} from '@/constants/navigation'
import useCourseDraftStore, { getDrawDistanceKm } from '@/stores/useCourseDraftStore'
import {clearCourseDraftBackup} from "@/utils/courseDraftBackup"  // 등록이 끝나면 임시저장 지우기
// getDrawDistanceKm: 그리기 코스 거리 = 구간별 보행자 경로 거리(서버 ORS 응답)의 합 (leejiseop 님)
import {createCourseThumbnailFile} from '@/utils/courseThumbnail'  // 실제 위치 지도 + 경로를 그린 썸네일 파일 (지도를 못 그리면 경로만)
import {getTotalDistanceKm} from '@/utils/geo'
import {getRunTimes, refineRunPath, toDrawCoursePath} from "@/utils/gpsCourse"  // 시작·종료 시각, 좌표 정제, 그린 경로 변환
import {getDistrictName} from '@/utils/loadKakaoMap'
import styles from './CourseConfirmPage.module.css'

const NO_MARKERS = [] // GPS 경로는 번호 지점 없이 선만 보여줘요 (러닝 기록 화면과 같아요)

export default function CourseConfirmPage() {
    const navigate = useNavigate()
    const [searchParams] = useSearchParams()
    const method = searchParams.get('method') === 'gps' ? 'gps' : 'draw'

    // ==== 이전 화면에서 넘어온 값 (useCourseDraftStore) ====
    const points = useCourseDraftStore((state) => state.points) // 경로 [{lat, lng}, ...]
    const segments = useCourseDraftStore((state) => state.segments) // 그리기: 구간별 보행자 경로 (leejiseop 님)
    const anchors = useCourseDraftStore((state) => state.anchors) // 그리기: 사용자가 찍은 지점
    const isLoop = useCourseDraftStore((state) => state.isLoop) // GPS: 기록 중 출발점 15m 이내로 돌아와 순환으로 판정됐는지 (useGpsCourseRecorder)
    const elapsedSec = useCourseDraftStore((state) => state.elapsedSec) // 운동 시간(초), GPS만 있음

    // ==== 입력값 ====
    const [title, setTitle] = useState('')
    const [description, setDescription] = useState('')
    const [images, setImages] = useState([]) // 실제 사진을 업로드 해서 키를 받기 전에 임시 주소, 최대 1장
    const [photoFile, setPhotoFile] = useState(null)  // S3에 올릴 사진 파일 (ImagePicker가 넘겨줌)
    const [tags, setTags] = useState(EMPTY_TAG_SELECTION)
    // CourseTagPicker가 고른 태그 { tags: { TERRAIN: { tagId, name }, ... }, etcTag }
    // → 태그 목록은 CourseTagPicker 안에서 서버 GET /api/tags로 받아 옴
    const [district, setDistrict] = useState(null) // 출발점의 구 이름 (카카오 주소 변환, 화면 표시용)

    // ==== 저장 상태 ====
    const [saving, setSaving] = useState(false) // 서버에 저장하는 중 -> [코스 생성] 잠금 (두 번 눌러 두 개 생기는 것 방지)
    const [errorMessage, setErrorMessage] = useState(null)  // 실패 문구 -> 아래 Notice에 표시
    const [createdCourse, setCreatedCourse] = useState(null)
    // 서버 응답 CourseCreateResponse {courseId, courseName, locationName, distanceM, completionCount, recordId, ...}
    // submitGpsCourse, submitDrawCourse에서 채움 -> 아래 "코스가 만들어졌어요" 결과 창에 표시

    // 지도의 번호 지점: 그리기 화면과 같게 (순환이면 마지막 지점은 출발 지점과 겹쳐서 빼요)
    // 이름을 입력할 때마다 지점을 다시 그리지 않도록 기억해 둬요
    const markers = useMemo(() => {
        if (method === 'gps') return NO_MARKERS
        return isLoop ? anchors.slice(0, -1) : anchors
    }, [method, isLoop, anchors])

    // 출발점 좌표로 구 이름 찾기 (카카오 주소 변환, 화면 표시용 - 저장되는 자치구는 서버가 다시 판정)
    useEffect(() => {
        if (points.length === 0) return
        let isLeaving = false
        // getDistrictName: 카카오 지도에 "이 좌표 무슨 구야?"라고 물어봄
        getDistrictName(points[0]).then((name) => {
            if (!isLeaving) setDistrict(name)
        })
        return () => {
            isLeaving = true
        }
    }, [points])

    // 경로가 없으면(새로고침 등) 다시 그리러 보내요
    const retryPath = method === 'draw' ? PATHS.COURSE_DRAW : PATHS.COURSE_GPS_READY
    if (points.length < 2) return <Navigate to={retryPath} replace/>

    // 그리기는 구간별 보행자 경로 거리(서버 응답)의 합, GPS는 좌표 사이 거리의 합 (서버가 다시 재서 90~101% 검증)
    const distanceKm = method === 'draw' ? getDrawDistanceKm(segments) : getTotalDistanceKm(points)

    // ==== 사진 고르기: 화면용 주소와 업로드용 파일을 같이 기억 ====
    // ImagePicker는 (새 주소 목록, 이번에 추가한 [{url, file}])을 넘겨줌
    // nextImages: 미리보기 주소 목록 (예: ["blob:.../abc123"])
    // added: 이번에 새로 고른 사진 [{ url, file }]
    const handleImagesChange = (nextImages, added) => {
        setImages(nextImages)
        if (added?.length)  // added가 있고 1개 이상이면
            setPhotoFile(added[0].file) // 새로 고른 사진
        if (nextImages.length === 0)
            setPhotoFile(null)  // 사진을 지움
    }

    // ==== GPS 코스를 서버에 저장 ====
    // [부름] 썸네일 만들기 -> S3 업로드 2번 (썸네일 필수, 사진 선택) -> 트랙 등록 API
    // [받음] createGpsCourse가 돌려준 서버 응답 (CourseCreateResponse)이 course 변수로 들어옴
    // [씀] setCreatedCourse(course) -> 결과 창에 자치구/완주 수 표시
    const submitGpsCourse = async () => {
        setSaving(true)
        setErrorMessage(null)
        try {
            // 1. 보낼 경로 정제 (튄 점 제거 + 20m 간격 + 2000개 이하)
            // 이미지를 올리기 전에 먼저 정제해야 아래 1km 검사를 앞에서 할 수 있음
            const path = refineRunPath(points)

            // 2. 정제한 경로로 거리 계산
            // 서버는 이 경로로 잰 길이가 distanceM의 90~101%여야 통과
            //  (GpsCourseService.validateDistance)
            // -> 원본으로 잰 거리를 보내면 정제로 짧아진 경로와 차이가 커질 수 있어서, 거리도 정제한 경로로 계산
            const pathDistanceKm = getTotalDistanceKm(path.map(({ latitude, longitude}) => ({lat: latitude, lng: longitude})),
              // getTotalDistanceKm은 {lat, lng}를 받음
            )
            const refineDistanceM = Math.round(pathDistanceKm * 1000)   // 정제한 경로의 거리 (km -> m)
            const recordedDistanceM = Math.round(distanceKm * 1000) // 기록한 거리 (정제 전, 화면에 보이는 거리)

            // 3. 보낼 거리 정하기
            // 정제하면 거리가 조금 줄어서 1km 밑이 될 수 있음 (예: 기록 1.06km -> 정제: 0.98km)
            // 기록한 거리가 1km 이상이면 실제로 1km 넘게 뛴 것이라, 정제로 1km 밑이 됐으면 1km로 보냄
            // 서버는 경로 길이가 distanceM의 90% 이상이면 통과 -> 정제 경로가 900m 이상이면 1km로 보내도 통과
            const distanceM = Math.max(refineDistanceM, MIN_COURSE_DISTANCE_M)

            // 4. 기록이 1km 미만이거나, 정제 후 900m 미만이면(GPS가 많이 튄 기록) 이미지를 올리기 전에 멈춤
            // (그대로 보내면 이미지만 S3에 올라가고 서버가 400으로 거절함)
            if (recordedDistanceM < MIN_COURSE_DISTANCE_M || refineDistanceM < MIN_COURSE_DISTANCE_M * SERVER_MIN_DISTANCE_RATIO) {
                setErrorMessage(GPS_COURSE_ERROR_MESSAGES['Bad Request - COURSE_DISTANCE_TOO_SHORT'])
                return  // return 해도 아래 finally가 실행돼서 저장 잠금은 풀림
            }

            // 5. 지도 + 경로 그림 -> jpg 파일 -> S3 업로드 -> thumbnailKey (예: course/thumb/{uuid}.jpg)
            const thumbnailFile = await createCourseThumbnailFile(points, { isLoop })
            const thumbnailKey = await uploadImage(thumbnailFile, IMAGE_PURPOSE.COURSE_THUMBNAIL)

            // 6. 사진은 골랐을 때만 업로드 -> photoKey (예: course/{uuid}.jpg), 없으면 null
            const photoKey = photoFile ? await uploadImage(photoFile, IMAGE_PURPOSE.COURSE) : null

            // 7. 시작/종료 시각: 첫 지점/마지막 지점을 잰 시각 (utils/gpsCourse.js getRunTimes)
            const {startedAt, endedAt} = getRunTimes(points, elapsedSec)

            // 8. 트랙 등록 API 호출 -> 서버 응답이 course로 들어옴
            const course = await createGpsCourse({
                courseName: title.trim(),
                description: description.trim() || null,    // 비어있으면 보내지 않음
                photoKey,
                courseType: isLoop ? 'LOOP' : 'ONE_WAY',    // 기록 중 순환 판정 결과
                distanceM,  // 정제한 경로의 거리 (정제로 1km 밑이 됐으면 1km)
                path,
                thumbnailKey,
                startedAt,
                endedAt,
                elapsedSec,
                ...toTagRequest(tags),  // 고른 태그 펼쳐 넣기 (안 고른 칸은 빠짐)
            })

            // 9. 서버 응답을 화면에 -> 결과 창에 자치구/완주 수 표시
            clearCourseDraftBackup()
            setCreatedCourse(course)
        } catch (error) {
            // 서버 에러 message(예: COURSE_LOCATION_NOT_FOUND -> 화면 문구, 표에 없으면 기본 문구)
            setErrorMessage(getErrorMessage(error, GPS_COURSE_ERROR_MESSAGES, '코스를 만들지 못했어요. 잠시 후 다시 시도해 주세요.'))
        } finally {
            setSaving(false)    // 성공이든 실패든 잠금 풀기
        }
    }

    // ==== 그리기 코스를 서버에 저장 ====
    // [부름] 썸네일 만들기 -> S3 업로드 (썸네일 필수, 사진 선택) -> 그리기 등록 API
    // [받음] createDrawCourse가 돌려준 서버 응답이 course 변수로 들어옴
    // [씀] setCreatedCourse(course) -> 결과 창에 표시
    const submitDrawCourse = async () => {
        setSaving(true)
        setErrorMessage(null)
        try {
            // 1. 보낼 경로 + 거리: 서버는 이 경로로 잰 길이가 distanceM의 90~101%여야 통과
            const path = toDrawCoursePath(points)
            const distanceM = Math.round(getTotalDistanceKm(
              path.map(({latitude, longitude}) => ({lat: latitude, lng: longitude})), // getTotalDistanceKm은 { lat, lng }를 받음
            ) * 1000)

            // 서버 최소 거리 미달이면 이미지를 올리기 전에 멈춤 (화면 거리와 직선 거리 합이 조금 다를 수 있음)
            if (distanceM < MIN_DRAW_COURSE_KM * 1000) {
                setErrorMessage(DRAW_COURSE_ERROR_MESSAGES['Bad Request - COURSE_DISTANCE_TOO_SHORT'])
                return
            }

            // 2. 지도 + 경로 그림 -> jpg 파일 -> S3 업로드 -> thumbnailKey
            const thumbnailFile = await createCourseThumbnailFile(points, { isLoop })
            const thumbnailKey = await uploadImage(thumbnailFile, IMAGE_PURPOSE.COURSE_THUMBNAIL)

            // 3. 사진은 골랐을 때만 업로드 -> photoKey, 없으면 null
            const photoKey = photoFile ? await uploadImage(photoFile, IMAGE_PURPOSE.COURSE) : null

            // 4. 그리기 등록 API 호출 -> 서버 응답이 course로 들어옴
            const course = await createDrawCourse({
                courseName: title.trim(),
                description: description.trim() || null,  // 비어있으면 보내지 않음
                photoKey,
                courseType: isLoop ? 'LOOP' : 'ONE_WAY', // 출발 지점으로 이어서 순환을 완성했는지
                distanceM,
                path,
                thumbnailKey,
                ...toTagRequest(tags),   // 고른 태그 → { terrainTagId, surfaceTagId, restroomTagId, etcTag } 펼쳐 넣기 (안 고른 칸은 빠짐)
            })

            // 5. 서버 응답을 화면에
            clearCourseDraftBackup()
            setCreatedCourse(course)
        } catch (error) {
            setErrorMessage(getErrorMessage(error, DRAW_COURSE_ERROR_MESSAGES, '코스를 만들지 못했어요. 잠시 후 다시 시도해 주세요.'))
        } finally {
            setSaving(false)    // 성공이든 실패든 잠금 풀기
        }
    }

    // ==== [코스 생성] 버튼 (form 제출) ====
    const handleSubmit = (e) => {
        e.preventDefault()  // 폼 제출 시 페이지가 새로고침되는 기본 동작 막기
        if (method === 'gps') submitGpsCourse() // GPS -> 서버
        else submitDrawCourse() // 그리기 -> 서버
    }

    // 결과 창 닫기 / [코스 목록으로] -> 코스 목록 (최신순이라 방금 만든 코스가 맨 위)
    const goToCourseList = () =>
        navigate(PATHS.COURSE_LIST, {replace: true})
    // constants/navigation.js에 화면 주소를 모아 둔 목록(PATHS)이 있음
    // replace: true -> 지금 화면(코스 확인)을 방문 기록에서 새 화면으로 바꿔치기
    //                 뒤로 가기를 눌러도 저장이 끝난 이 화면으로 돌아오지 않음 (코스 중복 생성 방지)

    return (
        <>
            <SubHeader title="코스 확인"/>
            <form className={styles.form} onSubmit={handleSubmit}>
                {/* 코스 썸네일: 경로 지도 + 다시 그리기 + 지역/거리*/}
                <div className={styles.thumbnail}>
                    <KakaoRouteMap points={points} markers={markers} offsetLine={method === 'draw'} isLoop={isLoop} fitRoute/>
                    <Button variant="white" size="sm" leftIcon="edit" to={retryPath} replace className={styles.retry}>
                        {method === 'draw' ? '다시 그리기' : '다시 기록하기'}
                    </Button>
                    <span className={styles.info}>
            서울 {district ?? ''} / {distanceKm.toFixed(2)}km
          </span>
                </div>

                {/* 최대 글자 수를 서버 규칙과 같은 상수로 */}
                <Input label="코스 이름" placeholder="예) 여의도 한강공원 5km" maxLength={MAX_COURSE_NAME} value={title}
                       onChange={(e) => setTitle(e.target.value)}/>

                {/* 설명 최대 100자 (서버는 100자 넘으면 400으로 거절) */}
                <TextArea
                    label="코스 설명"
                    placeholder="코스의 특징, 출발 지점 등을 적어주세요."
                    maxLength={MAX_COURSE_DESCRIPTION}
                    value={description}
                    onChange={(e) => setDescription(e.target.value)}
                    className={styles.description}
                />

                <section className={styles.section}>
                    <h3 className={styles.label}>이미지 등록</h3>
                    {/* onChange에서 파일도 기억, JPG/PNG만 */}
                    <ImagePicker images={images} onChange={handleImagesChange} max={1}
                                 accept={IMAGE_ACCEPT}/>
                </section>

                <section className={styles.section}>
                    <h3 className={styles.label}>태그</h3>
                    <CourseTagPicker value={tags} onChange={setTags}/>
                </section>

                {/* 저장 실패 문구 (submitGpsCourse, submitDrawCourse에서 채움) */}
                {errorMessage && <Notice title="코스를 만들지 못했어요">{errorMessage}</Notice>}

                {/* 저장 중에는 잠금 + 문구 변경 */}
                <Button type="submit" size="lg" fullWidth disabled={!title.trim() || saving}>
                    {saving ? '코스를 만드는 중...' : '코스 생성'}
                </Button>
            </form>

        {/* 결과 창: 서버 응답 CourseCreateResponse를 보여주는 곳
         (createdCourse가 있으면 열림) */}
            <Modal
                open={Boolean(createdCourse)}
                onClose={goToCourseList}
                title="코스가 만들어졌어요"
                footer={
                    <Button size="lg" fullWidth onClick={goToCourseList}>코스 목록으로</Button>
                }
            >
                {createdCourse && (
                    <p>
                        <strong>{createdCourse.courseName}</strong>
                        <br />
                        지역: {(createdCourse.locationName)} {/* 서버가 경로로 판정한 자치구 */}
                        <br />
                        거리: {(createdCourse.distanceM / 1000).toFixed(2)}km
                        {/* GPS 코스는 서버가 1로 시작 (만든 사람 = 첫 완주자). 그리기 코스는 아직 뛴 사람이 없어서(0명) 보여주지 않음 */}
                        {method === 'gps' && (
                            <>
                                <br />
                                완주: {createdCourse.completionCount}명 (내가 첫 완주자예요)
                            </>
                        )}
                    </p>
                )}
            </Modal>
        </>
    )
}
