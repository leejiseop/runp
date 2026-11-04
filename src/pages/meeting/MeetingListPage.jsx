import { useEffect, useEffectEvent, useRef, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { getErrorMessage } from '@/api/client'
import { joinCrew, leaveCrew } from '@/api/crewParticipants'
import { getCrews } from '@/api/crews'
import { getLocations } from '@/api/locations'
import { Button, Checkbox, EmptyState, IconButton, Input, Modal, Notice, PageTitle, SelectSheet } from '@/components/common'
import Icon from '@/components/icons/Icon'
import AlreadyJoinedModal from '@/components/meeting/AlreadyJoinedModal'
import MeetingListCard from '@/components/meeting/MeetingListCard'
import LocationConsentModal from '@/components/terms/LocationConsentModal'
import {
  CREW_JOIN_ERROR_MESSAGES,
  CREW_JOIN_FALLBACK_MESSAGE,
  CREW_LEAVE_ERROR_MESSAGES,
  CREW_LEAVE_FALLBACK_MESSAGE,
} from '@/constants/meeting'
import { meetingRoomPath, PATHS } from '@/constants/navigation'
import useLocationConsent from '@/hooks/useLocationConsent'
import useAuthStore from '@/stores/useAuthStore'
import styles from './MeetingListPage.module.css'

// 정렬 값은 서버 CrewSort 와 같은 이름. 버튼을 누를 때마다 이 순서대로 바뀜
const SORT_ORDER = ['START_ASC', 'START_DESC', 'DISTANCE']
const SORT_LABELS = {
  START_ASC: '출발 예정순',
  START_DESC: '늦은 출발순',
  DISTANCE: '거리 가까운순',
}
const nextSort = (sort) => SORT_ORDER[(SORT_ORDER.indexOf(sort) + 1) % SORT_ORDER.length]

// 거리순에서 쓰는 내 위치는 한 번만 가져와요 (1분 안에 받은 위치가 있으면 그걸 다시 씀)
const POSITION_OPTIONS = { enableHighAccuracy: false, timeout: 10000, maximumAge: 60000 }

const ALL_LOCATIONS = '' // 서울 전체 (서버에 locationCode 를 보내지 않음)
const ALL_LOCATIONS_OPTION = { value: ALL_LOCATIONS, label: '서울 전체' }
const MIN_KEYWORD_LENGTH = 2 // 서버 검색어 길이 2~30자
const MAX_KEYWORD_LENGTH = 30
const SEARCH_DELAY_MS = 300 // 입력이 멈추고 이만큼 지나면 검색

// "한ㄱ"처럼 자음·모음만 친 글자로 끝나면 아직 입력 중이라 검색하지 않음
const endsWithJamo = (text) => /[ㄱ-ㅎㅏ-ㅣ]$/.test(text)

// 참가에 실패하면 목록이 실제 상태와 달라진 것이라(삭제·마감·정원 참) 목록을 다시 불러와요
const STALE_LIST_ERRORS = ['CREW_NOT_FOUND', 'RECRUITMENT_CLOSED', 'CREW_FULL']

// 참가 취소 실패 중 이미 내 모임이 아닌 경우(나갔거나 삭제됨) → 안내 없이 참가 중인 모임 칸에서 빼요
const ALREADY_LEFT_ERRORS = ['NOT_CREW_PARTICIPANT', 'CREW_NOT_FOUND']

export default function MeetingListPage() {
  const navigate = useNavigate()
  const myId = useAuthStore((state) => state.user?.id ?? null)
  const isLoggedIn = myId !== null
  // 코스 상세의 "이 코스에서 모집중 > 전체보기"로 들어오면 주소에 ?courseId=코스번호 가 붙음 -> 그 코스 모임만 보임
  const [searchParams, setSearchParams] = useSearchParams()
  const courseId = searchParams.get('courseId') ?? '' // 없으면 '' (전체 모임)
  const [joiningId, setJoiningId] = useState(null) // 참가 요청을 보내는 중인 모임
  const [joinError, setJoinError] = useState(null) // 참가 실패 안내 문구
  const [alreadyInOtherCrew, setAlreadyInOtherCrew] = useState(false)
  const [cancelTarget, setCancelTarget] = useState(null) // "참가를 취소하겠습니까?" 창을 연 모임
  const [leaving, setLeaving] = useState(false) // 참가 취소 요청을 보내는 중
  const [leaveError, setLeaveError] = useState(null) // 참가 취소 실패 안내 문구

  const [keyword, setKeyword] = useState('') // 입력창에 보이는 글자
  const [searchKeyword, setSearchKeyword] = useState('') // 실제로 서버에 보내는 검색어
  const [locationCode, setLocationCode] = useState(ALL_LOCATIONS)
  const [sort, setSort] = useState('START_ASC') // 기본: 출발이 임박한 모임이 맨 위
  const [hideFull, setHideFull] = useState(false) // 마감된 모임 제외
  const [locationOptions, setLocationOptions] = useState([ALL_LOCATIONS_OPTION])
  const [myPosition, setMyPosition] = useState(null) // 거리순에서 쓰는 내 위치 { lat, lng }
  const [positionError, setPositionError] = useState(null) // 내 위치를 못 가져왔을 때 안내 문구
  // 거리순은 위치기반서비스 약관에 동의해야 쓸 수 있어요 (브라우저 위치 권한 허용은 약관 동의가 아님)
  const locationConsent = useLocationConsent()
  const [consentOpen, setConsentOpen] = useState(false) // 위치 정보 이용 동의 창

  const [crews, setCrews] = useState([])
  // 내가 참가 중인 출발 전 모임 — 첫 페이지 응답에만 와요. 검색·필터와 상관없이 목록 맨 위에 보여줘요
  const [myCrews, setMyCrews] = useState([])
  const [totalElements, setTotalElements] = useState(0)
  const [hasNext, setHasNext] = useState(false)
  const [page, setPage] = useState(0) // 마지막으로 불러온 페이지 번호
  const [status, setStatus] = useState('loading') // loading | refreshing | idle | error | loadingMore | moreError
  const sentinelRef = useRef(null) // 무한 스크롤 감시용 요소
  const requestIdRef = useRef(0) // 조건이 바뀔 때마다 +1 → 이전 조건으로 보낸 요청의 응답은 버림

  // 자치구 목록은 처음 한 번만 불러옴 (못 불러오면 '서울 전체'만 보임)
  useEffect(() => {
    let ignore = false
    getLocations()
      .then(({ locations }) => {
        if (ignore) return
        const options = locations.map((location) => ({ value: location.locationCode, label: location.locationName }))
        setLocationOptions([ALL_LOCATIONS_OPTION, ...options])
      })
      .catch(() => {})
    return () => {
      ignore = true
    }
  }, [])

  // 모임 목록 요청. page 0 이면 목록을 새로 바꾸고, 아니면 아래에 이어 붙임
  // silent: 화면을 흐리게 하거나 오류 화면으로 바꾸지 않고 뒤에서 조용히 바꿔요 (참가 취소 뒤)
  const fetchCrews = (nextPage, { silent = false } = {}) => {
    const requestId = nextPage === 0 ? ++requestIdRef.current : requestIdRef.current
    const isLatest = () => requestId === requestIdRef.current

    getCrews({
      courseId,
      keyword: searchKeyword,
      locationCode,
      sort,
      includeFull: !hideFull,
      page: nextPage,
      position: sort === 'DISTANCE' ? myPosition : undefined,
    })
      .then((data) => {
        if (!isLatest()) return
        setCrews((prev) => {
          if (nextPage === 0) return data.crews
          // 스크롤하는 사이 새 모임이 생기면 같은 모임이 한 번 더 올 수 있어서 뺌
          const loadedIds = new Set(prev.map((crew) => crew.crewId))
          return [...prev, ...data.crews.filter((crew) => !loadedIds.has(crew.crewId))]
        })
        // 다음 페이지에는 빈 목록이 와서, 첫 페이지일 때만 바꿔요 (myCrews 가 없는 옛 서버면 빈 칸)
        if (nextPage === 0) setMyCrews(data.myCrews ?? [])
        setTotalElements(data.totalElements)
        setHasNext(data.hasNext)
        setPage(data.page)
        setStatus('idle')
      })
      .catch(() => {
        // 조용히 다시 불러오다 실패하면 지금 화면을 그대로 둬요
        if (!isLatest() || silent) return
        setStatus(nextPage === 0 ? 'error' : 'moreError')
      })
  }

  // 코스·검색어·자치구·정렬·마감 제외(·거리순이면 내 위치)가 바뀌면 첫 페이지부터 다시 불러옴
  // 거리순인데 아직 내 위치를 모르면 위치를 받은 뒤에 불러옴
  // 로그인·로그아웃해도 다시 불러와요 (비로그인으로 보던 목록에 참가 여부·참가 중인 모임을 반영)
  const fetchFirstPage = useEffectEvent(() => {
    if (sort === 'DISTANCE' && !myPosition) return
    fetchCrews(0)
  })
  useEffect(() => {
    fetchFirstPage()
  }, [courseId, searchKeyword, locationCode, sort, hideFull, myPosition, myId])

  // 내 위치를 한 번 가져옴. 못 가져오면 안내하고 출발 예정순으로 돌아감
  const requestMyPosition = () => {
    const fail = (message) => {
      setPositionError(message)
      setSort('START_ASC')
    }
    if (!navigator.geolocation) {
      fail('이 브라우저는 위치 정보를 지원하지 않아요.')
      return
    }
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => setMyPosition({ lat: coords.latitude, lng: coords.longitude }),
      (error) =>
        fail(
          error.code === error.PERMISSION_DENIED
            ? '위치 권한을 허용하면 가까운 모임부터 볼 수 있어요.'
            : '내 위치를 확인하지 못했어요. 잠시 후 다시 시도해 주세요.',
        ),
      POSITION_OPTIONS,
    )
  }

  // 검색어는 입력이 0.3초 멈추면 반영. 1글자는 서버가 받지 않아서 2글자부터 검색
  useEffect(() => {
    const next = keyword.trim()
    if (next.length > 0 && next.length < MIN_KEYWORD_LENGTH) return
    if (next === searchKeyword || endsWithJamo(next)) return
    const timer = setTimeout(() => {
      setSearchKeyword(next)
      setStatus('refreshing')
    }, SEARCH_DELAY_MS)
    return () => clearTimeout(timer)
  }, [keyword, searchKeyword])

  // 조건을 바꾸면 새 결과가 올 때까지 이전 목록을 흐리게 보여줌
  const changeLocation = (value) => {
    if (value === locationCode) return
    setLocationCode(value)
    setStatus('refreshing')
  }

  // 거리순으로 바꾸고, 내 위치를 아직 모르면 가져옴 (이때 브라우저 위치 권한 창이 뜰 수 있어요)
  const changeToDistance = () => {
    setSort('DISTANCE')
    setStatus('refreshing')
    if (!myPosition) requestMyPosition()
  }

  // 거리순 전에 약관 동의를 먼저 확인해요. 동의 전이면 정렬은 그대로 두고 안내만 해요
  const askDistanceSort = () => {
    switch (locationConsent.status) {
      case 'agreed':
        changeToDistance()
        return
      case 'needed':
        setConsentOpen(true)
        return
      case 'loggedOut':
        setPositionError('로그인하고 위치 정보 이용에 동의하면 가까운 모임부터 볼 수 있어요.')
        return
      case 'error':
        locationConsent.retry()
        setPositionError('위치 정보 이용 동의 여부를 확인하지 못했어요. 잠시 후 다시 시도해 주세요.')
        return
      default: // loading: 동의 내역을 불러오는 중
        setPositionError('위치 정보 이용 동의 여부를 확인하고 있어요. 잠시 후 다시 눌러 주세요.')
    }
  }

  const toggleSort = () => {
    const next = nextSort(sort)
    setPositionError(null)
    if (next === 'DISTANCE') {
      askDistanceSort()
      return
    }
    setSort(next)
    setStatus('refreshing')
  }

  const changeHideFull = (checked) => {
    setHideFull(checked)
    setStatus('refreshing')
  }

    // 주소에서 courseId 만 지움 (다른 값은 그대로 둠) → 전체 모임으로 돌아감
  const removeCourseParam = () =>
    setSearchParams(
      (prev) => {
        const next = new URLSearchParams(prev)
        next.delete('courseId')
        return next
      },
      { replace: true }, // 방문 기록을 쌓지 않음 (뒤로 가기를 눌러도 다시 코스 필터로 돌아오지 않게)
    )

  // 코스 칩의 ✕: 이 코스만 보기를 끄고 전체 모임 보기
  const clearCourse = () => {
    removeCourseParam()
    setStatus('refreshing')
  }

  const resetFilters = () => {
    setKeyword('')
    if (!courseId && !searchKeyword && locationCode === ALL_LOCATIONS && !hideFull) return
    if (courseId) removeCourseParam() // 필터 초기화는 코스 필터도 같이 풂
    setSearchKeyword('')
    setLocationCode(ALL_LOCATIONS)
    setHideFull(false)
    setStatus('refreshing')
  }

  // 지금 조건 그대로 첫 페이지부터 다시 불러옴 (그사이 마감·인원 변화 반영)
  const refresh = () => {
    // 오류 화면에서 누르면 처음 불러올 때처럼 '불러오는 중'을 보여줌
    setStatus(status === 'error' ? 'loading' : 'refreshing')
    fetchCrews(0)
  }

  const retryFirstPage = () => {
    setStatus('loading')
    fetchCrews(0)
  }

  const loadMore = () => {
    setStatus('loadingMore')
    fetchCrews(page + 1)
  }

  // [참가] → POST /api/crews/:crewId/participants → 성공하면 대기화면으로 이동
  const join = (crew) => {
    if (!isLoggedIn) {
      navigate(`${PATHS.LOGIN}?tab=login`)
      return
    }
    setJoiningId(crew.crewId)
    joinCrew(crew.crewId)
      .then(() => navigate(meetingRoomPath(crew.crewId)))
      .catch((error) => {
        setJoiningId(null)
        // 이미 이 모임에 참가 중이면 대기화면으로 가면 돼요
        if (error.serverMessage === 'ALREADY_JOINED') {
          navigate(meetingRoomPath(crew.crewId))
          return
        }
        if (error.serverMessage === 'ALREADY_IN_OTHER_CREW') {
          setAlreadyInOtherCrew(true)
          return
        }
        if (error.status === 401) {
          setJoinError('로그인이 필요해요. 다시 로그인해 주세요.')
          return
        }
        setJoinError(getErrorMessage(error, CREW_JOIN_ERROR_MESSAGES, CREW_JOIN_FALLBACK_MESSAGE))
        if (STALE_LIST_ERRORS.includes(error.serverMessage)) refresh()
      })
  }

  // 참가 중인 모임 카드 본문 → 그 모임의 대기화면
  const openRoom = (crew) => navigate(meetingRoomPath(crew.crewId))

  // [참가중] → "참가를 취소하겠습니까?" → [예] → DELETE /api/crews/:crewId/participants/me
  // 성공하면 참가 중인 모임 칸에서 바로 빼고, 첫 페이지를 조용히 다시 불러와요
  // → 그 모임이 일반 목록의 원래 자리에 인원·모집 상태가 바뀐 채로 다시 보여요 (마지막 참가자였으면 모임이 삭제돼 안 보여요)
  // 참가확정시간 조건은 서버가 확인해요 (지났으면 CONFIRM_DEADLINE_PASSED)
  const leftCrew = (crewId) => {
    setMyCrews((prev) => prev.filter((crew) => crew.crewId !== crewId))
    fetchCrews(0, { silent: true })
  }

  const confirmCancel = () => {
    const crew = cancelTarget
    setLeaving(true)
    leaveCrew(crew.crewId)
      .then(() => leftCrew(crew.crewId))
      .catch((error) => {
        if (ALREADY_LEFT_ERRORS.includes(error.serverMessage)) {
          leftCrew(crew.crewId)
          return
        }
        // 화면을 띄워 둔 사이 참가확정시간이 지났으면 카드도 [마감]으로 바꿔요
        if (error.serverMessage === 'CONFIRM_DEADLINE_PASSED') {
          setMyCrews((prev) => prev.map((c) => (c.crewId === crew.crewId ? { ...c, recruitmentStatus: 'CLOSED' } : c)))
        }
        if (error.status === 401) {
          setLeaveError('로그인이 필요해요. 다시 로그인해 주세요.')
          return
        }
        setLeaveError(getErrorMessage(error, CREW_LEAVE_ERROR_MESSAGES, CREW_LEAVE_FALLBACK_MESSAGE))
      })
      .finally(() => {
        setLeaving(false)
        setCancelTarget(null)
      })
  }

  // 불러오는 중이 아닐 때만 맨 아래를 지켜봄. 맨 아래가 보이면 다음 페이지를 불러옴
  const onSentinelVisible = useEffectEvent(loadMore)
  useEffect(() => {
    if (!hasNext || status !== 'idle' || !sentinelRef.current) return
    const observer = new IntersectionObserver(([entry]) => entry.isIntersecting && onSentinelVisible())
    observer.observe(sentinelRef.current)
    return () => observer.disconnect()
  }, [hasNext, status])

  const showList = status !== 'loading' && status !== 'error'
  const isFetching = status === 'loading' || status === 'refreshing' || status === 'loadingMore'
  // 참가 중인 모임 중 화면에 보여줄 것
  // 코스 상세에서 전체보기로 들어오면 그 코스 모임만, 아니면 전부 보여줌
  const shownMyCrews = courseId ? myCrews.filter((crew) => String(crew.courseId) === courseId) : myCrews

  return (
    <>
      <PageTitle title="모임 목록" description="함께 달릴 러닝메이트를 찾아보세요." />

      <div className={styles.controls}>
        <Input
          type="search"
          leftIcon="search"
          placeholder="모임·코스 이름 검색 (2자 이상)"
          aria-label="모임·코스 이름 검색"
          maxLength={MAX_KEYWORD_LENGTH}
          value={keyword}
          onChange={(e) => setKeyword(e.target.value)}
        />
        <div className={styles.filters}>
          <SelectSheet
            title="지역 선택"
            options={locationOptions}
            value={locationCode}
            onChange={changeLocation}
            className={styles.region}
          />
          <button
            type="button"
            className={styles.sort}
            onClick={toggleSort}
            aria-label={`정렬: ${SORT_LABELS[sort]} (누르면 ${SORT_LABELS[nextSort(sort)]})`}
          >
            {SORT_LABELS[sort]}
            {sort === 'DISTANCE' ? (
              <Icon name="mapPin" size={16} strokeWidth={2.4} />
            ) : (
              <Icon name="chevronDown" size={16} strokeWidth={2.4} className={sort === 'START_DESC' ? styles.flipped : ''} />
            )}
          </button>
        </div>
      </div>
        {/* 코스 필터 칩: 코스 상세의 전체보기로 들어왔을 때만 보여요. ✕를 누르면 전체 모임 */}
      {courseId && (
        <div className={styles.courseFilter}>
          <span className={styles.courseChip}>
            {/* 코스 이름은 받은 모임에서 꺼내요 (모임이 없으면 '선택한 코스') */}
            {crews.find((crew) => String(crew.courseId) === courseId)?.courseName ?? '선택한 코스'}
            <IconButton icon="close" label="코스 필터 해제" size={14} onClick={clearCourse} className={styles.courseChipClear} />
          </span>
          <span className={styles.courseFilterHint}>이 코스의 모임만 보는 중</span>
        </div>
      )}



      {/* 참가 중인 모임: 검색·필터와 상관없이 항상 맨 위. 카드 본문을 누르면 대기화면 */}
      {showList && shownMyCrews.length > 0 && (
        <section className={styles.mySection}>
          <h2 className={styles.mySectionTitle}>참가 중인 모임</h2>
          <ul className={styles.list}>
            {shownMyCrews.map((crew) => (
              <li key={crew.crewId}>
                <MeetingListCard crew={crew} onOpen={openRoom} onCancel={setCancelTarget} disabled={leaving} />
              </li>
            ))}
          </ul>
        </section>
      )}

      <div className={styles.listHeader}>
        <span>{showList && <>모임 <strong>{totalElements}</strong>개</>}</span>
        <div className={styles.listActions}>
          <Checkbox label="마감된 모임 제외" checked={hideFull} onChange={changeHideFull} />
          {/* 아이콘은 글자 크기(1em)와 같게. 불러오는 동안은 돌면서 다시 누를 수 없음 */}
          <button
            type="button"
            className={styles.refresh}
            onClick={refresh}
            disabled={isFetching}
            aria-label="모임 목록 새로고침"
          >
            <Icon name="refresh" size="1em" strokeWidth={2.2} className={isFetching ? styles.spinning : ''} />
          </button>
        </div>
      </div>

      {positionError && <Notice title="거리순으로 볼 수 없어요">{positionError}</Notice>}
      {sort === 'DISTANCE' && !myPosition && <p className={styles.status}>내 위치를 확인하고 있어요…</p>}
      {status === 'loading' && <p className={styles.status}>모임을 불러오는 중이에요…</p>}

      {status === 'error' && (
        <EmptyState
          icon="users"
          title="모임을 불러오지 못했어요"
          action={
            <Button variant="outline" size="sm" onClick={retryFirstPage}>
              다시 시도
            </Button>
          }
        />
      )}

      {showList && crews.length === 0 && status !== 'refreshing' && (
        <EmptyState
          icon="users"
          title="조건에 맞는 모임이 없어요"
          description="다른 지역을 선택하거나 필터를 바꿔보세요."
          action={
            <Button variant="outline" size="sm" onClick={resetFilters}>
              필터 초기화
            </Button>
          }
        />
      )}

      {showList && crews.length > 0 && (
        <ul className={`${styles.list} ${status === 'refreshing' ? styles.refreshing : ''}`}>
          {crews.map((crew) => (
            <li key={crew.crewId}>
              <MeetingListCard
                crew={crew}
                onJoin={join}
                onCancel={setCancelTarget}
                joining={joiningId === crew.crewId}
                disabled={joiningId !== null}
              />
            </li>
          ))}
        </ul>
      )}

      {hasNext && <div ref={sentinelRef} className={styles.sentinel} />}
      {status === 'loadingMore' && <p className={styles.status}>더 불러오는 중이에요…</p>}
      {status === 'moreError' && (
        <Button variant="ghost" fullWidth onClick={loadMore}>
          더 불러오지 못했어요. 다시 시도
        </Button>
      )}

      <Modal
        open={joinError !== null}
        onClose={() => setJoinError(null)}
        title="모임에 참가하지 못했어요"
        footer={
          <Button fullWidth onClick={() => setJoinError(null)}>
            확인
          </Button>
        }
      >
        <p className={styles.modalText}>{joinError}</p>
      </Modal>
      <AlreadyJoinedModal open={alreadyInOtherCrew} onClose={() => setAlreadyInOtherCrew(false)} />

      {/* [취소]면 정렬은 그대로, 동의하면 거리순으로 바꾸고 내 위치를 가져와요 */}
      <LocationConsentModal
        open={consentOpen}
        onClose={() => setConsentOpen(false)}
        onAgree={locationConsent.agree}
        onAgreed={() => {
          setConsentOpen(false)
          changeToDistance()
        }}
      />

      {/* [아니오]는 창만 닫아요. 목록은 다시 불러오지 않아요 */}
      <Modal
        open={cancelTarget !== null}
        onClose={() => !leaving && setCancelTarget(null)}
        title="참가를 취소하겠습니까?"
        footer={
          <div className={styles.modalButtons}>
            <Button variant="outline" fullWidth onClick={() => setCancelTarget(null)} disabled={leaving}>
              아니오
            </Button>
            <Button fullWidth onClick={confirmCancel} disabled={leaving}>
              {leaving ? '취소하는 중…' : '예'}
            </Button>
          </div>
        }
      >
        <p className={styles.modalText}>
          방장이 취소하면 다음 참가자에게 방장이 넘어가고, 마지막 참가자가 취소하면 모임이 사라져요.
        </p>
      </Modal>
      <Modal
        open={leaveError !== null}
        onClose={() => setLeaveError(null)}
        title="참가를 취소하지 못했어요"
        footer={
          <Button fullWidth onClick={() => setLeaveError(null)}>
            확인
          </Button>
        }
      >
        <p className={styles.modalText}>{leaveError}</p>
      </Modal>
    </>
  )
}
