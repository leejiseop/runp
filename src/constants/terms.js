// 약관 4종: 화면 주소(/terms/:key)의 key ↔ 서버 TermsType. 본문·버전은 GET /api/terms/{type} 로 불러와요.
// required: 회원가입 때 꼭 동의해야 하는지 (TODO: 회원가입 화면도 서버 mandatory 값으로 교체)
export const TERMS = {
  service: { type: 'SERVICE', required: true, title: '서비스이용약관' },
  'privacy-consent': { type: 'PRIVACY_COLLECTION', required: true, title: '개인정보 수집 및 동의' },
  location: { type: 'LOCATION', required: true, title: '위치정보 이용동의' },
  'privacy-policy': { type: 'PRIVACY_POLICY', required: true, title: '개인정보 처리방침' },
}

export const TERMS_KEYS = Object.keys(TERMS)
export const REQUIRED_TERMS_KEYS = TERMS_KEYS.filter((key) => TERMS[key].required)

/** 서버 TermsType → 화면 주소 key ('SERVICE' → 'service'). 없으면 undefined */
export const termsKeyOf = (type) => TERMS_KEYS.find((key) => TERMS[key].type === type)
