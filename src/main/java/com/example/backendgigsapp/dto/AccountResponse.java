package com.example.backendgigsapp.dto;

/** email is confirmed; pendingEmail still waits for its confirmation. Both can be null. */
public record AccountResponse(String login, String email, String pendingEmail) {
}
