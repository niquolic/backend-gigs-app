package com.example.backendgigsapp.dto;

/**
 * email is confirmed; pendingEmail still waits for its confirmation. Both can be null.
 * A login that is not shareable must be changed before the profile can be public.
 */
public record AccountResponse(String login, boolean loginShareable, String email, String pendingEmail,
                              ProfileSettings profile) {
}
