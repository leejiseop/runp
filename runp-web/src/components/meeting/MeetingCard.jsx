import { Link } from 'react-router-dom'
import { Card } from '@/components/common'
import Icon from '@/components/icons/Icon'
import { meetingRoomPath } from '@/constants/navigation'
import { formatMeetingDay, getAmPm } from '@/utils/meeting'
import styles from './MeetingCard.module.css'

/**
 * 모임 카드 (홈 2열 그리드용): [러닝 시작 날짜·시간] [코스명] [인원 · 지역]
 * 모임명은 "코스명 10/30 06:30" 으로 만들어져서 시간과 겹치므로 코스명을 제목으로 써요.
 * 카드 아무 곳이나 누르면 모임방으로 이동합니다.
 * @param crew          모임 목록 API(GET /api/crews/crewsList)의 crews[] 항목
 * @param showLocation  자치구 이름도 보여줄지 (서울 전체에서 고른 목록일 때)
 */
export default function MeetingCard({ crew, showLocation = false }) {
  // crewDate 는 서울 시간 "2026-10-25T07:30:00" → 날짜·시간을 글자 그대로 잘라 써요
  const date = crew.crewDate.slice(0, 10)
  const time = crew.crewDate.slice(11, 16)

  return (
    <Card className={styles.card}>
      <p className={styles.day}>
        {formatMeetingDay(date)} {getAmPm(time)}
      </p>
      <p className={styles.time}>{time} 출발</p>
      <h3 className={styles.title}>
        <Link to={meetingRoomPath(crew.crewId)} className={styles.link}>
          {crew.courseName}
        </Link>
      </h3>
      <p className={styles.meta}>
        <Icon name="user" size={14} />
        <strong className={styles.count}>
          {crew.currentParticipants}/{crew.maxParticipants}명
        </strong>
        {showLocation && <span className={styles.location}>· {crew.locationName}</span>}
      </p>
    </Card>
  )
}
