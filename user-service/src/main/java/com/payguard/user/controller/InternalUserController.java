package com.payguard.user.controller;

import com.payguard.user.dto.UserResponse;
import com.payguard.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/internal/v1/users")
@RequiredArgsConstructor
public class InternalUserController {

    private final UserService userService;

    /**
     * Serves merchant profile lookups for internal fraud feature assembly.
     */
    @GetMapping("/{merchantId}")
    public ResponseEntity<UserResponse> getMerchantProfile(@PathVariable UUID merchantId) {
        UserResponse response = userService.getMerchantById(merchantId);
        return ResponseEntity.ok(response);
    }
}
