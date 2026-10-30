import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { PageTitle } from '@/components/common'
import Icon from '@/components/icons/Icon'
import LocationConsentModal from '@/components/terms/LocationConsentModal'
import { PATHS } from '@/constants/navigation'
import useLocationConsent from '@/hooks/useLocationConsent'
import useCourseDraftStore from '@/stores/useCourseDraftStore'
import styles from './CourseCreatePage.module.css'

// needsLocation: 내 위치를 쓰는 방법 → 위치기반서비스 이용약관에 동의해야 시작할 수 있어요
const METHOD_OPTIONS = [
  {
    to: PATHS.COURSE_GPS_READY,
    icon: 'route',
    title: 'GPS 기반 코스 생성',
    description: '직접 달리면서 이동한 경로를 그대로 코스로 만들어요. 실제로 달린 길이라 정확해요.',
    needsLocation: true,
  },
  {
    to: PATHS.COURSE_DRAW,
    icon: 'edit',
    title: '코스 직접 그리기',
    description: '지도에서 지점을 하나씩 찍어 경로를 그려요. 달리기 전에 미리 코스를 계획할 때 좋아요.',
  },
]

/** 코스 생성 탭: 만드는 방법 선택 */
export default function CourseCreatePage() {
  const navigate = useNavigate()
  const resetDraft = useCourseDraftStore((state) => state.reset)
  const locationConsent = useLocationConsent()
  const [consentTarget, setConsentTarget] = useState(null) // 동의 후 이동할 주소

  // 새로 만들기 시작: 이전에 그리던 경로 비우기
  // 위치 동의가 필요하면 이 화면에서 동의 모달을 띄우고, 동의하면 이어서 이동해요
  // (동의 여부를 아직 불러오는 중이거나 실패했으면 그대로 이동하고, 다음 화면의 RequireLocationConsent 가 다시 확인해요)
  const handleSelect = (event, option) => {
    if (option.needsLocation && locationConsent.status === 'needed') {
      event.preventDefault()
      setConsentTarget(option.to)
      return
    }
    resetDraft()
  }

  return (
    <>
      <PageTitle title="코스 만들기" description="어떤 방법으로 코스를 만들까요?" />
      <ul className={styles.options}>
        {METHOD_OPTIONS.map((option) => (
          <li key={option.title}>
            <Link to={option.to} onClick={(event) => handleSelect(event, option)} className={styles.option}>
              <span className={styles.icon}>
                <Icon name={option.icon} size={28} />
              </span>
              <span className={styles.text}>
                <strong className={styles.title}>{option.title}</strong>
                <span className={styles.description}>{option.description}</span>
              </span>
              <Icon name="chevronRight" size={20} className={styles.chevron} />
            </Link>
          </li>
        ))}
      </ul>

      <LocationConsentModal
        open={consentTarget !== null}
        onClose={() => setConsentTarget(null)}
        onAgree={locationConsent.agree}
        onAgreed={() => {
          resetDraft()
          navigate(consentTarget)
        }}
      />
    </>
  )
}
