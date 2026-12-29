package com.runb.api.modules.location.controller;

import com.runb.api.modules.location.dto.LocationListResponse;
import com.runb.api.modules.location.service.LocationService;
import com.runb.api.response.DataResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/locations")
public class LocationController {

    private final LocationService locationService;

    // 자치구 목록 조회 (비로그인 조회 가능)
    @GetMapping
    // 자치구 목록을 담은 공통 응답 객체를 반환하는 메서드
    // GET /api/locations 요청이 들어오면 실행되며, Service에서 자치구 목록을 받아옴
    // 받아온 목록을 DataResponse로 감싸 JSON 응답으로 프론트엔드에 전달
    public DataResponse<LocationListResponse> getLocations() {
        return DataResponse.of(locationService.getLocations());
    }
}
