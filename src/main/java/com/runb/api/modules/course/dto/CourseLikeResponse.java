package com.runb.api.modules.course.dto;

/**
 * 웹으로 돌려주는 응답 모양
 * 코스 좋아요 등록 및 취소  응답
 * 웹은 이 값으로 하트 모양(liked)과 좋아요 수(likeCount)를 바로 바꿈
 * record: 값만 담는 상자를 짧게 만드는 자바 문법
 * @param courseId 코스 아이디
 * @param liked 지금 내가 좋아요를 누른 상태인지 (등록 후 true, 취소 후 false)
 * @param likeCount 등록 및 취소가 반영된 최신 좋아요 수
 */
public record CourseLikeResponse(Long courseId, boolean liked, int likeCount) {
    public static CourseLikeResponse of(Long courseId, boolean liked, int likeCount) {
        return new CourseLikeResponse(courseId, liked, likeCount);
    }
}
