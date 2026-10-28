package com.runb.api.modules.tag.controller;

import com.runb.api.modules.tag.dto.TagCreateRequest;
import com.runb.api.modules.tag.dto.TagListResponse;
import com.runb.api.modules.tag.service.TagService;
import com.runb.api.response.DataResponse;
import com.runb.api.response.StatusCode;
import com.runb.api.response.StatusResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/tags")
public class TagController {

    private final TagService tagService;

    // 인증 없이 조회 가능 (SecurityConfig 에서 GET /api/tags 허용)
    @GetMapping
    public DataResponse<TagListResponse> getTags() {
        return DataResponse.of(tagService.getTags());
    }

    // 인증 필요 (SecurityConfig 의 anyRequest().authenticated() 로 보호)
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public StatusResponse createTag(@Valid @RequestBody TagCreateRequest request) {
        tagService.createTag(request.name(), request.tagCategory());
        return StatusResponse.of(StatusCode.CREATED);
    }
}
