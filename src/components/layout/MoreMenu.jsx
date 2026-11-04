import { useState } from 'react'
import { Card, IconButton, ListItem } from '@/components/common'
import Icon from '@/components/icons/Icon'
import { MORE_MENU } from '@/constants/navigation'
import useOverlay from '@/hooks/useOverlay'
import Logo from './Logo'
import styles from './MoreMenu.module.css'

/**
 * 햄버거 버튼으로 여는 더보기 메뉴 (이용안내 / 고객센터 / 약관상세)
 * 메뉴 항목을 누르면 다른 주소로 이동하면서 자연스럽게 닫혀요. (열림 여부는 AppLayout 참고)
 * 로고와 X 버튼은 헤더와 같은 자리에 고정되고, 아래 목록만 스크롤돼요.
 * 패널이 헤더 위에서 페이드되어 햄버거 버튼과 X 버튼이 서로 겹치며 바뀌어요. 닫을 때는 페이드가 끝난 뒤에 없애요.
 * @param animate  true면 나타날 때 페이드 + 목록이 살짝 떠오르는 애니메이션
 */
export default function MoreMenu({ open, onClose, animate = true }) {
  useOverlay(open, onClose)
  const [isRendered, setIsRendered] = useState(open) // 닫는 페이드가 끝날 때까지 화면에 남겨 둬요
  if (open && !isRendered) setIsRendered(true)
  if (!isRendered) return null

  const handleAnimationEnd = (e) => {
    if (!open && e.target === e.currentTarget) setIsRendered(false) // 목록 애니메이션 끝은 무시해요
  }

  return (
    <aside
      className={`${styles.panel} ${open ? (animate ? styles.panelIn : '') : styles.panelOut}`}
      role="dialog"
      aria-modal="true"
      aria-label="더보기 메뉴"
      onAnimationEnd={handleAnimationEnd}
    >
      <div className={styles.top}>
        <Logo />
        <IconButton icon="close" label="메뉴 닫기" onClick={onClose} className={styles.close} />
      </div>
      <div className={`${styles.groups} ${animate ? styles.animated : ''}`}>
        {MORE_MENU.map((group) => (
          <Card key={group.title} padding="none">
            <h2 className={styles.groupTitle}>
              <span className={styles.groupIcon}>
                <Icon name={group.icon} size={22} />
              </span>
              {group.title}
            </h2>
            {group.items.map((item) => (
              <ListItem key={item.to} title={item.label} to={item.to} />
            ))}
          </Card>
        ))}
      </div>
    </aside>
  )
}
