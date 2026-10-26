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
    public DataResponse<LocationListResponse> getLocations() {
        return DataResponse.of(locationService.getLocations());
    }
}
