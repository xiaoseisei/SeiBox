package com.seibox.minibox.launcher;

import com.seibox.minibox.common.CurrentUserContext;
import com.seibox.minibox.common.ApiResponse;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/launcher")
public class LaunchController {

    private final LaunchService launchService;

    public LaunchController(LaunchService launchService) {
        this.launchService = launchService;
    }

    @PostMapping("/prepare")
    public ApiResponse<LaunchPrepareResponse> prepare(@RequestBody LaunchRequest request) {
        String baseUrl = ServletUriComponentsBuilder.fromCurrentContextPath()
            .build()
            .toUriString();
        return ApiResponse.ok(launchService.prepare(CurrentUserContext.getUserId(), request, baseUrl));
    }
}
