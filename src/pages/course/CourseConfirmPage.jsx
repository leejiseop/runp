import { useEffect, useState } from 'react'
import { Navigate, useNavigate, useSearchParams } from 'react-router-dom'
import { Button, ImagePicker, Input, TagChip, TextArea } from '@/components/common'
import SubHeader from '@/components/layout/SubHeader'
import LiveRouteMap from '@/components/meeting/LiveRouteMap'
import { COURSE_TAG_GROUPS } from '@/constants/courseTags'
import { PATHS } from '@/constants/navigation'
import useCourseDraftStore from '@/stores/useCourseDraftStore'
import useCourseStore from '@/stores/useCourseStore'
import useRunRecordStore from '@/stores/useRunRecordStore'
import { getTotalDistanceKm } from '@/utils/geo'
import { getDistrictName } from '@/utils/loadKakaoMap'
import styles from './CourseConfirmPage.module.css'

/**
 * 코스 확인 (/courses/new/confirm?method=draw | gps)
 * 그린 경로(useCourseDraftStore)를 확인하고 이름·설명·이미지·태그를 입력해 코스를 만들어요.
 * GPS 방식도 경로만 useCourseDraftStore에 넣으면 이 화면을 그대로 써요.
 */
export default function CourseConfirmPage() {
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const method = searchParams.get('method') === 'gps' ? 'gps' : 'draw'
  const points = useCourseDraftStore((state) => state.points)
  const addCourse = useCourseStore((state) => state.addCourse)
  const addCompletion = useCourseStore((state) => state.addCompletion)
  const linkLatestRecord = useRunRecordStore((state) => state.linkLatestRecord)

  const [title, setTitle] = useState('')
  const [description, setDescription] = useState('')
  const [images, setImages] = useState([]) // 최대 1장
  const [tags, setTags] = useState([])
  const [district, setDistrict] = useState(null) // 출발점의 구 이름 (예: 영등포구)

  // 출발점 좌표로 구 이름 찾기 (카카오 주소 변환)
  useEffect(() => {
    if (points.length === 0) return
    let isLeaving = false
    getDistrictName(points[0]).then((name) => {
      if (!isLeaving) setDistrict(name)
    })
    return () => {
      isLeaving = true
    }
  }, [points])

  // 경로가 없으면(새로고침 등) 다시 그리러 보내요
  const retryPath = method === 'draw' ? PATHS.COURSE_DRAW : PATHS.COURSE_GPS_READY
  if (points.length < 2) return <Navigate to={retryPath} replace />

  const distanceKm = getTotalDistanceKm(points)

  // 태그 고르기: 하나만 고르는 그룹은 같은 그룹의 다른 태그를 빼고 새로 넣어요
  const toggleTag = (group, tag) => {
    if (tags.includes(tag)) setTags(tags.filter((t) => t !== tag))
    else if (group.multiple) setTags([...tags, tag])
    else setTags([...tags.filter((t) => !group.tags.includes(t)), tag])
  }

  const handleSubmit = (e) => {
    e.preventDefault()
    const newCourseId = addCourse({
      title: title.trim(),
      description: description.trim(),
      district: district ?? '위치 미확인',
      points,
      distanceKm,
      tags,
      imageUrl: images[0] ?? null,
    })
    // GPS로 만든 코스 = 내가 첫 완주자: 방금 저장한 러닝 기록을 이 코스에 연결하고 완주 수 +1
    if (method === 'gps') {
      linkLatestRecord(newCourseId)
      addCompletion(newCourseId)
    }
    // 코스 목록은 기본 최신순이라 방금 만든 코스가 맨 위에 보여요
    // (그린 경로는 여기서 지우지 않아요 — 지우면 위의 '경로 없음' 규칙 때문에 그리기 화면으로 가버려요.
    //  새로 그리기를 시작할 때 CourseCreatePage에서 지워요)
    navigate(PATHS.COURSE_LIST, { replace: true })
  }

  return (
    <>
      <SubHeader title="코스 확인" />
      <form className={styles.form} onSubmit={handleSubmit}>
        {/* 코스 썸네일 */}
        <div className={styles.thumbnail}>
          <LiveRouteMap positions={points} height={220} />
          <Button variant="white" size="sm" leftIcon="edit" to={retryPath} replace className={styles.retry}>
            {method === 'draw' ? '다시 그리기' : '다시 기록하기'}
          </Button>
          <span className={styles.info}>
            서울 {district ?? ''} / {distanceKm.toFixed(2)}km
          </span>
        </div>

        <Input label="코스 이름" placeholder="예) 여의도 한강공원 5km" maxLength={30} value={title} onChange={(e) => setTitle(e.target.value)} />

        <TextArea
          label="코스 설명"
          placeholder="코스의 특징, 출발 지점 등을 적어주세요."
          maxLength={200}
          value={description}
          onChange={(e) => setDescription(e.target.value)}
          className={styles.description}
        />

        <section className={styles.section}>
          <h3 className={styles.label}>이미지 등록</h3>
          <ImagePicker images={images} onChange={setImages} max={1} />
        </section>

        <section className={styles.section}>
          <h3 className={styles.label}>태그</h3>
          {COURSE_TAG_GROUPS.map((group) => (
            <div key={group.name} className={styles.tagGroup}>
              <span className={styles.tagGroupName}>{group.name}</span>
              <div className={styles.tags}>
                {group.tags.map((tag) => (
                  <TagChip key={tag} label={tag} selected={tags.includes(tag)} onClick={() => toggleTag(group, tag)} />
                ))}
              </div>
            </div>
          ))}
        </section>

        <Button type="submit" size="lg" fullWidth disabled={!title.trim()}>
          코스 생성
        </Button>
      </form>
    </>
  )
}
