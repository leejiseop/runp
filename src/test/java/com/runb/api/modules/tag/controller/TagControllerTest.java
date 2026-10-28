package com.runb.api.modules.tag.controller;

import com.runb.api.config.SecurityConfig;
import com.runb.api.global.security.JwtProvider;
import com.runb.api.modules.tag.entity.TagCategory;
import com.runb.api.modules.tag.service.TagService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TagController.class)
@Import({SecurityConfig.class, JwtProvider.class})
@TestPropertySource(properties = "jwt.secret=test-secret-for-tag-controller-0123456789")
class TagControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtProvider jwtProvider;

    @MockitoBean
    private TagService tagService;

    @Test
    void 토큰_없이_태그를_생성하면_401_JSON() throws Exception {
        mockMvc.perform(post("/api/tags")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"평지에요\",\"category\":\"TERRAIN\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
        verify(tagService, never()).createTag(any(), any());
    }

    @Test
    void 태그를_생성하면_201() throws Exception {
        mockMvc.perform(post("/api/tags")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(103L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"평지에요\",\"category\":\"TERRAIN\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.message").value("Created"))
                .andExpect(jsonPath("$.data").doesNotExist());
        verify(tagService).createTag("평지에요", TagCategory.TERRAIN);
    }

    @Test
    void 태그_이름이_10자를_넘으면_400() throws Exception {
        mockMvc.perform(post("/api/tags")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(103L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"열한글자를넘는태그이름입니다\",\"category\":\"ETC\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
        verify(tagService, never()).createTag(any(), any());
    }

    @Test
    void 분류가_없으면_400() throws Exception {
        mockMvc.perform(post("/api/tags")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(103L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"평지에요\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bad Request - 태그 분류를 선택해 주세요."));
        verify(tagService, never()).createTag(any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"MOUNTAIN", "terrain", ""})
    void TagCategory_에_없는_분류를_보내면_400(String category) throws Exception {
        mockMvc.perform(post("/api/tags")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(103L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"평지에요\",\"category\":\"" + category + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
        verify(tagService, never()).createTag(any(), any());
    }

    @Test
    void 없는_분류를_보내면_허용_값을_안내한다() throws Exception {
        mockMvc.perform(post("/api/tags")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(103L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"평지에요\",\"category\":\"MOUNTAIN\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("Bad Request - 태그 분류는 TERRAIN, SURFACE, RESTROOM, ETC 중 하나여야 합니다."));
    }
}
