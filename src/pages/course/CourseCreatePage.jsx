import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { Button, Modal, PageTitle } from '@/components/common'
import Icon from '@/components/icons/Icon'
import LocationConsentModal from '@/components/terms/LocationConsentModal'
import { PATHS } from '@/constants/navigation'
import { RESUME_RADIUS_M } from '@/hooks/useGpsCourseRecorder'
import useLocationConsent from '@/hooks/useLocationConsent'
import useCourseDraftStore, { getDrawDistanceKm } from '@/stores/useCourseDraftStore'
import { clearCourseDraftBackup, loadCourseDraftBackup } from '@/utils/courseDraftBackup'
import { getTotalDistanceKm } from '@/utils/geo'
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

/** 임시저장 요약: "1.24km · 11월 3일 오후 2:30" */
const getBackupSummary = (backup) => {
  const distanceKm = backup.method === 'gps' ? getTotalDistanceKm(backup.points) : getDrawDistanceKm(backup.segments)
  const savedAt = new Date(backup.savedAt).toLocaleString('ko-KR', { month: 'long', day: 'numeric', hour: 'numeric', minute: '2-digit' })
  return `${distanceKm.toFixed(2)}km · ${savedAt}`
}

/**
 * 코스 생성 탭: 만드는 방법 선택
 * 만들던 코스의 임시저장이 있으면 먼저 이어할지 물어봐요 (utils/courseDraftBackup.js).
 * 안내창을 닫아도 임시저장은 남아요 — 방법을 고르면 다시 물어봐서, 모르고 덮어쓰지 않게 해요
 */
export default function CourseCreatePage() {
  const navigate = useNavigate()
  const resetDraft = useCourseDraftStore((state) => state.reset)
  const locationConsent = useLocationConsent()
  const [consentTarget, setConsentTarget] = useState(null) // 동의 후 이동할 주소
  const restoreDraft = useCourseDraftStore((state) => state.restore)
  const [backup, setBackup] = useState(loadCourseDraftBackup) // 이어할 수 있는 임시저장
  const [isBackupPromptOpen, setIsBackupPromptOpen] = useState(true)

  const resumeBackup = () => {
    restoreDraft(backup)
    navigate(backup.method === 'gps' ? PATHS.COURSE_GPS_RECORD : PATHS.COURSE_DRAW)
  }
  const discardBackup = () => {
    clearCourseDraftBackup()
    resetDraft()
    setBackup(null)
  }

  // 새로 만들기 시작: 이전에 그리던 경로 비우기
  // 위치 동의가 필요하면 이 화면에서 동의 모달을 띄우고, 동의하면 이어서 이동해요
  // (동의 여부를 아직 불러오는 중이거나 실패했으면 그대로 이동하고, 다음 화면의 RequireLocationConsent 가 다시 확인해요)
  const handleSelect = (event, option) => {
    if (backup) {
      event.preventDefault()
      setIsBackupPromptOpen(true)
      return
    }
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

      {backup && (
        <Modal
          open={isBackupPromptOpen}
          onClose={() => setIsBackupPromptOpen(false)}
          title={backup.method === 'gps' ? '기록 중이던 코스가 있어요' : '그리던 코스가 있어요'}
          footer={
            <div className={styles.backupButtons}>
              <Button variant="outline" fullWidth onClick={discardBackup}>
                새로 시작
              </Button>
              <Button fullWidth onClick={resumeBackup}>
                이어하기
              </Button>
            </div>
          }
        >
          <p className={styles.backupText}>
            {getBackupSummary(backup)}
            {backup.method === 'gps' && (
              <>
                <br />
                일시정지 상태로 이어져요. 마지막 지점 {RESUME_RADIUS_M}m 안에서 재시작할 수 있어요.
              </>
            )}
          </p>
        </Modal>
      )}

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
