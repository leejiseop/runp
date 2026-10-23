import { create } from 'zustand'
import { CURRENT_USER } from '@/constants/user'
import { REVIEWS } from '@/mocks/reviews'
import { getTodayDotString } from '@/utils/review'

/**
 * 리뷰 데이터 저장소 (API 연동 전 임시, 새로고침하면 초기화)
 *   const reviews = useReviewStore((state) => state.reviews)
 */
const useReviewStore = create((set) => ({
  reviews: REVIEWS,

  // TODO: POST /api/courses/:courseId/reviews
  addReview: ({ courseId, rating, content, tags, photos }) =>
    set((state) => ({
      reviews: [
        { id: Date.now(), courseId, author: CURRENT_USER.name, createdAt: getTodayDotString(), rating, content, tags, photos },
        ...state.reviews,
      ],
    })),

  // TODO: PUT /api/reviews/:id
  updateReview: (id, { rating, content, tags, photos }) =>
    set((state) => ({
      reviews: state.reviews.map((review) => (review.id === id ? { ...review, rating, content, tags, photos } : review)),
    })),
}))

export default useReviewStore
