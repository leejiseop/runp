// 약관 4종: 화면 주소(/terms/:key)의 key ↔ 서버 TermsType. 본문·버전·필수 여부는 GET /api/terms/{type} 로 불러와요.
// consent: 동의를 받는 약관인지. 개인정보 처리방침은 동의 항목이 아니라 안내 문서라 false (회원가입·약관 동의 관리에서 체크박스 없음)
export const TERMS = {
  service: { type: 'SERVICE', consent: true, title: '서비스이용약관' },
  'privacy-consent': { type: 'PRIVACY_COLLECTION', consent: true, title: '개인정보 수집 및 동의' },
  location: { type: 'LOCATION', consent: true, title: '위치정보 이용동의' },
  'privacy-policy': { type: 'PRIVACY_POLICY', consent: false, title: '개인정보 처리방침' },
}

export const TERMS_KEYS = Object.keys(TERMS)
export const CONSENT_TERMS_KEYS = TERMS_KEYS.filter((key) => TERMS[key].consent)
export const PRIVACY_POLICY_KEY = 'privacy-policy'

/** 서버 TermsType → 화면 주소 key ('SERVICE' → 'service'). 없으면 undefined */
export const termsKeyOf = (type) => TERMS_KEYS.find((key) => TERMS[key].type === type)
