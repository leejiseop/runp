// 매너점수 범위와 가입하면 처음 받는 점수 — 서버(runp-api Mannerscore)와 같은 값
export const MIN_MANNER_SCORE = 0
export const MAX_MANNER_SCORE = 200
export const INITIAL_MANNER_SCORE = 100

// TODO: 로그인 기능이 생기면 로그인한 사용자 정보로 교체
export const CURRENT_USER = {
  loginId: 'runprunner',
  name: '런팟러너',
  email: 'runner@runp.kr',
  region: '서울 · 마포구',
  mannerScore: 122, // 매너점수 (0~200, 처음엔 INITIAL_MANNER_SCORE)
}

// 소셜 로그인으로 가입하면 서버가 만들어 주는 아이디 (runp-api Member.socialSignup, 예: kakao_bf4b210d6f91)
// 직접 만든 아이디는 영문 소문자·숫자만 쓰므로 "_" 가 있는 이 형식과 겹치지 않아요.
// 게스트 아이디(guest_난수)도 서버가 만들지만 소셜 로그인이 아니라서 뺐어요.
export const SOCIAL_LOGIN_ID_RULE = /^(?!guest_)[a-z]+_[0-9a-f]{12}$/

// 비밀번호 규칙 — 서버 검증(runp-api MemberSignupRequest)과 같은 값. 회원가입·비밀번호 변경에서 같이 써요.
// 영문·숫자·특수문자를 각각 1자 이상 포함한 8~64자 (공백·한글 불가)
export const PASSWORD_RULE = /^(?=.*[A-Za-z])(?=.*\d)(?=.*[^A-Za-z\d])[\x21-\x7E]{8,64}$/
export const PASSWORD_MAX_LENGTH = 64
export const PASSWORD_HINT = '영문·숫자·특수문자 포함 8~64자'
export const PASSWORD_RULE_ERROR = '영문, 숫자, 특수문자를 모두 포함해 8~64자 입력해 주세요'

// 이메일 형식 — 회원가입·아이디 찾기·비밀번호 찾기에서 같이 써요
export const EMAIL_RULE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

// 이메일 인증번호 (회원가입·아이디 찾기·비밀번호 찾기) — 서버 검증(runp-api EmailCodeVerifyRequest)과 같은 값
export const EMAIL_CODE_RULE = /^\d{6}$/
export const EMAIL_CODE_LENGTH = 6
