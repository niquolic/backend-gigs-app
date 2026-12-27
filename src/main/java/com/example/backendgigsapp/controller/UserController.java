package com.example.backendgigsapp.controller;

import com.example.backendgigsapp.dto.UserPreferencesResponse;
import com.example.backendgigsapp.entity.UserPreferencesEntity;
import com.example.backendgigsapp.request.UserPreferencesRequest;
import com.example.backendgigsapp.request.UserRequest;
import com.example.backendgigsapp.service.AccountService;
import com.example.backendgigsapp.service.UserPreferencesService;
import com.example.backendgigsapp.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class UserController {

    /** Kept by the browser to be recognised at the next login. Optional: the mobile application does not use it. */
    private static final String DEVICE_HEADER = "X-Device-Token";

    private final UserService userService;
    private final AccountService accountService;
    private final UserPreferencesService userPreferencesService;

    public UserController(UserService userService, AccountService accountService,
                          UserPreferencesService userPreferencesService) {
        this.userService = userService;
        this.accountService = accountService;
        this.userPreferencesService = userPreferencesService;
    }

    @PostMapping("/login")
    public ResponseEntity<String> login(
            @Valid @RequestBody UserRequest userRequest,
            @RequestHeader(name = DEVICE_HEADER, required = false) String deviceToken) {
        UserService.Session session = userService.login(userRequest, deviceToken);
        ResponseEntity.BodyBuilder response = ResponseEntity.ok();
        if (session.newDeviceToken() != null) {
            response.header(DEVICE_HEADER, session.newDeviceToken());
        }
        return response.body(session.token());
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestHeader("Authorization") String authorization) {
        userService.logout(authorization.substring(7));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/register")
    public ResponseEntity<String> register(@Valid @RequestBody UserRequest userRequest) {
        accountService.sendConfirmationAfterRegistration(userService.register(userRequest));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body("User registered successfully. Please log in to your account.");
    }

    @GetMapping("/user/preferences")
    public UserPreferencesResponse getPreferences(@AuthenticationPrincipal UUID userId) {
        UserPreferencesEntity preferences = userPreferencesService.getForUser(userId);
        return new UserPreferencesResponse(preferences.getLanguage(), preferences.getCurrency());
    }

    @PutMapping("/user/preferences")
    public UserPreferencesResponse updatePreferences(
            @Valid @RequestBody UserPreferencesRequest request,
            @AuthenticationPrincipal UUID userId) {
        UserPreferencesEntity preferences = userPreferencesService.updateForUser(
                userId,
                request.language(),
                request.currency()
        );
        return new UserPreferencesResponse(preferences.getLanguage(), preferences.getCurrency());
    }
}
