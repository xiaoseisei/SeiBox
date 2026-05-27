package com.seibox.seibox.store.developer;

import com.seibox.seibox.common.ApiResponse;
import com.seibox.seibox.store.developer.dto.GameSummaryItem;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminGameReviewController {

    private final DeveloperGameService developerGameService;

    public AdminGameReviewController(DeveloperGameService developerGameService) {
        this.developerGameService = developerGameService;
    }

    @GetMapping(
            value = "/games/pending",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ApiResponse<List<GameSummaryItem>> listPendingGames() {
        return ApiResponse.ok(developerGameService.listPendingGames());
    }

    @PostMapping(
            value = "/games/{gameId}/approve",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ApiResponse<Void> approveGame(
            @PathVariable Long gameId,
            @RequestParam(value = "reviewer", defaultValue = "admin") String reviewer
    ) {
        developerGameService.approveGame(gameId, reviewer);
        return ApiResponse.ok(null);
    }

    @PostMapping(
            value = "/games/{gameId}/reject",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ApiResponse<Void> rejectGame(
            @PathVariable Long gameId,
            @RequestParam(value = "reviewer", defaultValue = "admin") String reviewer,
            @RequestBody Map<String, String> body
    ) {
        developerGameService.rejectGame(gameId, body.getOrDefault("comment", ""), reviewer);
        return ApiResponse.ok(null);
    }
}
