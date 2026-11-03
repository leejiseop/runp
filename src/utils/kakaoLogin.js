import { PATHS } from '@/constants/navigation'

// 카카오 로그인은 인가 코드 방식이라, 카카오 화면으로 갔다가 콜백 화면으로 돌아와요 (pages/auth/KakaoCallbackPage.jsx)
export const KAKAO_REST_API_KEY = import.meta.env.VITE_KAKAO_REST_API_KEY

const AUTHORIZE_URL = 'https://kauth.kakao.com/oauth/authorize'
const STATE_KEY = 'runp-kakao-login-state'

/** 카카오에 등록한 리다이렉트 URI 와 글자까지 같아야 해요 (예: http://localhost:5173/oauth/kakao/callback) */
export const kakaoRedirectUri = () => `${window.location.origin}${PATHS.KAKAO_CALLBACK}`

/**
 * 카카오 로그인 화면으로 이동해요.
 * state: 돌아왔을 때 내가 시작한 로그인인지 확인하는 임의의 값이에요. 없으면 다른 사람의 코드로 로그인시키는 공격(로그인 CSRF)을 막지 못해요.
 * 모바일에서 카카오톡을 거쳐 새 탭으로 돌아올 수 있어서 sessionStorage 가 아니라 localStorage 에 둬요.
 * prompt=login: 브라우저에 카카오 로그인이 남아 있어도 매번 카카오 로그인 화면을 보여 줘요.
 *   없으면 앞사람이 로그아웃·탈퇴한 뒤에도 같은 브라우저에서 비밀번호 없이 앞사람의 카카오 계정으로 진행돼요.
 */
export function startKakaoLogin() {
  const state = Array.from(crypto.getRandomValues(new Uint8Array(16)), (byte) => byte.toString(16).padStart(2, '0')).join('')
  try {
    localStorage.setItem(STATE_KEY, state)
  } catch {
    // 저장소를 쓸 수 없으면 돌아왔을 때 확인에 실패해서 다시 로그인하라고 안내해요
  }
  const params = new URLSearchParams({
    client_id: KAKAO_REST_API_KEY,
    redirect_uri: kakaoRedirectUri(),
    response_type: 'code',
    scope: 'account_email', // 이메일만 받아요. 닉네임·프로필 사진은 쓰지 않아요
    prompt: 'login',
    state,
  })
  window.location.assign(`${AUTHORIZE_URL}?${params}`)
}

/**
 * 콜백 주소의 값을 확인해요 (읽기만 하고 state 는 지우지 않아요 → clearKakaoState)
 * @returns { code } 또는 { error: 화면에 보여줄 문구 }
 */
export function readKakaoCallback(searchParams) {
  const error = searchParams.get('error')
  if (error) {
    return { error: error === 'access_denied' ? '카카오 로그인을 취소했어요.' : '카카오 로그인에 실패했어요. 다시 시도해 주세요.' }
  }
  let savedState = null
  try {
    savedState = localStorage.getItem(STATE_KEY)
  } catch {
    // 저장소를 쓸 수 없으면 확인에 실패한 것으로 봐요
  }
  const code = searchParams.get('code')
  if (!code || !savedState || savedState !== searchParams.get('state')) {
    return { error: '카카오 로그인 정보를 확인하지 못했어요. 다시 로그인해 주세요.' }
  }
  return { code }
}

/** state 는 한 번만 써요 */
export function clearKakaoState() {
  try {
    localStorage.removeItem(STATE_KEY)
  } catch {
    // 저장소를 쓸 수 없으면 지울 것도 없어요
  }
}
