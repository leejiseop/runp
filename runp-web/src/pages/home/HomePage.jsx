import { useEffect, useEffectEvent, useState } from 'react'
import { getCourses } from '@/api/courses'
import { getCrews } from '@/api/crews'
import { Button, EmptyState, MapAttribution, SectionHeader } from '@/components/common'
import CourseCard from '@/components/course/CourseCard'
import MeetingCard from '@/components/meeting/MeetingCard'
import LocationConsentModal from '@/components/terms/LocationConsentModal'
import { PATHS } from '@/constants/navigation'
import useLocationConsent from '@/hooks/useLocationConsent'
import useMyDistrict from '@/hooks/useMyDistrict'
import { toCourseCard } from '@/utils/course'
import styles from './HomePage.module.css'

const RECOMMENDED_COURSE_COUNT = 2 // 추천 코스 개수 (2열 × 1줄)
const RECRUITING_CREW_COUNT = 2 // 모집 중 모임 개수 (2열 × 1줄)

// 두 목록 모두 locationCode 가 없으면(내 자치구를 모를 때) 서울 전체에서 골라요

// 좋아요 많은 순
const fetchRecommendedCourses = (locationCode) =>
  getCourses({ locationCode, sort: 'LIKE', size: RECOMMENDED_COURSE_COUNT }).then((data) => data.courses.map(toCourseCard))

// 출발이 임박한 순서로, 정원이 찬 모임은 빼고 받아요 (자치구는 모임 코스의 자치구 기준)
const fetchRecruitingCrews = (locationCode) =>
  getCrews({ locationCode, sort: 'START_ASC', includeFull: false, size: RECRUITING_CREW_COUNT }).then((data) => data.crews)

/**
 * 홈 목록 하나 불러오기
 * 홈 탭이 다시 보일 때마다 effect 가 다시 돌아서 새로 불러와요 (TabPanels 의 Activity). 그동안은 이전 목록을 그대로 보여줘요.
 * @param enabled    false 면 부르지 않아요 (위치 동의·자치구 확인 중)
 * @param reloadKey  바뀌면 다시 불러와요 (내 자치구)
 * @returns { items, status(loading | idle | error), retry }
 */
function useHomeList(fetchList, { enabled = true, reloadKey } = {}) {
  const [items, setItems] = useState([])
  const [status, setStatus] = useState('loading')
  const [attempt, setAttempt] = useState(0) // 다시 시도할 때마다 +1

  const load = useEffectEvent((isIgnored) => {
    fetchList()
      .then((list) => {
        if (isIgnored()) return
        setItems(list)
        setStatus('idle')
      })
      .catch(() => !isIgnored() && setStatus('error'))
  })
  useEffect(() => {
    if (!enabled) return
    let ignore = false
    load(() => ignore)
    return () => {
      ignore = true
    }
  }, [enabled, reloadKey, attempt])

  const retry = () => {
    setStatus('loading')
    setAttempt((n) => n + 1)
  }

  return { items, status, retry }
}

export default function HomePage() {
  // 추천 코스·모집 중 모임: 위치기반서비스 약관에 동의했으면 내 위치의 자치구에서, 아니면(로그인 전·미동의·위치를 못 찾음) 서울 전체에서
  const locationConsent = useLocationConsent()
  const [consentOpen, setConsentOpen] = useState(false)
  const myDistrict = useMyDistrict(locationConsent.status === 'agreed')
  const district = myDistrict.location
  const locationCode = district?.locationCode
  const listOptions = {
    // 동의 여부·자치구를 확인하는 동안은 기다려요 (서울 전체를 먼저 보여줬다가 바뀌지 않게)
    enabled: locationConsent.status !== 'loading' && myDistrict.status === 'done',
    reloadKey: locationCode,
  }
  const courses = useHomeList(() => fetchRecommendedCourses(locationCode), listOptions)
  const crews = useHomeList(() => fetchRecruitingCrews(locationCode), listOptions) // 로그인 전에도 보여줘요
  const scopeLabel = district ? `내 위치 · ${district.locationName}` : '서울 전체'

  return (
    <div className={styles.page}>
      <section className={styles.hero}>
        <span className={styles.heroChip}>지금, 새로운 러닝을 시작해보세요</span>
        <h1 className={styles.heroTitle}>
          나만의 러닝 코스를 만들고
          <br />
          함께 뛸 사람을 모집해요!
        </h1>
        <Button variant="white" size="lg" to={PATHS.COURSE_CREATE} rightIcon="chevronRight">
          코스 만들기
        </Button>
        <svg className={styles.heroRoute} viewBox="0 0 120 120" aria-hidden="true">
          <path d="M20 100 C10 70 50 75 55 55 S90 40 95 15" stroke="#fff" strokeWidth="5" fill="none" strokeLinecap="round" opacity="0.9" />
          <circle cx="20" cy="100" r="7" fill="#fff" />
          <circle cx="95" cy="15" r="8" fill="#fff" />
          <circle cx="95" cy="15" r="4" fill="#2563eb" />
        </svg>
      </section>

      <section>
        <SectionHeader title="추천 코스" moreTo={PATHS.COURSE_LIST} />
        <p className={styles.caption}>
          <span>{scopeLabel} · 좋아요 많은 순</span>
          {locationConsent.status === 'needed' && (
            <button type="button" className={styles.captionButton} onClick={() => setConsentOpen(true)}>
              내 위치로 보기
            </button>
          )}
        </p>
        <HomeListState
          list={courses}
          icon="route"
          target="코스를"
          emptyTitle={district ? `${district.locationName}에 등록된 코스가 아직 없어요` : '아직 등록된 코스가 없어요'}
        />
        {courses.items.length > 0 && (
          <>
            <div className={styles.grid}>
              {courses.items.map((course) => (
                <CourseCard key={course.id} course={course} />
              ))}
            </div>
            <MapAttribution />
          </>
        )}
      </section>

      <section>
        <SectionHeader title="지금 모집 중인 러닝메이트" moreTo={PATHS.MEETING_LIST} />
        <p className={styles.caption}>{scopeLabel} · 출발 임박순</p>
        <HomeListState
          list={crews}
          icon="users"
          target="모임을"
          emptyTitle={district ? `${district.locationName}에 지금 모집 중인 모임이 없어요` : '지금 모집 중인 모임이 없어요'}
        />
        {crews.items.length > 0 && (
          <div className={styles.grid}>
            {crews.items.map((crew) => (
              <MeetingCard key={crew.crewId} crew={crew} showLocation={!district} />
            ))}
          </div>
        )}
      </section>

      {/* 동의하면 locationConsent.status 가 agreed 로 바뀌어 내 자치구의 코스·모임을 다시 불러와요 */}
      <LocationConsentModal
        open={consentOpen}
        onClose={() => setConsentOpen(false)}
        onAgree={locationConsent.agree}
        onAgreed={() => setConsentOpen(false)}
      />
    </div>
  )
}

/** 목록이 비어 있을 때의 안내 (불러오는 중 · 실패 · 없음). 목록이 있으면 아무것도 안 그려요 */
function HomeListState({ list, icon, target, emptyTitle }) {
  if (list.items.length > 0) return null
  if (list.status === 'loading') return <p className={styles.status}>{target} 불러오는 중이에요…</p>
  if (list.status === 'error') {
    return (
      <EmptyState
        icon={icon}
        title={`${target} 불러오지 못했어요`}
        action={
          <Button variant="outline" size="sm" onClick={list.retry}>
            다시 시도
          </Button>
        }
      />
    )
  }
  return <EmptyState icon={icon} title={emptyTitle} />
}
