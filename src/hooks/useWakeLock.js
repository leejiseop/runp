import { useEffect } from 'react'

/**
 * 이 화면이 열려 있는 동안 화면이 꺼지지 않게 해요. (Screen Wake Lock API)
 * 화면이 꺼지면 브라우저가 GPS를 멈추기 때문에 러닝 중에 필요해요.
 * @returns 지원 여부 (지원하지 않는 브라우저면 false)
 */
export default function useWakeLock() {
  const supported = 'wakeLock' in navigator

  useEffect(() => {
    if (!supported) return
    let wakeLock = null
    let isLeaving = false // 요청 중에 화면을 벗어난 경우 대비

    const request = async () => {
      try {
        const lock = await navigator.wakeLock.request('screen')
        if (isLeaving) lock.release()
        else wakeLock = lock
      } catch {
        // 배터리 절약 모드 등으로 거부될 수 있음
      }
    }

    // 다른 앱에 갔다 오면 잠금이 풀리므로 다시 요청
    const handleVisibilityChange = () => {
      if (document.visibilityState === 'visible') request()
    }

    request()
    document.addEventListener('visibilitychange', handleVisibilityChange)
    return () => {
      isLeaving = true
      document.removeEventListener('visibilitychange', handleVisibilityChange)
      wakeLock?.release()
    }
  }, [supported])

  return supported
}
