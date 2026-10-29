import { useEffect, useState } from 'react'
import { Link, Navigate } from 'react-router-dom'
import { getErrorMessage } from '@/api/client'
import { agreeTerms, getMyConsents, revokeConsent } from '@/api/terms'
import { Badge, Button, Card, EmptyState, Modal, Notice } from '@/components/common'
import SubHeader from '@/components/layout/SubHeader'
import { PATHS, termsPath } from '@/constants/navigation'
import { termsKeyOf } from '@/constants/terms'
import useAuthStore from '@/stores/useAuthStore'
import { formatDotDate } from '@/utils/format'
import styles from './MyTermsPage.module.css'

/** 약관 동의 관리: 마이페이지 [약관 동의 관리]에서 들어와요 (/mypage/terms) */
export default function MyTermsPage() {
  const isLoggedIn = useAuthStore((state) => state.user !== null)

  // 로그인 전에 주소로 바로 들어온 경우
  if (!isLoggedIn) return <Navigate to={PATHS.LOGIN} replace />

  return (
    <>
      <SubHeader title="약관 동의 관리" />
      <div className={styles.notice}>
        <Notice tone="info" title="선택 약관만 동의를 철회할 수 있어요">
          필수 약관 동의를 거두려면 회원 탈퇴를 해 주세요.
        </Notice>
      </div>
      <ConsentList />
    </>
  )
}

/** 약관별 동의 현황 (최신 개정본 기준) — GET /api/members/me/terms */
function ConsentList() {
  const [consents, setConsents] = useState([])
  const [status, setStatus] = useState('loading') // loading | idle | error
  const [busyId, setBusyId] = useState(null) // 동의 요청 중인 개정본 id
  const [actionError, setActionError] = useState('')
  const [revokeTarget, setRevokeTarget] = useState(null) // 철회를 확인 중인 약관

  const applyConsents = (data) => {
    setConsents(data.consents)
    setStatus('idle')
  }

  // StrictMode 에서 두 번 실행돼도 먼저 보낸 응답은 버려요
  useEffect(() => {
    let ignore = false
    getMyConsents()
      .then((data) => !ignore && applyConsents(data))
      .catch(() => !ignore && setStatus('error'))
    return () => {
      ignore = true
    }
  }, [])

  const reload = () =>
    getMyConsents()
      .then(applyConsents)
      .catch(() => setStatus('error'))

  const retry = () => {
    setStatus('loading')
    reload()
  }

  // POST /api/users/me/consents — 409(다른 기기에서 이미 동의)는 성공처럼 새로 불러와요
  const agree = async (consent) => {
    setBusyId(consent.termsRevisionId)
    setActionError('')
    try {
      await agreeTerms([consent.termsRevisionId])
    } catch (error) {
      if (error.status === 400) setActionError('약관이 새 버전으로 바뀌었어요. 바뀐 내용을 확인하고 다시 동의해 주세요.')
      else if (error.status !== 409) setActionError(getErrorMessage(error, {}, '약관에 동의하지 못했어요. 다시 시도해 주세요.'))
    }
    await reload()
    setBusyId(null)
  }

  if (status === 'loading') return <p className={styles.status}>약관 동의 내역을 불러오는 중이에요…</p>

  if (status === 'error') {
    return (
      <EmptyState
        icon="file"
        title="약관 동의 내역을 불러오지 못했어요"
        action={
          <Button variant="outline" size="sm" onClick={retry}>
            다시 시도
          </Button>
        }
      />
    )
  }

  if (consents.length === 0) return <EmptyState icon="file" title="등록된 약관이 없어요" />

  return (
    <section>
      {actionError && (
        <p className={styles.formError} role="alert">
          {actionError}
        </p>
      )}
      <ul className={styles.list}>
        {consents.map((consent) => (
          <ConsentItem
            key={consent.type}
            consent={consent}
            busy={busyId === consent.termsRevisionId}
            onAgree={() => agree(consent)}
            onRevoke={() => setRevokeTarget(consent)}
          />
        ))}
      </ul>

      <RevokeModal
        consent={revokeTarget}
        onClose={() => setRevokeTarget(null)}
        onDone={async () => {
          setRevokeTarget(null)
          await reload()
        }}
      />
    </section>
  )
}

/** 동의 상태 한 줄 설명 */
const describe = (consent) => {
  if (consent.agreed) return `${formatDotDate(consent.agreedAt)} 동의 · 버전 ${consent.version}`
  if (consent.revokedAt) return `${formatDotDate(consent.revokedAt)} 동의 철회`
  // 철회하지 않았는데 agreed 가 false 면 이전 버전에만 동의한 상태예요
  if (consent.agreedVersion) return `새 버전 ${consent.version}이 나왔어요 (버전 ${consent.agreedVersion}에 동의)`
  return '동의하지 않았어요'
}

/** 약관 하나: 제목 · 필수/선택 · 동의 상태 · [보기] [동의하기 | 동의 철회] */
function ConsentItem({ consent, busy, onAgree, onRevoke }) {
  const key = termsKeyOf(consent.type)
  const needsAgreement = !consent.agreed
  const canRevoke = consent.agreed && !consent.mandatory

  return (
    <li>
      <Card className={styles.item}>
        <div className={styles.body}>
          <div className={styles.titleRow}>
            <Badge tone={consent.mandatory ? 'primary' : 'gray'} variant="soft">
              {consent.mandatory ? '필수' : '선택'}
            </Badge>
            <p className={styles.title}>{consent.title}</p>
          </div>
          <p className={needsAgreement && consent.mandatory ? styles.metaWarning : styles.meta}>{describe(consent)}</p>
          {key && (
            <Link to={termsPath(key)} className={styles.view}>
              약관 보기
            </Link>
          )}
        </div>
        {needsAgreement && (
          <Button size="sm" onClick={onAgree} disabled={busy}>
            {busy ? '동의 중…' : '동의하기'}
          </Button>
        )}
        {canRevoke && (
          <Button variant="outline" size="sm" onClick={onRevoke}>
            동의 철회
          </Button>
        )}
      </Card>
    </li>
  )
}

/** 선택 약관 동의 철회 확인 → DELETE /api/users/me/consents/{termsRevisionId} */
function RevokeModal({ consent, onClose, onDone }) {
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState('')

  const close = () => {
    setError('')
    onClose()
  }

  const confirm = async () => {
    setSubmitting(true)
    setError('')
    try {
      await revokeConsent(consent.termsRevisionId)
      await onDone()
    } catch (e) {
      // 404: 다른 기기에서 이미 철회한 경우 — 목록만 새로 불러와요
      if (e.status === 404) await onDone()
      else if (e.status === 403) setError('필수 약관은 동의를 철회할 수 없어요.')
      else setError(getErrorMessage(e, {}, '동의를 철회하지 못했어요. 다시 시도해 주세요.'))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <Modal
      open={consent !== null}
      onClose={close}
      title="동의를 철회할까요?"
      footer={
        <div className={styles.modalButtons}>
          <Button variant="outline" fullWidth onClick={close} disabled={submitting}>
            취소
          </Button>
          <Button fullWidth onClick={confirm} disabled={submitting}>
            {submitting ? '철회 중…' : '동의 철회'}
          </Button>
        </div>
      }
    >
      {consent && (
        <p className={styles.modalText}>&lsquo;{consent.title}&rsquo; 동의를 철회해요. 다시 동의하려면 이 화면에서 [동의하기]를 눌러 주세요.</p>
      )}
      {error && (
        <p className={styles.formError} role="alert">
          {error}
        </p>
      )}
    </Modal>
  )
}
