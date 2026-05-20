package com.seibox.minibox.save;

import com.seibox.minibox.common.ApiResponse;
import com.seibox.minibox.common.CurrentUserContext;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/saves")
public class SaveController {

    private final SaveService saveService;

    public SaveController(SaveService saveService) {
        this.saveService = saveService;
    }

    @PostMapping("/{gameId}")
    public ResponseEntity<?> save(@PathVariable Long gameId, @RequestBody SavePayloadRequest request) {
        try {
            return ResponseEntity.ok(ApiResponse.ok(saveService.save(CurrentUserContext.getUserId(), gameId, request)));
        } catch (SaveConflictException ex) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                "error", Map.of(
                    "code", "SAVE_VERSION_CONFLICT",
                    "message", "Save version is stale"
                ),
                "latest", ex.latest()
            ));
        }
    }

    @GetMapping("/{gameId}")
    public ApiResponse<SavePayloadResponse> load(@PathVariable Long gameId) {
        return ApiResponse.ok(saveService.load(CurrentUserContext.getUserId(), gameId));
    }
}
