// 약관 본문 (임시 내용 — 확정본 나오면 교체)
const dummy = (title) => [
  { heading: '제1조 (목적)', body: `이 ${title}은(는) 런팟(이하 "회사")이 제공하는 러닝 코스 공유 및 모임 서비스(이하 "서비스")의 이용과 관련하여 회사와 이용자의 권리, 의무 및 책임사항을 규정함을 목적으로 합니다.` },
  { heading: '제2조 (정의)', body: '"이용자"란 이 약관에 따라 회사가 제공하는 서비스를 이용하는 회원을 말합니다. "코스"란 이용자가 지도 위에 등록한 러닝 경로를 말합니다.' },
  { heading: '제3조 (효력 및 변경)', body: '회사는 관련 법령을 위배하지 않는 범위에서 이 약관을 개정할 수 있으며, 개정 시 적용일자 7일 전부터 공지합니다.' },
  { heading: '제4조 (기타)', body: '이 약관에서 정하지 않은 사항은 관계 법령 및 회사가 정한 운영정책에 따릅니다.' },
]

// type: 서버 TermsType 값 / required: 회원가입 때 꼭 동의해야 하는지 (TODO: 서버 terms_revision.is_mandatory로 교체)
export const TERMS = {
  service: { type: 'SERVICE', required: true, title: '서비스이용약관', effectiveDate: '2026.11.01', sections: dummy('서비스이용약관') },
  'privacy-consent': { type: 'PRIVACY_COLLECTION', required: true, title: '개인정보 수집 및 동의', effectiveDate: '2026.11.01', sections: dummy('개인정보 수집 및 이용 동의') },
  location: { type: 'LOCATION', required: true, title: '위치정보 이용동의', effectiveDate: '2026.11.01', sections: dummy('위치정보 이용약관') },
  'privacy-policy': { type: 'PRIVACY_POLICY', required: true, title: '개인정보 처리방침', effectiveDate: '2026.11.01', sections: dummy('개인정보 처리방침') },
}

export const TERMS_KEYS = Object.keys(TERMS)
export const REQUIRED_TERMS_KEYS = TERMS_KEYS.filter((key) => TERMS[key].required)
