// 구글 로그인 버튼 스크립트(Google Identity Services)를 필요할 때 한 번만 불러와요.
export const GOOGLE_CLIENT_ID = import.meta.env.VITE_GOOGLE_CLIENT_ID

let loadingPromise = null // 여러 번 불러도 스크립트는 한 번만 추가되도록 저장

/**
 * @returns Promise<google.accounts.id> — 성공하면 window.google.accounts.id
 *   실패 시 Error('NO_KEY'): .env.local 에 VITE_GOOGLE_CLIENT_ID 가 없음 / Error('LOAD_FAILED'): 스크립트 로드 실패
 */
export default function loadGoogleIdentity() {
  if (!GOOGLE_CLIENT_ID) return Promise.reject(new Error('NO_KEY'))

  if (!loadingPromise) {
    loadingPromise = new Promise((resolve, reject) => {
      const script = document.createElement('script')
      script.src = 'https://accounts.google.com/gsi/client'
      script.async = true
      script.onload = () => resolve(window.google.accounts.id)
      script.onerror = () => {
        loadingPromise = null // 다음에 다시 시도할 수 있게
        reject(new Error('LOAD_FAILED'))
      }
      document.head.appendChild(script)
    })
  }
  return loadingPromise
}
