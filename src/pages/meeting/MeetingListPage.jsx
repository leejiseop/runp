import { useState } from 'react'
import { Checkbox, EmptyState, Notice, PageTitle, SelectSheet, Tabs } from '@/components/common'
import AlreadyJoinedModal from '@/components/meeting/AlreadyJoinedModal'
import MeetingListCard from '@/components/meeting/MeetingListCard'
import { ALL_REGIONS, REGION_OPTIONS } from '@/constants/regions'
import { CURRENT_USER } from '@/constants/user'
import { getCourse } from '@/stores/useCourseStore'
import useMeetingStore from '@/stores/useMeetingStore'
import { getDistanceKm } from '@/utils/geo'
import { findMyActiveMeeting, isRecruiting } from '@/utils/meeting'
import styles from './MeetingListPage.module.css'

const SORT_OPTIONS = [
  { value: 'DISTANCE', label: '거리 가까운순' },
  { value: 'UPCOMING', label: '출발 예정순' },
]

/** 출발 일시 문자열 "2026-10-24 06:30" — 문자열 비교만으로 시간 순서가 맞아요 */
const getStartAt = (meeting) => `${meeting.date} ${meeting.time}`

/** 모임 출발 지점(= 코스 출발 지점)까지의 거리(km) */
const getDistanceFromMe = (meeting, myPosition) => {
  const course = getCourse(meeting.courseId)
  return getDistanceKm(myPosition, { lat: course.startLat, lng: course.startLng })
}

export default function MeetingListPage() {
  const allMeetings = useMeetingStore((state) => state.meetings)
  const [region, setRegion] = useState(ALL_REGIONS)
  const [sort, setSort] = useState('UPCOMING')
  const [hideClosed, setHideClosed] = useState(false) // 마감된 모임 제외
  const [myPosition, setMyPosition] = useState(null) // { lat, lng }
  const [locationError, setLocationError] = useState(null)
  const [blockedModalOpen, setBlockedModalOpen] = useState(false) // '이미 참가 중' 안내

  const myMeeting = findMyActiveMeeting(allMeetings, CURRENT_USER.name)

  // 내 위치는 '거리 가까운순'을 처음 눌렀을 때 한 번만 가져와요
  const requestMyPosition = () => {
    if (!navigator.geolocation) {
      setLocationError('이 브라우저는 위치 정보를 지원하지 않아요.')
      return
    }
    setLocationError(null)
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => setMyPosition({ lat: coords.latitude, lng: coords.longitude }),
      () => setLocationError('위치 권한을 허용하면 가까운 모임부터 볼 수 있어요.'),
      { timeout: 10000 },
    )
  }

  const handleSortChange = (value) => {
    setSort(value)
    if (value === 'DISTANCE' && !myPosition) requestMyPosition()
  }

  // TODO: API 연동 시 GET /api/meetings?region=&sort=&lat=&lng= 로 교체
  // 1) 거르기: 내 모임(맨 위에 따로 보여줌) · 종료된 모임 제외 → 지역 → (체크 시) 마감된 모임 제외
  const filtered = allMeetings.filter((meeting) => {
    if (meeting === myMeeting) return false
    if (meeting.status === 'FINISHED') return false
    if (region !== ALL_REGIONS && getCourse(meeting.courseId).district !== region) return false
    if (hideClosed && !isRecruiting(meeting)) return false
    return true
  })

  // 2) 정렬: 출발 예정순 = 출발이 임박한(빠른) 모임이 맨 위
  //    거리 가까운순인데 아직 내 위치를 모르면 출발 예정순으로 보여줘요
  const sortByDistance = sort === 'DISTANCE' && myPosition
  const sorted = [...filtered].sort((a, b) => {
    if (sortByDistance) return getDistanceFromMe(a, myPosition) - getDistanceFromMe(b, myPosition)
    return getStartAt(a).localeCompare(getStartAt(b))
  })

  // 3) 내가 참가 중인 모임은 필터와 상관없이 맨 위에
  const meetings = myMeeting ? [myMeeting, ...sorted] : sorted

  return (
    <>
      <PageTitle title="개설된 모임 목록" description="함께 달릴 러닝메이트를 찾아보세요." />

      <div className={styles.filters}>
        <SelectSheet title="지역 선택" options={REGION_OPTIONS} value={region} onChange={setRegion} className={styles.region} />
        <Tabs variant="chip" items={SORT_OPTIONS} value={sort} onChange={handleSortChange} ariaLabel="정렬" />
      </div>

      <div className={styles.listHeader}>
        <span>
          모임 <strong>{meetings.length}</strong>개
        </span>
        <Checkbox label="마감된 모임 제외" checked={hideClosed} onChange={setHideClosed} />
      </div>

      {sort === 'DISTANCE' && locationError && <Notice title="내 위치를 확인할 수 없어요">{locationError}</Notice>}
      {sort === 'DISTANCE' && !myPosition && !locationError && <p className={styles.status}>내 위치를 확인하고 있어요…</p>}

      {meetings.length === 0 ? (
        <EmptyState icon="users" title="조건에 맞는 모임이 없어요" description="다른 지역을 선택하거나 필터를 바꿔보세요." />
      ) : (
        <ul className={styles.list}>
          {meetings.map((meeting) => (
            <li key={meeting.id}>
              <MeetingListCard
                meeting={meeting}
                distanceFromMe={sortByDistance ? getDistanceFromMe(meeting, myPosition) : undefined}
                joined={meeting === myMeeting}
                onBlockedJoin={myMeeting ? () => setBlockedModalOpen(true) : undefined}
              />
            </li>
          ))}
        </ul>
      )}

      {myMeeting && (
        <AlreadyJoinedModal open={blockedModalOpen} onClose={() => setBlockedModalOpen(false)} myMeetingId={myMeeting.id} />
      )}
    </>
  )
}
