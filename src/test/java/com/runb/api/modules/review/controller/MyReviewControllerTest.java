package com.runb.api.modules.review.controller;

import com.runb.api.config.SecurityConfig;
import com.runb.api.exception.BadRequestException;
import com.runb.api.global.security.JwtProvider;
import com.runb.api.modules.review.dto.MyReviewListResponse;
import com.runb.api.modules.review.dto.MyReviewResponse;
import com.runb.api.modules.review.service.ReviewService;
import com.runb.api.modules.tag.dto.TagItemResponse;
import com.runb.api.modules.tag.entity.TagCategory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MyReviewController.class)
@Import(SecurityConfig.class)
class MyReviewControllerTest {

    private static final String ACCESS_TOKEN = "access";
    private static final Long MEMBER_ID = 7L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ReviewService reviewService;

    // SecurityConfig 의 JWT 필터가 쓰는 빈. ACCESS_TOKEN 을 MEMBER_ID 로 풀어주도록 정해 둔다
    @MockitoBean
    private JwtProvider jwtProvider;

    @BeforeEach
    void setUp() {
        when(jwtProvider.parseAccessToken(ACCESS_TOKEN)).thenReturn(MEMBER_ID);
    }

    @Test
    void 토큰의_회원이_쓴_후기를_200으로_돌려준다() throws Exception {
        MyReviewResponse review = new MyReviewResponse(
                31L, 3L, "망원 한강 코스", "노을이 예뻐요", null,
                OffsetDateTime.parse("2026-10-12T07:00:00+09:00"),
                List.of(new TagItemResponse(1L, TagCategory.TERRAIN, "평지")));
        when(reviewService.getMyReviews(MEMBER_ID, null, 10))
                .thenReturn(new MyReviewListResponse(List.of(review), false, null, 1));

        mockMvc.perform(get("/api/members/me/reviews").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.reviews[0].reviewId").value(31))
                .andExpect(jsonPath("$.data.reviews[0].courseId").value(3))
                .andExpect(jsonPath("$.data.reviews[0].courseName").value("망원 한강 코스"))
                .andExpect(jsonPath("$.data.reviews[0].tags[0].name").value("평지"))
                .andExpect(jsonPath("$.data.hasNext").value(false))
                .andExpect(jsonPath("$.data.totalCount").value(1));
    }

    @Test
    void cursor_와_size_를_서비스에_그대로_넘긴다() throws Exception {
        when(reviewService.getMyReviews(MEMBER_ID, 31L, 5)).thenReturn(new MyReviewListResponse(List.of(), false, null, 0));

        mockMvc.perform(get("/api/members/me/reviews?cursor=31&size=5").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isOk());
        verify(reviewService).getMyReviews(MEMBER_ID, 31L, 5);
    }

    @Test
    void 토큰_없이_조회하면_401() throws Exception {
        mockMvc.perform(get("/api/members/me/reviews"))
                .andExpect(status().isUnauthorized());
        verify(reviewService, never()).getMyReviews(any(), any(), anyInt());
    }

    @Test
    void size_가_범위를_벗어나면_400() throws Exception {
        when(reviewService.getMyReviews(MEMBER_ID, null, 100)).thenThrow(new BadRequestException("INVALID_PAGE_SIZE"));

        mockMvc.perform(get("/api/members/me/reviews?size=100").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("INVALID_PAGE_SIZE"));
    }
}
