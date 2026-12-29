// 카카오맵 SDK를 필요할 때 한 번만 불러와요.
const KAKAO_MAP_KEY = import.meta.env.VITE_KAKAO_MAP_KEY

let loadingPromise = null // 여러 화면에서 불러도 스크립트는 한 번만 추가되도록 저장

/**
 * @returns Promise<kakao> — 성공하면 window.kakao
 *   실패 시 Error('NO_KEY'): .env.local에 키가 없음 / Error('LOAD_FAILED'): 스크립트 로드 실패
 */
export default function loadKakaoMap() {
  if (!KAKAO_MAP_KEY) return Promise.reject(new Error('NO_KEY'))

  if (!loadingPromise) {
    loadingPromise = new Promise((resolve, reject) => {
      const script = document.createElement('script')
      // autoload=false: 스크립트를 받은 뒤 kakao.maps.load()로 직접 초기화
      // libraries=services: 좌표 → 주소(구 이름) 변환 기능 포함
      script.src = `https://dapi.kakao.com/v2/maps/sdk.js?appkey=${KAKAO_MAP_KEY}&autoload=false&libraries=services`
      script.onload = () => window.kakao.maps.load(() => resolve(window.kakao))
      script.onerror = () => {
        loadingPromise = null // 다음에 다시 시도할 수 있게
        reject(new Error('LOAD_FAILED'))
      }
      document.head.appendChild(script)
    })
  }
  return loadingPromise
}

/**
 * 좌표 → 시군구 코드 5자리 (예: { lat, lng } → '11680' 강남구)
 * 법정동 코드(10자리) 앞 5자리라서 서버 자치구 코드(locationCode)와 같아요. 이름과 달리 다른 시·도의 같은 이름 구(부산 중구 등)와 겹치지 않아요.
 * 지도 키가 없거나 찾지 못하면 null
 */
export async function getDistrictCode({ lat, lng }) {
  try {
    const kakao = await loadKakaoMap()
    const geocoder = new kakao.maps.services.Geocoder()
    return await new Promise((resolve) => {
      geocoder.coord2RegionCode(lng, lat, (result, status) => {
        const legal = status === kakao.maps.services.Status.OK && result.find((region) => region.region_type === 'B')
        resolve(legal ? legal.code.slice(0, 5) : null)
      })
    })
  } catch {
    return null
  }
}

/**
 * 좌표 → 구 이름 (예: { lat, lng } → '영등포구')
 * 지도 키가 없거나 찾지 못하면 null
 */
export async function getDistrictName({ lat, lng }) {
  try {
    const kakao = await loadKakaoMap()
    const geocoder = new kakao.maps.services.Geocoder()
    return await new Promise((resolve) => {
      geocoder.coord2RegionCode(lng, lat, (result, status) => {
        resolve(status === kakao.maps.services.Status.OK ? result[0].region_2depth_name : null)
      })
    })
  } catch {
    return null
  }
}
