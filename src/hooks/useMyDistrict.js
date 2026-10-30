import { useEffect, useState } from 'react'
import { getLocations } from '@/api/locations'
import { getDistrictCode } from '@/utils/loadKakaoMap'

const POSITION_TIMEOUT_MS = 10000 // 위치를 이만큼 못 받으면 포기
const POSITION_MAX_AGE_MS = 5 * 60 * 1000 // 5분 안에 받은 위치는 다시 쓰기 (구 단위라 정확할 필요 없음)

/** 내 위치 한 번 받기 (구 단위라 GPS 정밀 모드는 쓰지 않아요) */
const readPosition = () =>
  new Promise((resolve, reject) => {
    if (!navigator.geolocation) {
      reject(new Error('NO_GEOLOCATION'))
      return
    }
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => resolve({ lat: coords.latitude, lng: coords.longitude }),
      reject,
      { timeout: POSITION_TIMEOUT_MS, maximumAge: POSITION_MAX_AGE_MS },
    )
  })

/** 내 위치 → 서버 자치구 { locationCode, locationName }. 위치 권한 거부·서울 밖·지도 키 없음 등으로 못 찾으면 null */
const findMyDistrict = async () => {
  try {
    const code = await getDistrictCode(await readPosition())
    if (!code) return null
    const { locations } = await getLocations()
    return locations.find((location) => location.locationCode === code) ?? null
  } catch {
    return null
  }
}

/**
 * 내 현재 위치의 자치구 (홈 추천 코스용)
 * 위치기반서비스 이용약관에 동의한 뒤에만 enabled 로 불러요 (동의 전에는 위치를 읽지 않아요 — useLocationConsent)
 * 화면이 다시 보일 때마다(TabPanels 의 Activity) 다시 찾아요. 그동안은 이전 결과를 그대로 돌려줘요.
 * @returns { status: loading | done, location: { locationCode, locationName } | null }
 *          enabled 가 false 면 바로 { status: 'done', location: null }
 */
export default function useMyDistrict(enabled) {
  const [result, setResult] = useState({ status: 'loading', location: null })

  useEffect(() => {
    if (!enabled) return
    let ignore = false
    findMyDistrict().then((location) => !ignore && setResult({ status: 'done', location }))
    return () => {
      ignore = true
    }
  }, [enabled])

  return enabled ? result : { status: 'done', location: null }
}
