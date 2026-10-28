import { create } from 'zustand'
import { createJSONStorage, persist } from 'zustand/middleware'
import { BLOCKS } from '@/mocks/blocks'

/**
 * 차단 목록 저장소 (API 연동 전 임시)
 * 화면에서는 이렇게 꺼내 써요:
 *   const blocks = useBlockStore((state) => state.blocks)
 *   const unblock = useBlockStore((state) => state.unblock)
 */
const useBlockStore = create(
  persist(
    (set) => ({
      // TODO: GET /api/members/me/blocks (최근 차단한 순)
      blocks: BLOCKS,

      // TODO: DELETE /api/members/me/blocks/{blockId}
      unblock: (id) => set((state) => ({ blocks: state.blocks.filter((block) => block.id !== id) })),
    }),
    // 새로고침해도 해제한 내역이 남아 있도록 sessionStorage에 저장 (API 연동 후 제거)
    { name: 'runp-blocks-v1', storage: createJSONStorage(() => sessionStorage) },
  ),
)

export default useBlockStore
