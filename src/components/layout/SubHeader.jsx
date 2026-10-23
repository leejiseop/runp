import { useNavigate } from 'react-router-dom'
import { IconButton } from '@/components/common'
import { PATHS } from '@/constants/navigation'
import Logo from './Logo'
import styles from './SubHeader.module.css'

/**
 * 하위 페이지 상단: [<] 제목 ............ 오른쪽 영역
 * @param right  오른쪽에 둘 요소 (기본값: 로고). 공유·찜 버튼 등을 넣을 수 있어요.
 */
export default function SubHeader({ title, right = <Logo size="sm" /> }) {
  const navigate = useNavigate()
  // 새로고침·외부 링크로 바로 들어온 경우 뒤로 갈 곳이 없으니 홈으로
  const goBack = () => (window.history.state?.idx > 0 ? navigate(-1) : navigate(PATHS.HOME))

  return (
    <header className={styles.header}>
      <IconButton icon="chevronLeft" label="뒤로 가기" onClick={goBack} />
      <h1 className={styles.title}>{title}</h1>
      <div className={styles.right}>{right}</div>
    </header>
  )
}
