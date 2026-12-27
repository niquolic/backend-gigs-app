package com.example.backendgigsapp.controller;

import com.example.backendgigsapp.dto.AccountResponse;
import com.example.backendgigsapp.dto.ProfileSettings;
import com.example.backendgigsapp.request.ChangeEmailRequest;
import com.example.backendgigsapp.request.ChangeLoginRequest;
import com.example.backendgigsapp.request.ConfirmEmailRequest;
import com.example.backendgigsapp.request.DeleteAccountRequest;
import com.example.backendgigsapp.request.ForgotPasswordRequest;
import com.example.backendgigsapp.request.ResetPasswordRequest;
import com.example.backendgigsapp.service.AccountService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping("/user/account")
    public AccountResponse getAccount(@AuthenticationPrincipal UUID userId) {
        return accountService.getAccount(userId);
    }

    /** Also changes the address of the public profile. */
    @PutMapping("/user/login")
    public AccountResponse changeLogin(
            @Valid @RequestBody ChangeLoginRequest request,
            @AuthenticationPrincipal UUID userId) {
        return accountService.changeLogin(userId, request.login().trim(), request.password());
    }

    @PutMapping("/user/profile")
    public AccountResponse updateProfile(
            @Valid @RequestBody ProfileSettings settings,
            @AuthenticationPrincipal UUID userId) {
        return accountService.updateProfile(userId, settings);
    }

    @PutMapping("/user/email")
    public AccountResponse changeEmail(
            @Valid @RequestBody ChangeEmailRequest request,
            @AuthenticationPrincipal UUID userId) {
        return accountService.changeEmail(userId, request.email(), request.password());
    }

    @PostMapping("/user/email/resend")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resendConfirmation(@AuthenticationPrincipal UUID userId) {
        accountService.resendConfirmation(userId);
    }

    /** POST rather than DELETE: the password travels in the body. */
    @PostMapping("/user/delete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAccount(
            @Valid @RequestBody DeleteAccountRequest request,
            @AuthenticationPrincipal UUID userId) {
        accountService.deleteAccount(userId, request.password());
    }

    @PostMapping("/email/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirmEmail(@Valid @RequestBody ConfirmEmailRequest request) {
        accountService.confirmEmail(request.token());
    }

    @PostMapping("/password/forgot")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        accountService.forgotPassword(request.email());
    }

    @PostMapping("/password/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        accountService.resetPassword(request.token(), request.password());
    }
}
