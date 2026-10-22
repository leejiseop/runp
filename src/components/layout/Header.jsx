import { IconButton } from '@/components/common'
import Logo from './Logo'
import styles from './Header.module.css'

export default function Header({ onMenuClick }) {
  return (
    <header className={styles.header}>
      <Logo />
      <IconButton icon="menu" label="더보기 메뉴 열기" onClick={onMenuClick} className={styles.edge} />
    </header>
  )
}
