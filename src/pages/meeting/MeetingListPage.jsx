import { useState } from 'react'
import { EmptyState, Notice, PageTitle, SelectSheet, Tabs } from '@/components/common'
import MeetingListCard from '@/components/meeting/MeetingListCard'
import { ALL_REGIONS, REGION_OPTIONS } from '@/constants/regions'
import { getCourse } from '@/mocks/courses'
import useMeetingStore from '@/stores/useMeetingStore'
import { getDistanceKm } from '@/utils/geo'
import styles from './MeetingListPage.module.css'

const SORT_OPTIONS = [
  { value: 'DISTANCE', label: '거리 가까운순' },
  { value: 'DATE', label: '날짜순' },
]

/** 모임 출발 지점(= 코스 출발 지점)까지의 거리(km) */
const getDistanceFromMe = (meeting, myPosition) => {
  const course = getCourse(meeting.courseId)
  return getDistanceKm(myPosition, { lat: course.startLat, lng: course.startLng })
}

export default function MeetingListPage() {
  const allMeetings = useMeetingStore((state) => state.meetings)
  const [region, setRegion] = useState(ALL_REGIONS)
  const [sort, setSort] = useState('DATE')
  const [myPosition, setMyPosition] = useState(null) // { lat, lng }
  const [locationError, setLocationError] = useState(null)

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
  // 1) 종료된 모임은 빼고, 지역으로 거르기
  const filtered = allMeetings.filter((meeting) => {
    if (meeting.status === 'FINISHED') return false
    return region === ALL_REGIONS || getCourse(meeting.courseId).district === region
  })

  // 2) 정렬: 위치를 아직 모르면 날짜순으로 보여줘요
  const sortByDistance = sort === 'DISTANCE' && myPosition
  const meetings = [...filtered].sort((a, b) => {
    if (sortByDistance) return getDistanceFromMe(a, myPosition) - getDistanceFromMe(b, myPosition)
    return `${a.date} ${a.time}`.localeCompare(`${b.date} ${b.time}`)
  })

  return (
    <>
      <PageTitle title="개설된 모임 목록" description="함께 달릴 러닝메이트를 찾아보세요." />

      <div className={styles.filters}>
        <SelectSheet title="지역 선택" options={REGION_OPTIONS} value={region} onChange={setRegion} className={styles.region} />
        <Tabs variant="chip" items={SORT_OPTIONS} value={sort} onChange={handleSortChange} ariaLabel="정렬" />
      </div>

      {sort === 'DISTANCE' && locationError && <Notice title="내 위치를 확인할 수 없어요">{locationError}</Notice>}
      {sort === 'DISTANCE' && !myPosition && !locationError && <p className={styles.status}>내 위치를 확인하고 있어요…</p>}

      {meetings.length === 0 ? (
        <EmptyState icon="users" title="조건에 맞는 모임이 없어요" description="다른 지역을 선택해 보세요." />
      ) : (
        <ul className={styles.list}>
          {meetings.map((meeting) => (
            <li key={meeting.id}>
              <MeetingListCard
                meeting={meeting}
                distanceFromMe={sortByDistance ? getDistanceFromMe(meeting, myPosition) : undefined}
              />
            </li>
          ))}
        </ul>
      )}
    </>
  )
}
