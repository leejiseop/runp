import { create } from 'zustand'

// 찜한 코스 (API 연동 전까지 메모리에만 저장)
const useLikeStore = create((set) => ({
  likedIds: [],
  toggle: (id) =>
    set((state) => ({
      likedIds: state.likedIds.includes(id)
        ? state.likedIds.filter((likedId) => likedId !== id)
        : [...state.likedIds, id],
    })),
}))

export default useLikeStore
