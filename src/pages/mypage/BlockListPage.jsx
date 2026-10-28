import { useState } from 'react'
import { Link, Navigate } from 'react-router-dom'
import { Avatar, Button, Card, EmptyState, Modal, Notice } from '@/components/common'
import Icon from '@/components/icons/Icon'
import SubHeader from '@/components/layout/SubHeader'
import { courseDetailPath, PATHS } from '@/constants/navigation'
import useAuthStore from '@/stores/useAuthStore'
import useBlockStore from '@/stores/useBlockStore'
import { getCourse } from '@/stores/useCourseStore'
import { formatMeetingDate } from '@/utils/meeting'
import styles from './BlockListPage.module.css'

/** "2026-10-12" → "2026.10.12" */
const formatDotDate = (date) => date.replaceAll('-', '.')

/** 차단 목록: 마이페이지 [차단 목록 관리]에서 들어와요 (/mypage/blocks) */
export default function BlockListPage() {
  const isLoggedIn = useAuthStore((state) => state.user !== null)
  const blocks = useBlockStore((state) => state.blocks)
  const unblock = useBlockStore((state) => state.unblock)
  const [target, setTarget] = useState(null) // 차단 해제를 확인 중인 항목

  // 로그인 전에 주소로 바로 들어온 경우
  if (!isLoggedIn) return <Navigate to={PATHS.LOGIN} replace />

  const closeModal = () => setTarget(null)
  const confirmUnblock = () => {
    unblock(target.id)
    closeModal()
  }

  return (
    <>
      <SubHeader title="차단 목록" />

      <div className={styles.notice}>
        <Notice tone="info" title="차단한 러너와 같은 모임에 들어가면 알려드려요">
          닉네임은 모임마다 바뀌어서, 함께 뛴 코스와 날짜로 구분해요.
        </Notice>
      </div>

      {blocks.length === 0 ? (
        <EmptyState icon="users" title="차단한 러너가 없어요" description="모임에서 불편했던 러너를 차단하면 여기에 모여요." />
      ) : (
        <section>
          <p className={styles.count}>
            차단한 러너 <strong>{blocks.length}</strong>명
          </p>
          <ul className={styles.list}>
            {blocks.map((block) => (
              <BlockItem key={block.id} block={block} onUnblock={() => setTarget(block)} />
            ))}
          </ul>
        </section>
      )}

      <Modal
        open={target !== null}
        onClose={closeModal}
        title="차단을 해제할까요?"
        footer={
          <div className={styles.modalButtons}>
            <Button variant="outline" fullWidth onClick={closeModal}>
              취소
            </Button>
            <Button fullWidth onClick={confirmUnblock}>
              차단 해제
            </Button>
          </div>
        }
      >
        {target && (
          <p className={styles.modalText}>
            {getCourse(target.courseId)?.title}에서 함께 뛴 &lsquo;{target.nickname}&rsquo; 님과 다시 같은 모임에서 만날 수 있어요.
          </p>
        )}
      </Modal>
    </>
  )
}

/** 차단한 러너 한 명: 당시 닉네임 · 함께 뛴 코스 · 함께 뛴 날 · 차단한 날 · [차단 해제] */
function BlockItem({ block, onUnblock }) {
  const course = getCourse(block.courseId)

  return (
    <li>
      <Card className={styles.item}>
        <Avatar name={block.nickname} />
        <div className={styles.body}>
          <p className={styles.nickname}>{block.nickname}</p>
          {course ? (
            <Link to={courseDetailPath(course.id)} className={styles.course}>
              <Icon name="route" size={14} />
              {course.title}
            </Link>
          ) : (
            <p className={styles.course}>삭제된 코스</p>
          )}
          <p className={styles.meta}>
            함께 뛴 날 {formatMeetingDate(block.ranDate, block.ranTime)}
            <span className={styles.dot} aria-hidden="true">
              ·
            </span>
            차단 {formatDotDate(block.blockedAt)}
          </p>
        </div>
        <Button variant="outline" size="sm" onClick={onUnblock} aria-label={`${block.nickname} 차단 해제`}>
          차단 해제
        </Button>
      </Card>
    </li>
  )
}
