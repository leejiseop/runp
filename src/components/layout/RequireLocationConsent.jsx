import { useState } from 'react'
import { Outlet, useNavigate } from 'react-router-dom'
import { Button } from '@/components/common'
import LocationConsentModal from '@/components/terms/LocationConsentModal'
import useLocationConsent from '@/hooks/useLocationConsent'
import styles from './RequireLocationConsent.module.css'

/**
 * 위치를 쓰는 화면(GPS 코스 생성, 모임 러닝)을 감싸요 (App.jsx 에서 RequireLogin 안쪽 Route 로 감싸서 사용)
 * 위치기반서비스 이용약관에 동의하기 전에는 화면을 그리지 않아서 위치도 읽지 않아요 (브라우저 위치 권한 요청도 뜨지 않음).
 * 보통은 이전 화면의 버튼에서 동의를 받고 들어오고, 주소로 바로 들어온 경우에만 여기서 동의 모달이 떠요.
 */
export default function RequireLocationConsent() {
  const navigate = useNavigate()
  const { status, agree, retry } = useLocationConsent()
  const [modalOpen, setModalOpen] = useState(true) // 들어오자마자 한 번 띄워요

  if (status === 'agreed') return <Outlet />
  if (status === 'loggedOut') return null // RequireLogin 이 먼저 막아요

  return (
    <>
      <div className={styles.wrap}>
        {status === 'loading' && <p className={styles.description}>위치 정보 이용 동의를 확인하고 있어요…</p>}
        {status === 'error' && (
          <>
            <p className={styles.title}>동의 여부를 확인하지 못했어요</p>
            <Button variant="outline" onClick={retry} className={styles.button}>
              다시 시도
            </Button>
          </>
        )}
        {status === 'needed' && (
          <>
            <p className={styles.title}>위치 정보 이용 동의가 필요해요</p>
            <p className={styles.description}>위치기반서비스 이용약관에 동의하면 바로 시작할 수 있어요.</p>
            <div className={styles.buttons}>
              <Button variant="outline" onClick={() => navigate(-1)}>
                돌아가기
              </Button>
              <Button onClick={() => setModalOpen(true)}>동의하기</Button>
            </div>
          </>
        )}
      </div>
      {/* 모달은 .wrap 밖에 둬요: .wrap(position: fixed) 안에 있으면 z-index 가 그 안에서만 통해서 하단 탭 아래에 깔리고 버튼이 가려져요 */}
      {/* 동의하면 status 가 agreed 로 바뀌어 원래 화면(Outlet)이 그려져요 */}
      {status === 'needed' && (
        <LocationConsentModal open={modalOpen} onClose={() => setModalOpen(false)} onAgree={agree} onAgreed={() => {}} />
      )}
    </>
  )
}
