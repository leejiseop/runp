import { Button, Input } from '@/components/common'
import { EMAIL_CODE_LENGTH } from '@/constants/user'
import styles from './EmailCodeInput.module.css'

/** 125 → "2:05" */
const formatSeconds = (seconds) => `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}`

/**
 * 이메일 인증번호 입력칸 + 남은 시간 + [다시 받기] (회원가입 · 아이디 찾기 · 비밀번호 찾기 공통)
 * 남은 시간은 hooks/useEmailCodeTimer 로 계산해서 넘겨요.
 * @param remaining  인증번호를 쓸 수 있는 남은 초 (0이면 만료)
 * @param resendIn   [다시 받기]를 누를 수 있을 때까지 남은 초
 */
export default function EmailCodeInput({ value, onChange, remaining, resendIn, onResend, resending }) {
  return (
    <div className={styles.field}>
      <Input
        label="인증번호"
        inputMode="numeric"
        autoComplete="one-time-code"
        placeholder="메일로 받은 6자리 숫자"
        value={value}
        // maxLength 를 쓰면 숫자만 남기기 전에 잘려서, 메일에서 " 123456" 처럼 공백까지 복사해 붙이면 한 자리가 빠져요
        // → 숫자만 남긴 다음 6자리로 자르기
        onChange={(e) => onChange(e.target.value.replace(/\D/g, '').slice(0, EMAIL_CODE_LENGTH))}
        hint={`남은 시간 ${formatSeconds(remaining)}`}
        error={remaining === 0 ? '인증번호가 만료되었어요. 인증번호를 다시 받아 주세요' : ''}
      />
      <div className={styles.resendRow}>
        <span>메일이 오지 않았다면 스팸함도 확인해 주세요.</span>
        <Button type="button" variant="ghost" size="sm" onClick={onResend} disabled={resendIn > 0 || resending}>
          {resending ? '보내는 중…' : resendIn > 0 ? `${resendIn}초 후 다시 받기` : '인증번호 다시 받기'}
        </Button>
      </div>
    </div>
  )
}
